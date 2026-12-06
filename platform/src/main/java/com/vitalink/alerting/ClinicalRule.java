package com.vitalink.alerting;

import com.vitalink.patient.CareProgram;
import com.vitalink.telemetry.VitalSign;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Clinical alerting rules. Pure domain logic (no Spring) — trivially unit-testable and
 * reviewable by clinical safety officers, which matters for medical-device software
 * (IEC 62304 traceability from requirement → rule → test).
 */
public sealed interface ClinicalRule {

    String code();
    Set<CareProgram> programs();

    /** @param history readings of the same patient, any order, may include {@code current} */
    Optional<AlertDecision> evaluate(VitalPoint current, List<VitalPoint> history);

    record AlertDecision(String ruleCode, Severity severity, String message) {}

    /** Fires when a single reading crosses a bound, e.g. SpO2 &lt; 88%. */
    record Threshold(String code, Set<CareProgram> programs, VitalSign sign, Double below, Double above,
                     Severity severity) implements ClinicalRule {
        public Optional<AlertDecision> evaluate(VitalPoint current, List<VitalPoint> history) {
            if (current.sign() != sign) return Optional.empty();
            if (below != null && current.value() < below)
                return Optional.of(new AlertDecision(code, severity,
                        "%s %.1f%s is below %.1f".formatted(sign, current.value(), sign.unit(), below)));
            if (above != null && current.value() > above)
                return Optional.of(new AlertDecision(code, severity,
                        "%s %.1f%s is above %.1f".formatted(sign, current.value(), sign.unit(), above)));
            return Optional.empty();
        }
    }

    /**
     * Fires on a rise over a time window, e.g. heart-failure weight gain &gt; 2 kg in 72 h —
     * an early sign of fluid retention that commonly precedes a readmission.
     */
    record Trend(String code, Set<CareProgram> programs, VitalSign sign, double maxRise, Duration window,
                 Severity severity) implements ClinicalRule {
        public Optional<AlertDecision> evaluate(VitalPoint current, List<VitalPoint> history) {
            if (current.sign() != sign) return Optional.empty();
            var windowStart = current.at().minus(window);
            return history.stream()
                    .filter(p -> p.sign() == sign && !p.at().isBefore(windowStart) && p.at().isBefore(current.at()))
                    .min(Comparator.comparingDouble(VitalPoint::value))
                    .filter(baseline -> current.value() - baseline.value() > maxRise)
                    .map(baseline -> new AlertDecision(code, severity,
                            "%s rose %.1f%s within %dh (%.1f → %.1f)".formatted(sign,
                                    current.value() - baseline.value(), sign.unit(), window.toHours(),
                                    baseline.value(), current.value())));
        }
    }

    /** Fires when N consecutive readings breach a bound — filters one-off noisy readings. */
    record Sustained(String code, Set<CareProgram> programs, VitalSign sign, double above, int consecutive,
                     Severity severity) implements ClinicalRule {
        public Optional<AlertDecision> evaluate(VitalPoint current, List<VitalPoint> history) {
            if (current.sign() != sign || current.value() <= above) return Optional.empty();
            List<VitalPoint> latest = history.stream()
                    .filter(p -> p.sign() == sign && !p.at().isAfter(current.at()))
                    .sorted(Comparator.comparing(VitalPoint::at).reversed())
                    .limit(consecutive)
                    .toList();
            boolean sustained = latest.size() == consecutive && latest.stream().allMatch(p -> p.value() > above);
            return sustained
                    ? Optional.of(new AlertDecision(code, severity,
                        "%s above %.0f for %d consecutive readings".formatted(sign, above, consecutive)))
                    : Optional.empty();
        }
    }
}
