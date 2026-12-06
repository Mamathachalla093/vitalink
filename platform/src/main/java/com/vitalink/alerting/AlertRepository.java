package com.vitalink.alerting;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<Alert, UUID> {
    Optional<Alert> findByIdAndTenantId(UUID id, String tenantId);
    List<Alert> findByTenantIdAndStatusOrderByRaisedAtDesc(String tenantId, AlertStatus status);
    List<Alert> findByTenantIdAndPatientIdInAndStatus(String tenantId, Collection<UUID> patientIds, AlertStatus status);
    boolean existsByTenantIdAndPatientIdAndRuleCodeAndStatusNotAndRaisedAtAfter(
            String tenantId, UUID patientId, String ruleCode, AlertStatus status, Instant after);
}
