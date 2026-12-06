package com.vitalink.alerting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vitalink.patient.PatientService;
import com.vitalink.shared.DomainEvent;
import com.vitalink.shared.EventPublisher;
import com.vitalink.shared.NotFoundException;
import com.vitalink.shared.TenantContext;
import com.vitalink.telemetry.ObservationRepository;
import com.vitalink.telemetry.VitalSign;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Alerting context. Reacts to ObservationRecorded events (event-driven, decoupled from
 * ingestion), evaluates the clinical rule catalogue and raises de-duplicated alerts.
 */
@Service
public class AlertService {
    private static final Duration DEDUP_WINDOW = Duration.ofMinutes(30);
    private static final Duration HISTORY_WINDOW = Duration.ofHours(72);

    private final AlertRepository alerts;
    private final ObservationRepository observations;
    private final PatientService patients;
    private final EventPublisher events;
    private final ObjectMapper mapper;
    private final MeterRegistry metrics;
    private final RuleEngine engine = RuleEngine.defaultCatalogue();

    public AlertService(AlertRepository alerts, ObservationRepository observations, PatientService patients,
                        EventPublisher events, ObjectMapper mapper, MeterRegistry metrics) {
        this.alerts = alerts;
        this.observations = observations;
        this.patients = patients;
        this.events = events;
        this.mapper = mapper;
        this.metrics = metrics;
    }

    @Transactional
    @KafkaListener(topics = "${vitalink.kafka.topics.clinical-events}", groupId = "vitalink-alerting")
    public void onClinicalEvent(String payload) throws Exception {
        JsonNode envelope = mapper.readTree(payload);
        if (!"ObservationRecorded".equals(envelope.path("type").asText())) return;
        var e = mapper.treeToValue(envelope.get("data"), DomainEvent.ObservationRecorded.class);
        TenantContext.callAs(e.tenantId(), () -> evaluate(e));
    }

    @Transactional
    public List<Alert> evaluate(DomainEvent.ObservationRecorded e) {
        var patient = patients.get(e.patientId());
        var sign = VitalSign.valueOf(e.vitalSign());
        var current = new VitalPoint(sign, e.value(), e.occurredAt());
        List<VitalPoint> history = observations
                .findByTenantIdAndPatientIdAndVitalSignAndEffectiveAtAfterOrderByEffectiveAtDesc(
                        e.tenantId(), e.patientId(), sign, e.occurredAt().minus(HISTORY_WINDOW), Limit.of(500))
                .stream().map(o -> new VitalPoint(o.getVitalSign(), o.getValue(), o.getEffectiveAt())).toList();

        return engine.evaluate(patient.getCareProgram(), current, history).stream()
                .filter(d -> !alerts.existsByTenantIdAndPatientIdAndRuleCodeAndStatusNotAndRaisedAtAfter(
                        e.tenantId(), e.patientId(), d.ruleCode(), AlertStatus.RESOLVED, Instant.now().minus(DEDUP_WINDOW)))
                .map(d -> {
                    Alert alert = alerts.save(Alert.raise(e.tenantId(), e.patientId(), d));
                    events.publish(new DomainEvent.AlertRaised(e.tenantId(), alert.getId(), alert.getPatientId(),
                            alert.getRuleCode(), alert.getSeverity().name(), alert.getMessage(), alert.getRaisedAt()));
                    metrics.counter("vitalink.alerts.raised", "rule", d.ruleCode(), "severity", d.severity().name()).increment();
                    return alert;
                })
                .toList();
    }

    @Transactional
    public Alert acknowledge(UUID alertId, String clinician) {
        Alert alert = get(alertId);
        alert.acknowledge(clinician);
        events.publish(new DomainEvent.AlertAcknowledged(alert.getTenantId(), alert.getId(), clinician, Instant.now()));
        metrics.timer("vitalink.alerts.time_to_ack", "severity", alert.getSeverity().name())
                .record(Duration.between(alert.getRaisedAt(), Instant.now()));
        return alert;
    }

    @Transactional
    public Alert resolve(UUID alertId, String clinician) {
        Alert alert = get(alertId);
        alert.resolve(clinician);
        return alert;
    }

    @Transactional(readOnly = true)
    public List<Alert> open(Severity minSeverity) {
        return alerts.findByTenantIdAndStatusOrderByRaisedAtDesc(TenantContext.current(), AlertStatus.OPEN).stream()
                .filter(a -> minSeverity == null || a.getSeverity().atLeast(minSeverity))
                .toList();
    }

    private Alert get(UUID id) {
        return alerts.findByIdAndTenantId(id, TenantContext.current()).orElseThrow(() -> new NotFoundException("Alert", id));
    }
}
