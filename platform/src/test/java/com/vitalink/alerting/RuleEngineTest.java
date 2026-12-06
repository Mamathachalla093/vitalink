package com.vitalink.alerting;

import com.vitalink.patient.CareProgram;
import com.vitalink.telemetry.VitalSign;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Each test maps to a requirement in docs/safe/features.md (traceability, IEC 62304 style). */
class RuleEngineTest {
    private final RuleEngine engine = RuleEngine.defaultCatalogue();
    private final Instant now = Instant.parse("2026-11-29T08:00:00Z");

    @Test
    void criticalSpo2RaisesCriticalAlertForEveryProgramme() {
        var current = new VitalPoint(VitalSign.SPO2, 86, now);
        for (CareProgram program : CareProgram.values()) {
            assertThat(engine.evaluate(program, current, List.of(current)))
                    .extracting(ClinicalRule.AlertDecision::ruleCode).contains("SPO2_CRITICAL");
        }
    }

    @Test
    void lowSpo2WarningOnlyForRespiratoryAndCardiacProgrammes() {
        var current = new VitalPoint(VitalSign.SPO2, 91, now);
        assertThat(engine.evaluate(CareProgram.COPD, current, List.of(current)))
                .extracting(ClinicalRule.AlertDecision::ruleCode).containsExactly("SPO2_LOW");
        assertThat(engine.evaluate(CareProgram.DIABETES, current, List.of(current))).isEmpty();
    }

    @Test
    void heartFailureWeightGainOver72hTriggersTrendAlert() {
        var history = List.of(
                new VitalPoint(VitalSign.BODY_WEIGHT, 81.0, now.minus(Duration.ofHours(70))),
                new VitalPoint(VitalSign.BODY_WEIGHT, 81.8, now.minus(Duration.ofHours(46))),
                new VitalPoint(VitalSign.BODY_WEIGHT, 82.6, now.minus(Duration.ofHours(22))));
        var current = new VitalPoint(VitalSign.BODY_WEIGHT, 83.4, now);
        var decisions = engine.evaluate(CareProgram.HEART_FAILURE, current, history);
        assertThat(decisions).singleElement().satisfies(d -> {
            assertThat(d.ruleCode()).isEqualTo("HF_WEIGHT_GAIN_72H");
            assertThat(d.message()).contains("2.4");
        });
    }

    @Test
    void weightGainOutsideWindowIsIgnored() {
        var history = List.of(new VitalPoint(VitalSign.BODY_WEIGHT, 80.0, now.minus(Duration.ofHours(100))));
        var current = new VitalPoint(VitalSign.BODY_WEIGHT, 83.0, now);
        assertThat(engine.evaluate(CareProgram.HEART_FAILURE, current, history)).isEmpty();
    }

    @Test
    void sustainedHypertensionNeedsThreeConsecutiveReadings() {
        var two = List.of(
                new VitalPoint(VitalSign.SYSTOLIC_BP, 140, now.minus(Duration.ofHours(48))),
                new VitalPoint(VitalSign.SYSTOLIC_BP, 158, now.minus(Duration.ofHours(24))),
                new VitalPoint(VitalSign.SYSTOLIC_BP, 162, now));
        assertThat(engine.evaluate(CareProgram.HYPERTENSION, two.getLast(), two)).isEmpty();

        var three = List.of(
                new VitalPoint(VitalSign.SYSTOLIC_BP, 155, now.minus(Duration.ofHours(48))),
                new VitalPoint(VitalSign.SYSTOLIC_BP, 158, now.minus(Duration.ofHours(24))),
                new VitalPoint(VitalSign.SYSTOLIC_BP, 162, now));
        assertThat(engine.evaluate(CareProgram.HYPERTENSION, three.getLast(), three))
                .extracting(ClinicalRule.AlertDecision::ruleCode).containsExactly("BP_UNCONTROLLED");
    }

    @Test
    void riskScoreIsZeroForNormalVitalsAndHighForDeterioration() {
        assertThat(RiskScorer.score(java.util.Map.of(VitalSign.SPO2, 98.0, VitalSign.HEART_RATE, 72.0, VitalSign.SYSTOLIC_BP, 120.0))).isZero();
        assertThat(RiskScorer.score(java.util.Map.of(VitalSign.SPO2, 89.0, VitalSign.HEART_RATE, 135.0, VitalSign.SYSTOLIC_BP, 88.0))).isEqualTo(1.0);
    }
}
