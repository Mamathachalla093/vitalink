package com.vitalink.patient;

import com.vitalink.shared.DomainEvent;
import com.vitalink.shared.DomainException;
import com.vitalink.shared.EventPublisher;
import com.vitalink.shared.NotFoundException;
import com.vitalink.shared.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class PatientService {
    private final PatientRepository patients;
    private final EventPublisher events;

    public PatientService(PatientRepository patients, EventPublisher events) {
        this.patients = patients;
        this.events = events;
    }

    @Transactional
    public Patient enroll(String mrn, String givenName, String familyName, LocalDate birthDate, CareProgram program) {
        String tenant = TenantContext.current();
        if (patients.existsByTenantIdAndMrn(tenant, mrn)) throw new DomainException("MRN already enrolled: " + mrn);
        Patient patient = patients.save(Patient.enroll(tenant, mrn, givenName, familyName, birthDate, program));
        events.publish(new DomainEvent.PatientEnrolled(tenant, patient.getId(), program.name(), Instant.now()));
        return patient;
    }

    @Transactional(readOnly = true)
    public Patient get(UUID id) {
        return patients.findByIdAndTenantId(id, TenantContext.current())
                .orElseThrow(() -> new NotFoundException("Patient", id));
    }

    @Transactional(readOnly = true)
    public Page<Patient> list(int page, int size, CareProgram program) {
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by("familyName", "givenName"));
        String tenant = TenantContext.current();
        return program == null ? patients.findByTenantId(tenant, pageable)
                               : patients.findByTenantIdAndCareProgram(tenant, program, pageable);
    }
}
