package com.vitalink.engagement;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Billing & Engagement Radar.
 *
 * <p>Since the CY2026 Medicare fee schedule, RPM device supply is billable at 16+ days of
 * readings (99454) or 2-15 days (99445), and treatment management at 20+ minutes (99457) or
 * 10-19 minutes (99470). A patient who goes quiet is both a clinical blind spot and lost revenue.
 * This engine ranks patients so the care team spends its outreach where it matters most.
 *
 * <p>Priority (0-100) = silence (up to 30) + clinical program risk (up to 25) + age (up to 10)
 * + chance to still reach the 16-day code (20) + care-time gap (10) + not yet billable (5).
 * Framework-free on purpose (enforced by ArchitectureTest).
 */
public final class BillingReadinessEngine {

    static final int FULL_DEVICE_DAYS = 16;
    static final int MIN_DEVICE_DAYS = 2;
    static final int FULL_MANAGEMENT_MIN = 20;
    static final int MIN_MANAGEMENT_MIN = 10;
    static final int SILENT_AFTER_DAYS = 3;

    private static final Map<String, Integer> PROGRAM_RISK = Map.of(
            "HEART_FAILURE", 25, "COPD", 20, "POST_SURGICAL", 20, "HYPERTENSION", 10, "DIABETES", 10);

    private final BillingFees fees;

    public BillingReadinessEngine(BillingFees fees) {
        this.fees = fees;
    }

    public List<BillingReadiness> evaluate(List<PatientMonth> patients, BillingPeriod period, Instant now, LocalDate today) {
        List<BillingReadiness> rows = new ArrayList<>();
        for (PatientMonth p : patients) rows.add(evaluate(p, period, now, today));
        rows.sort(Comparator.comparingInt(BillingReadiness::priority).reversed()
                .thenComparing(Comparator.comparingDouble(BillingReadiness::revenueAtRisk).reversed())
                .thenComparing(BillingReadiness::displayName));
        return rows;
    }

    public EngagementSummary summarize(List<BillingReadiness> rows, BillingPeriod period, LocalDate today) {
        int silent = 0, atRisk = 0, care = 0, ok = 0;
        double earned = 0, risk = 0;
        for (BillingReadiness r : rows) {
            switch (r.status()) {
                case SILENT -> silent++;
                case AT_RISK -> atRisk++;
                case NEEDS_CARE_TIME -> care++;
                case ON_TRACK -> ok++;
            }
            earned += r.revenueEarned();
            risk += r.revenueAtRisk();
        }
        return new EngagementSummary(period.start(), period.end(), period.daysLeft(today), rows.size(),
                silent, atRisk, care, ok, round2(earned), round2(risk));
    }

    BillingReadiness evaluate(PatientMonth p, BillingPeriod period, Instant now, LocalDate today) {
        int elapsed = period.daysElapsed(today);
        int left = period.daysLeft(today);
        int days = Math.max(0, Math.min(p.readingDays(), elapsed));
        int projected = Math.min(days + left, days + (int) Math.round((double) days / elapsed * left));

        Integer silentDays = p.lastReadingAt() == null ? null
                : (int) Math.max(0, Duration.between(p.lastReadingAt(), now).toDays());
        boolean silent = silentDays == null || silentDays >= SILENT_AFTER_DAYS;

        String deviceCode = deviceCode(days);
        String projectedCode = deviceCode(projected);
        boolean canReachFull = days < FULL_DEVICE_DAYS && days + left >= FULL_DEVICE_DAYS;
        boolean paceShort = canReachFull && projected < FULL_DEVICE_DAYS;

        String mgmtCode = managementCode(p.careMinutes(), p.interactiveContact());
        boolean careShort = !"99457".equals(mgmtCode);

        List<String> reasons = new ArrayList<>();
        int score = 0;

        if (silentDays == null) {
            score += 30;
            reasons.add("No readings received yet");
        } else if (silentDays >= SILENT_AFTER_DAYS) {
            score += 30;
            reasons.add("No readings for " + silentDays + " days: device may be off or patient disengaged");
        } else if (silentDays == 2) {
            score += 15;
            reasons.add("No readings for 2 days");
        }

        int programPts = PROGRAM_RISK.getOrDefault(p.careProgram(), 10);
        score += programPts;
        if (programPts >= 20) reasons.add("High-risk program: " + label(p.careProgram()));

        if (p.ageYears() >= 75) {
            score += 10;
            reasons.add("Age " + p.ageYears());
        } else if (p.ageYears() >= 65) {
            score += 5;
        }

        if (paceShort) {
            score += 20;
            reasons.add(days + " reading days so far; needs " + (FULL_DEVICE_DAYS - days)
                    + " more in the " + left + " days left for the 16-day code");
        }
        if (careShort && left > 0) {
            score += 10;
            reasons.add(careReason(p.careMinutes(), p.interactiveContact()));
        }
        if (deviceCode == null && days + left >= MIN_DEVICE_DAYS) {
            score += 5;
            reasons.add("Not billable yet this period (fewer than 2 reading days)");
        }
        score = Math.min(100, score);

        EngagementStatus status = silent ? EngagementStatus.SILENT
                : paceShort ? EngagementStatus.AT_RISK
                : careShort ? EngagementStatus.NEEDS_CARE_TIME
                : EngagementStatus.ON_TRACK;

        double earned = deviceFee(deviceCode) + managementFee(mgmtCode);
        double atRisk = 0;
        if (left > 0) {
            String best = days + left >= FULL_DEVICE_DAYS ? "99454" : deviceCode(days + left);
            atRisk += Math.max(0, deviceFee(best) - deviceFee(deviceCode));
            if (careShort) atRisk += Math.max(0, fees.management20Min() - managementFee(mgmtCode));
        }

        return new BillingReadiness(p.patientId(), p.displayName(), p.careProgram(), days, left, projected,
                silentDays, p.lastReadingAt(), deviceCode, projectedCode, p.careMinutes(), mgmtCode, status,
                score, List.copyOf(reasons), action(status, days, left, p), message(status, p.givenName()),
                round2(earned), round2(atRisk));
    }

