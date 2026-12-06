package com.vitalink.engagement;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Billing & Engagement Radar: each test pins one rule of the 2026 RPM code set (99445/99454, 99470/99457). */
class BillingReadinessEngineTest {
    private final BillingReadinessEngine engine = new BillingReadinessEngine(BillingFees.NATIONAL_AVERAGE_2026);
    private final LocalDate today = LocalDate.of(2026, 12, 10);
    private final Instant now = Instant.parse("2026-12-10T15:00:00Z");
    private final BillingPeriod december = BillingPeriod.monthOf(today);

    private PatientMonth patient(String name, String program, int age, int days, Duration sinceLast, int minutes, boolean interactive) {
        return new PatientMonth(UUID.randomUUID(), name, name.charAt(0) + ".", program, age, days,
                sinceLast == null ? null : now.minus(sinceLast), minutes, interactive);
    }

    private Map<String, BillingReadiness> evaluate(PatientMonth... patients) {
        return engine.evaluate(List.of(patients), december, now, today).stream()
                .collect(Collectors.toMap(BillingReadiness::displayName, Function.identity()));
    }

    @Test
    void periodIsTheCalendarMonth() {
        assertThat(december.daysElapsed(today)).isEqualTo(10);
        assertThat(december.daysLeft(today)).isEqualTo(21);
    }

    @Test
    void deviceCodesFollowTheReadingDayThresholds() {
        assertThat(BillingReadinessEngine.deviceCode(1)).isNull();
        assertThat(BillingReadinessEngine.deviceCode(2)).isEqualTo("99445");
        assertThat(BillingReadinessEngine.deviceCode(15)).isEqualTo("99445");
        assertThat(BillingReadinessEngine.deviceCode(16)).isEqualTo("99454");
    }

    @Test
    void managementCodesNeedMinutesAndAnInteractiveContact() {
        assertThat(BillingReadinessEngine.managementCode(25, false)).isNull();
        assertThat(BillingReadinessEngine.managementCode(9, true)).isNull();
        assertThat(BillingReadinessEngine.managementCode(10, true)).isEqualTo("99470");
        assertThat(BillingReadinessEngine.managementCode(20, true)).isEqualTo("99457");
    }

    @Test
    void patientWithNoReadingForThreeDaysIsSilentAndRankedFirst() {
        var rows = engine.evaluate(List.of(
                patient("Tom", "POST_SURGICAL", 50, 10, Duration.ofHours(3), 22, true),
                patient("Maria", "HEART_FAILURE", 78, 6, Duration.ofDays(4), 0, false)), december, now, today);
        assertThat(rows.get(0).status()).isEqualTo(EngagementStatus.SILENT);
        assertThat(rows.get(0).displayName()).isEqualTo("M.");
        assertThat(rows.get(0).priority()).isGreaterThan(rows.get(1).priority());
    }

    @Test
    void slowPaceIsAtRiskWhileSixteenDaysAreStillReachable() {
        var r = evaluate(patient("James", "HYPERTENSION", 60, 4, Duration.ofHours(20), 25, true)).get("J.");
        assertThat(r.status()).isEqualTo(EngagementStatus.AT_RISK);
        assertThat(r.deviceCode()).isEqualTo("99445");
    }

    @Test
    void shortCareTimeIsFlaggedWithTheMoneyAtStake() {
        var r = evaluate(patient("Ana", "DIABETES", 55, 10, Duration.ofHours(5), 12, true)).get("A.");
        assertThat(r.status()).isEqualTo(EngagementStatus.NEEDS_CARE_TIME);
        assertThat(r.managementCode()).isEqualTo("99470");
        assertThat(r.revenueEarned()).isEqualTo(74.0);      // 99445 $48 + 99470 $26
        assertThat(r.revenueAtRisk()).isEqualTo(28.0);      // upgrade to 99457: $54 - $26
        assertThat(r.recommendedAction()).contains("8 more minutes");
    }

