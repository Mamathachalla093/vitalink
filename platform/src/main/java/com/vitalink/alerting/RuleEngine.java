package com.vitalink.alerting;

import com.vitalink.patient.CareProgram;
import com.vitalink.telemetry.VitalSign;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Evaluates the rule catalogue for a patient's program. Stateless and thread-safe. */
public class RuleEngine {

    private static final Set<CareProgram> ALL = EnumSet.allOf(CareProgram.class);

    private final List<ClinicalRule> rules;

    public RuleEngine(List<ClinicalRule> rules) { this.rules = List.copyOf(rules); }

    /** Default catalogue, loosely based on common RPM escalation protocols. Not for clinical use. */
    public static RuleEngine defaultCatalogue() {
        return new RuleEngine(List.of(
            new ClinicalRule.Threshold("SPO2_CRITICAL", ALL, VitalSign.SPO2, 88.0, null, Severity.CRITICAL),
            new ClinicalRule.Threshold("SPO2_LOW", EnumSet.of(CareProgram.COPD, CareProgram.HEART_FAILURE, CareProgram.POST_SURGICAL),
                    VitalSign.SPO2, 92.0, null, Severity.WARNING),
            new ClinicalRule.Threshold("HR_BRADY", ALL, VitalSign.HEART_RATE, 40.0, null, Severity.CRITICAL),
            new ClinicalRule.Threshold("HR_TACHY", ALL, VitalSign.HEART_RATE, null, 130.0, Severity.WARNING),
            new ClinicalRule.Threshold("BP_HYPERTENSIVE_CRISIS", ALL, VitalSign.SYSTOLIC_BP, null, 180.0, Severity.CRITICAL),
            new ClinicalRule.Sustained("BP_UNCONTROLLED", EnumSet.of(CareProgram.HYPERTENSION), VitalSign.SYSTOLIC_BP, 150, 3, Severity.WARNING),
            new ClinicalRule.Trend("HF_WEIGHT_GAIN_72H", EnumSet.of(CareProgram.HEART_FAILURE), VitalSign.BODY_WEIGHT,
                    2.0, Duration.ofHours(72), Severity.WARNING),
            new ClinicalRule.Threshold("GLUCOSE_HYPO", EnumSet.of(CareProgram.DIABETES), VitalSign.GLUCOSE, 70.0, null, Severity.CRITICAL),
            new ClinicalRule.Threshold("GLUCOSE_HYPER", EnumSet.of(CareProgram.DIABETES), VitalSign.GLUCOSE, null, 300.0, Severity.WARNING)
        ));
    }

    public List<ClinicalRule.AlertDecision> evaluate(CareProgram program, VitalPoint current, List<VitalPoint> history) {
        return rules.stream()
                .filter(rule -> rule.programs().contains(program))
                .flatMap(rule -> rule.evaluate(current, history).stream())
                .toList();
    }

    public List<ClinicalRule> rules() { return rules; }
}
