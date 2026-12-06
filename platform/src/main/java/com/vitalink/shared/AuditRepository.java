package com.vitalink.shared;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AuditRepository extends MongoRepository<AuditEntry, String> {
    List<AuditEntry> findTop100ByTenantIdAndResourceIdOrderByAtDesc(String tenantId, String resourceId);
}
