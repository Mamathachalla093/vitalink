package com.vitalink.graphql;

import com.vitalink.alerting.Alert;
import com.vitalink.alerting.AlertRepository;
import com.vitalink.alerting.AlertStatus;
import com.vitalink.alerting.RiskScorer;
import com.vitalink.device.Device;
import com.vitalink.device.DeviceRepository;
import com.vitalink.patient.CareProgram;
import com.vitalink.patient.Patient;
import com.vitalink.patient.PatientService;
import com.vitalink.shared.AuditService;
import com.vitalink.telemetry.Observation;
import com.vitalink.telemetry.ObservationRepository;
import com.vitalink.telemetry.VitalSign;
import org.springframework.data.domain.Limit;
import org.springframework.graphql.data.method.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class PatientGraphQlController {
    private final PatientService patients;
    private final DeviceRepository devices;
    private final ObservationRepository observations;
    private final AlertRepository alerts;
    private final AuditService audit;

    public PatientGraphQlController(PatientService patients, DeviceRepository devices, ObservationRepository observations,
                                    AlertRepository alerts, AuditService audit) {
        this.patients = patients;
        this.devices = devices;
        this.observations = observations;
        this.alerts = alerts;
        this.audit = audit;
    }

    public record PatientConnection(List<Patient> items, long totalCount, int page, int size) {}
    public record RegisterPatientInput(String mrn, String givenName, String familyName, LocalDate birthDate, CareProgram careProgram) {}

    @QueryMapping
    public PatientConnection patients(@Argument int page, @Argument int size, @Argument CareProgram careProgram) {
        var result = patients.list(page, size, careProgram);
        return new PatientConnection(result.getContent(), result.getTotalElements(), page, result.getSize());
    }

    @QueryMapping
    public Patient patient(@Argument UUID id) {
        audit.phiAccess("Patient", id.toString(), "graphql:patient");
        return patients.get(id);
    }

    @MutationMapping
    @PreAuthorize("hasRole('CLINICIAN')")
    public Patient registerPatient(@Argument RegisterPatientInput input) {
        return patients.enroll(input.mrn(), input.givenName(), input.familyName(), input.birthDate(), input.careProgram());
    }

    // ---- Field resolvers, batched: a page of 50 patients costs 1 query per field, not 50 (no N+1) ----

    @BatchMapping
    public Map<Patient, List<Device>> devices(List<Patient> page) {
        Map<UUID, List<Device>> byPatient = devices.findByPatientIdIn(ids(page)).stream()
                .collect(Collectors.groupingBy(Device::getPatientId));
        return page.stream().collect(Collectors.toMap(p -> p, p -> byPatient.getOrDefault(p.getId(), List.of())));
    }

    @BatchMapping
    public Map<Patient, List<Observation>> latestVitals(List<Patient> page) {
        Map<UUID, List<Observation>> byPatient = latest(page);
        return page.stream().collect(Collectors.toMap(p -> p, p -> byPatient.getOrDefault(p.getId(), List.of())));
    }

    @BatchMapping
    public Map<Patient, List<Alert>> openAlerts(List<Patient> page) {
        if (page.isEmpty()) return Map.of();
        Map<UUID, List<Alert>> byPatient = alerts.findByTenantIdAndPatientIdInAndStatus(
                        page.getFirst().getTenantId(), ids(page), AlertStatus.OPEN).stream()
                .collect(Collectors.groupingBy(Alert::getPatientId));
        return page.stream().collect(Collectors.toMap(p -> p, p -> byPatient.getOrDefault(p.getId(), List.of())));
    }

    @BatchMapping
    public Map<Patient, Double> riskScore(List<Patient> page) {
        Map<UUID, List<Observation>> byPatient = latest(page);
        return page.stream().collect(Collectors.toMap(p -> p, p -> RiskScorer.score(
                byPatient.getOrDefault(p.getId(), List.of()).stream()
                        .collect(Collectors.toMap(Observation::getVitalSign, Observation::getValue, (a, b) -> a,
                                () -> new EnumMap<>(VitalSign.class))))));
    }

    @SchemaMapping
    public List<Observation> observations(Patient patient, @Argument VitalSign vitalSign, @Argument Instant since,
                                          @Argument int first) {
        Instant from = since == null ? Instant.now().minus(Duration.ofDays(7)) : since;
        Limit limit = Limit.of(Math.min(first, 500));
        return vitalSign == null
                ? observations.findByTenantIdAndPatientIdAndEffectiveAtAfterOrderByEffectiveAtDesc(
                        patient.getTenantId(), patient.getId(), from, limit)
                : observations.findByTenantIdAndPatientIdAndVitalSignAndEffectiveAtAfterOrderByEffectiveAtDesc(
                        patient.getTenantId(), patient.getId(), vitalSign, from, limit);
    }

    private Map<UUID, List<Observation>> latest(List<Patient> page) {
        if (page.isEmpty()) return Map.of();
        return observations.latestPerVital(page.getFirst().getTenantId(), ids(page)).stream()
                .collect(Collectors.groupingBy(Observation::getPatientId));
    }

    private static List<UUID> ids(List<Patient> page) { return page.stream().map(Patient::getId).toList(); }
}
