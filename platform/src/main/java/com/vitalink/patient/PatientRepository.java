package com.vitalink.patient;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PatientRepository extends JpaRepository<Patient, UUID> {
    Page<Patient> findByTenantId(String tenantId, Pageable pageable);
    Page<Patient> findByTenantIdAndCareProgram(String tenantId, CareProgram program, Pageable pageable);
    Optional<Patient> findByIdAndTenantId(UUID id, String tenantId);
    boolean existsByTenantIdAndMrn(String tenantId, String mrn);
}
