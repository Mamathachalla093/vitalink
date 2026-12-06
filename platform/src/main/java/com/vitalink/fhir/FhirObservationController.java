package com.vitalink.fhir;

import com.vitalink.patient.Patient;
import com.vitalink.patient.PatientService;
import com.vitalink.shared.AuditService;
import com.vitalink.shared.TenantContext;
import com.vitalink.telemetry.Observation;
import com.vitalink.telemetry.ObservationRepository;
import org.springframework.data.domain.Limit;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * HL7 FHIR R4 read API for EHR integration (Epic, Cerner/Oracle Health): returns a searchset
 * Bundle of vital-signs Observations, LOINC-coded with UCUM quantities, so a hospital can pull
 * remote-monitoring data into the chart without custom mapping.
 * {@code GET /fhir/r4/Observation?patient={id}&_count=100}
 */
@RestController
@RequestMapping(value = "/fhir/r4", produces = {"application/fhir+json", "application/json"})
public class FhirObservationController {
    private final PatientService patients;
    private final ObservationRepository observations;
    private final AuditService audit;

    public FhirObservationController(PatientService patients, ObservationRepository observations, AuditService audit) {
        this.patients = patients;
        this.observations = observations;
        this.audit = audit;
    }

    @GetMapping("/Observation")
    @PreAuthorize("hasAnyRole('CLINICIAN','INTEGRATION')")
    public Map<String, Object> search(@RequestParam("patient") UUID patientId,
                                      @RequestParam(name = "_count", defaultValue = "100") int count) {
        Patient patient = patients.get(patientId);
        audit.phiAccess("Patient", patientId.toString(), "fhir:Observation.search");
        List<Observation> obs = observations.findByTenantIdAndPatientIdAndEffectiveAtAfterOrderByEffectiveAtDesc(
                TenantContext.current(), patientId, Instant.now().minus(Duration.ofDays(30)), Limit.of(Math.min(count, 1000)));

        var bundle = new LinkedHashMap<String, Object>();
        bundle.put("resourceType", "Bundle");
        bundle.put("type", "searchset");
        bundle.put("total", obs.size());
        bundle.put("entry", obs.stream().map(o -> Map.of(
                "fullUrl", "urn:uuid:" + o.getId(),
                "resource", toFhir(o, patient),
                "search", Map.of("mode", "match"))).toList());
        return bundle;
    }

    static Map<String, Object> toFhir(Observation o, Patient patient) {
        var r = new LinkedHashMap<String, Object>();
        r.put("resourceType", "Observation");
        r.put("id", o.getId().toString());
        r.put("status", "final");
        r.put("category", List.of(Map.of("coding", List.of(Map.of(
                "system", "http://terminology.hl7.org/CodeSystem/observation-category",
                "code", "vital-signs", "display", "Vital Signs")))));
        r.put("code", Map.of("coding", List.of(Map.of(
                "system", "http://loinc.org", "code", o.getLoincCode(), "display", o.getVitalSign().name())),
                "text", o.getVitalSign().name()));
        r.put("subject", Map.of("reference", "Patient/" + patient.getId(), "identifier",
                Map.of("system", "urn:vitalink:mrn", "value", patient.getMrn())));
        r.put("device", Map.of("reference", "Device/" + o.getDeviceId()));
        r.put("effectiveDateTime", o.getEffectiveAt().toString());
        r.put("valueQuantity", Map.of("value", o.getValue(), "unit", o.getUnit(),
                "system", "http://unitsofmeasure.org", "code", o.getUnit()));
        return r;
    }
}