    @Test
    void onTrackPatientHasNothingAtRisk() {
        var r = evaluate(patient("Tom", "POST_SURGICAL", 50, 10, Duration.ofHours(3), 22, true)).get("T.");
        assertThat(r.status()).isEqualTo(EngagementStatus.ON_TRACK);
        assertThat(r.revenueEarned()).isEqualTo(102.0);
        assertThat(r.revenueAtRisk()).isZero();
    }

    @Test
    void neverTransmittedPatientPutsTheWholeMonthAtRisk() {
        var r = evaluate(patient("Lin", "COPD", 70, 0, null, 0, false)).get("L.");
        assertThat(r.status()).isEqualTo(EngagementStatus.SILENT);
        assertThat(r.deviceCode()).isNull();
        assertThat(r.revenueAtRisk()).isEqualTo(102.0);     // 99454 $48 + 99457 $54
        assertThat(r.reasons()).anyMatch(s -> s.contains("COPD"));
    }

    @Test
    void outreachMessagesNeverRevealTheCondition() {
        var rows = engine.evaluate(List.of(
                patient("Maria", "HEART_FAILURE", 78, 6, Duration.ofDays(4), 0, false),
                patient("James", "HYPERTENSION", 60, 4, Duration.ofHours(20), 25, true),
                patient("Ana", "DIABETES", 55, 10, Duration.ofHours(5), 12, true),
                patient("Lin", "COPD", 70, 0, null, 0, false),
                patient("Tom", "POST_SURGICAL", 50, 10, Duration.ofHours(3), 22, true)), december, now, today);
        assertThat(rows).allSatisfy(r -> assertThat(r.outreachMessage().toLowerCase())
                .doesNotContain("heart", "copd", "diabet", "hypert", "surg", "program"));
    }

    @Test
    void nothingIsAtRiskOnTheLastDayOfTheMonth() {
        var lastDay = LocalDate.of(2026, 12, 31);
        var r = engine.evaluate(List.of(patient("Ana", "DIABETES", 55, 10, Duration.ofHours(5), 12, true)),
                december, Instant.parse("2026-12-31T10:00:00Z"), lastDay).get(0);
        assertThat(r.daysLeft()).isZero();
        assertThat(r.revenueAtRisk()).isZero();
    }

    @Test
    void readingDaysAreClampedToDaysElapsed() {
        var r = engine.evaluate(List.of(patient("X", "DIABETES", 40, 99, Duration.ZERO, 0, false)), december, now, today).get(0);
        assertThat(r.readingDays()).isEqualTo(10);
    }

    @Test
    void summaryTotalsTheProgramme() {
        var rows = engine.evaluate(List.of(
                patient("Maria", "HEART_FAILURE", 78, 6, Duration.ofDays(4), 0, false),
                patient("James", "HYPERTENSION", 60, 4, Duration.ofHours(20), 25, true),
                patient("Ana", "DIABETES", 55, 10, Duration.ofHours(5), 12, true),
                patient("Lin", "COPD", 70, 0, null, 0, false),
                patient("Tom", "POST_SURGICAL", 50, 10, Duration.ofHours(3), 22, true)), december, now, today);
        var s = engine.summarize(rows, december, today);
        assertThat(s.patients()).isEqualTo(5);
        assertThat(s.silent()).isEqualTo(2);
        assertThat(s.atRisk()).isEqualTo(1);
        assertThat(s.needsCareTime()).isEqualTo(1);
        assertThat(s.onTrack()).isEqualTo(1);
        assertThat(s.revenueEarned()).isEqualTo(326.0);
        assertThat(s.revenueAtRisk()).isEqualTo(184.0);
    }

    @Test
    void careTouchRejectsInvalidInput() {
        assertThatThrownBy(() -> CareTouch.log("t", UUID.randomUUID(), 0, true, TouchChannel.PHONE, "nurse", now))
                .hasMessageContaining("Minutes");
        assertThatThrownBy(() -> CareTouch.log("t", UUID.randomUUID(), 10, true, TouchChannel.SMS, "nurse", now))
                .hasMessageContaining("not a real-time");
        assertThat(CareTouch.log("t", UUID.randomUUID(), 10, true, TouchChannel.VIDEO, "nurse", now).getMinutes()).isEqualTo(10);
    }
}
