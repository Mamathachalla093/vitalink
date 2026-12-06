package com.vitalink.copilot;

import com.vitalink.alerting.AlertService;
import com.vitalink.alerting.RiskScorer;
import com.vitalink.patient.PatientService;
import com.vitalink.shared.AuditService;
import com.vitalink.shared.TenantContext;
import com.vitalink.telemetry.Observation;
import com.vitalink.telemetry.ObservationRepository;
import com.vitalink.telemetry.VitalSign;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Agent tools exposed to BOTH AI frameworks from one class: Spring AI reads
 * {@code @org.springframework.ai.tool.annotation.Tool}, LangChain4j reads
 * {@code @dev.langchain4j.agent.tool.Tool}. Output is de-identified (no name, MRN, DOB).
 */
@Component
public class PatientContextTools {
    private final PatientService patients;
    private final ObservationRepository observations;
    private final AlertService alerts;
    private final AuditService audit;

    public PatientContextTools(PatientService patients, ObservationRepository observations,
                               AlertService alerts, AuditService audit) {
        this.patients = patients;
        this.observations = observations;
        this.alerts = alerts;
        this.audit = audit;
    }

    @org.springframework.ai.tool.annotation.Tool(description =
            "Summarise the patient's vital signs over the last N hours (default 24) with min/max/latest per vital sign, their care programme, risk score and open alerts.")
    @dev.langchain4j.agent.tool.Tool(
            "Summarise the patient's vital signs over the last N hours (default 24) with min/max/latest per vital sign, their care programme, risk score and open alerts.")
    public String recentVitals(
            @org.springframework.ai.tool.annotation.ToolParam(description = "Patient UUID") @dev.langchain4j.agent.tool.P("Patient UUID") String patientId,
            @org.springframework.ai.tool.annotation.ToolParam(description = "Look-back window in hours", required = false) @dev.langchain4j.agent.tool.P(value = "Look-back window in hours", required = false) Integer hours) {
        UUID id = UUID.fromString(patientId);
        var patient = patients.get(id); // tenant-scoped; throws if not this tenant's patient
        audit.phiAccess("Patient", patientId, "copilot-tool:recentVitals");
        int window = hours == null || hours <= 0 ? 24 : Math.min(hours, 168);
        List<Observation> obs = observations.findByTenantIdAndPatientIdAndEffectiveAtAfterOrderByEffectiveAtDesc(
                TenantContext.current(), id, Instant.now().minus(Duration.ofHours(window)), Limit.of(1000));

        Map<VitalSign, List<Observation>> bySign = obs.stream().collect(Collectors.groupingBy(
                Observation::getVitalSign, () -> new EnumMap<>(VitalSign.class), Collectors.toList()));
        Map<VitalSign, Double> latest = new EnumMap<>(VitalSign.class);
        StringBuilder sb = new StringBuilder("Care programme: %s, age band: %s%n".formatted(
                patient.getCareProgram(), ageBand(patient.ageYears())));
        bySign.forEach((sign, list) -> {
            DoubleSummaryStatistics s = list.stream().mapToDouble(Observation::getValue).summaryStatistics();
            latest.put(sign, list.getFirst().getValue());
            sb.append("- %s: latest %.1f %s, min %.1f, max %.1f, n=%d%n".formatted(sign, list.getFirst().getValue(),
                    sign.unit(), s.getMin(), s.getMax(), s.getCount()));
        });
        if (bySign.isEmpty()) sb.append("No readings in the last %d hours.%n".formatted(window));
        sb.append("Risk score (0-1): %.2f%n".formatted(RiskScorer.score(latest)));
        alerts.open(null).stream().filter(a -> a.getPatientId().equals(id))
                .forEach(a -> sb.append("- OPEN ALERT %s %s: %s%n".formatted(a.getSeverity(), a.getRuleCode(), a.getMessage())));
        return sb.toString();
    }

    private static String ageBand(int age) {
        return age >= 90 ? "90+" : (age / 10 * 10) + "-" + (age / 10 * 10 + 9);
    }
}