    static String deviceCode(int readingDays) {
        return readingDays >= FULL_DEVICE_DAYS ? "99454" : readingDays >= MIN_DEVICE_DAYS ? "99445" : null;
    }

    static String managementCode(int minutes, boolean interactive) {
        if (!interactive) return null;            // both codes require a real-time interactive contact
        return minutes >= FULL_MANAGEMENT_MIN ? "99457" : minutes >= MIN_MANAGEMENT_MIN ? "99470" : null;
    }

    private double deviceFee(String code) {
        if (code == null) return 0;
        return "99454".equals(code) ? fees.deviceSupply16Days() : fees.deviceSupply2To15();
    }

    private double managementFee(String code) {
        if (code == null) return 0;
        return "99457".equals(code) ? fees.management20Min() : fees.management10Min();
    }

    private static String careReason(int minutes, boolean interactive) {
        if (!interactive) return "No real-time call with the patient yet this period";
        return minutes + " care-team minutes logged; " + (FULL_MANAGEMENT_MIN - minutes) + " more for the 20-minute code";
    }

    private static String action(EngagementStatus status, int days, int left, PatientMonth p) {
        return switch (status) {
            case SILENT -> "Call today: check the device, batteries and connection";
            case AT_RISK -> "Send a reading reminder: " + (FULL_DEVICE_DAYS - days) + " more reading days needed";
            case NEEDS_CARE_TIME -> p.interactiveContact()
                    ? "Schedule a check-in call (" + (FULL_MANAGEMENT_MIN - p.careMinutes()) + " more minutes needed)"
                    : "Schedule a live check-in call (phone or video)";
            case ON_TRACK -> "No action needed";
        };
    }

    /** Privacy: never names the condition or care program; texts can be read by others. */
    private static String message(EngagementStatus status, String givenName) {
        String hi = "Hi " + (givenName == null || givenName.isBlank() ? "there" : givenName) + ", ";
        return switch (status) {
            case SILENT -> hi + "we haven't received your readings for a few days. Please take one today, "
                    + "or reply HELP if your device isn't working.";
            case AT_RISK -> hi + "a quick reading each day helps your care team keep an eye on you. "
                    + "Please take today's reading when you can.";
            case NEEDS_CARE_TIME -> hi + "your care team would like a short check-in call this week. "
                    + "Reply with a good time.";
            case ON_TRACK -> hi + "thanks for keeping up with your readings!";
        };
    }

    private static final Map<String, String> PROGRAM_LABEL = Map.of(
            "HEART_FAILURE", "Heart failure", "COPD", "COPD", "POST_SURGICAL", "Post-surgical",
            "HYPERTENSION", "Hypertension", "DIABETES", "Diabetes");

    private static String label(String program) {
        return PROGRAM_LABEL.getOrDefault(program, String.valueOf(program));
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
