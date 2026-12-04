package com.vitalink.telemetry;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ObservationRepository extends JpaRepository<Observation, UUID> {

    List<Observation> findByTenantIdAndPatientIdAndEffectiveAtAfterOrderByEffectiveAtDesc(
            String tenantId, UUID patientId, Instant since, Limit limit);

    List<Observation> findByTenantIdAndPatientIdAndVitalSignAndEffectiveAtAfterOrderByEffectiveAtDesc(
            String tenantId, UUID patientId, VitalSign sign, Instant since, Limit limit);

    /** Latest observation per (patient, vital sign) for a batch of patients — one query for a whole GraphQL page. */
    @Query(value = """
            SELECT DISTINCT ON (patient_id, vital_sign) *
            FROM observation
            WHERE tenant_id = :tenant AND patient_id IN (:patientIds)
            ORDER BY patient_id, vital_sign, effective_at DESC
            """, nativeQuery = true)
    List<Observation> latestPerVital(@Param("tenant") String tenant, @Param("patientIds") Collection<UUID> patientIds);
}
