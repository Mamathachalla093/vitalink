package com.vitalink.shared;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditRepository repository;
    private final ObjectMapper mapper;

    public AuditService(AuditRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    /** Records access to PHI (who looked at which patient) — required for HIPAA access logging. */
    public void phiAccess(String resourceType, String resourceId, String purpose) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = auth == null ? "system" : auth.getName();
        save(AuditEntry.of(TenantContext.current(), actor, "PHI_READ", resourceType, resourceId, Map.of("purpose", purpose)));
    }

    /** Event-driven audit read model: every domain event lands in the audit log. */
    @KafkaListener(topics = {"${vitalink.kafka.topics.clinical-events}", "${vitalink.kafka.topics.alerts}"},
                   groupId = "vitalink-audit")
    public void onDomainEvent(String payload) throws Exception {
        JsonNode envelope = mapper.readTree(payload);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = mapper.convertValue(envelope.get("data"), Map.class);
        save(AuditEntry.of(envelope.path("tenantId").asText(), "system", envelope.path("type").asText(),
                "DomainEvent", String.valueOf(data.getOrDefault("patientId", data.get("deviceId"))), data));
    }

    private void save(AuditEntry entry) {
        try {
            repository.save(entry);
        } catch (RuntimeException e) {
            // never fail a clinical workflow because the audit store is slow; alert on the log line instead
            log.error("AUDIT_WRITE_FAILED {} {} {}", entry.action(), entry.resourceType(), entry.resourceId(), e);
        }
    }
}
