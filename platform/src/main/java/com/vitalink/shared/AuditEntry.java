package com.vitalink.shared;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * HIPAA-style audit trail stored in MongoDB (NoSQL): append-only, schemaless "details"
 * so every context can log its own shape of event without schema migrations.
 */
@Document("audit_log")
@CompoundIndex(name = "tenant_time", def = "{'tenantId': 1, 'at': -1}")
public record AuditEntry(@Id String id, String tenantId, String actor, String action,
                         String resourceType, String resourceId, Instant at, Map<String, Object> details) {

    public static AuditEntry of(String tenantId, String actor, String action, String resourceType,
                                String resourceId, Map<String, Object> details) {
        return new AuditEntry(null, tenantId, actor, action, resourceType, resourceId, Instant.now(), details);
    }
}
