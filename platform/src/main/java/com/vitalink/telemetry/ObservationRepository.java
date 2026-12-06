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

    /** Reading timestamps for a tenant in [from, to): the Billing & Engagement Radar counts distinct days from these. */
    @Query("""
            SELECT new com.vitalink.telemetry.ReadingStamp(o.patientId, o.effectiveAt)
            FROM Observation o
            WHERE o.tenantId = :tenant AND o.effectiveAt >= :from AND o.effectiveAt < :to
            """)
    List<ReadingStamp> readingStamps(@Param("tenant") String tenant, @Param("from") Instant from, @Param("to") Instant to);

    /** Most recent reading per patient (one row per patient). */
    @Query("""
            SELECT new com.vitalink.telemetry.ReadingStamp(o.patientId, MAX(o.effectiveAt))
            FROM Observation o
            WHERE o.tenantId = :tenant
            GROUP BY o.patientId
            """)
    List<ReadingStamp> lastReadingPerPatient(@Param("tenant") String tenant);
}
