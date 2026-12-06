package com.vitalink.fhir;

import com.vitalink.patient.CareProgram;
import com.vitalink.patient.Patient;
import com.vitalink.telemetry.Observation;
import com.vitalink.telemetry.VitalSign;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FhirMappingTest {

    @Test
    @SuppressWarnings("unchecked")
    void observationMapsToFhirR4VitalSignWithLoincAndUcum() {
        Patient p = Patient.enroll("t1", "HF-1001", "Maria", "Santos", LocalDate.of(1948, 3, 14), CareProgram.HEART_FAILURE);
        Observation o = new Observation(UUID.randomUUID(), "t1", p.getId(), UUID.randomUUID(), VitalSign.SPO2, 91.0,
                Instant.parse("2026-11-30T08:00:00Z"));

        Map<String, Object> r = FhirObservationController.toFhir(o, p);

        assertThat(r).containsEntry("resourceType", "Observation").containsEntry("status", "final")
                .containsEntry("effectiveDateTime", "2026-11-30T08:00:00Z");
        var coding = ((List<Map<String, Object>>) ((Map<String, Object>) r.get("code")).get("coding")).getFirst();
        assertThat(coding).containsEntry("system", "http://loinc.org").containsEntry("code", "59408-5");
        assertThat((Map<String, Object>) r.get("valueQuantity")).containsEntry("value", 91.0).containsEntry("code", "%");
        assertThat(((Map<String, Object>) r.get("subject")).get("reference")).isEqualTo("Patient/" + p.getId());
    }
}
