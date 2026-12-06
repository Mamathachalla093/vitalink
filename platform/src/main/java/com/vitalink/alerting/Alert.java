package com.vitalink.alerting;

import com.vitalink.shared.DomainException;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "clinical_alert")
public class Alert {
    @Id
    private UUID id;
    private String tenantId;
    private UUID patientId;
    private String ruleCode;
    @Enumerated(EnumType.STRING)
    private Severity severity;
    @Enumerated(EnumType.STRING)
    private AlertStatus status;
    @Column(columnDefinition = "text")
    private String message;
    private Instant raisedAt;
    private String acknowledgedBy;
    private Instant acknowledgedAt;
    @Version
    private long version;

    protected Alert() {}

    public static Alert raise(String tenantId, UUID patientId, ClinicalRule.AlertDecision decision) {
        var a = new Alert();
        a.id = UUID.randomUUID();
        a.tenantId = tenantId;
        a.patientId = patientId;
        a.ruleCode = decision.ruleCode();
        a.severity = decision.severity();
        a.message = decision.message();
        a.status = AlertStatus.OPEN;
        a.raisedAt = Instant.now();
        return a;
    }

    public void acknowledge(String clinician) {
        if (status != AlertStatus.OPEN) throw new DomainException("Only OPEN alerts can be acknowledged");
        status = AlertStatus.ACKNOWLEDGED;
        acknowledgedBy = clinician;
        acknowledgedAt = Instant.now();
    }

    public void resolve(String clinician) {
        if (status == AlertStatus.RESOLVED) throw new DomainException("Alert already resolved");
        if (acknowledgedBy == null) { acknowledgedBy = clinician; acknowledgedAt = Instant.now(); }
        status = AlertStatus.RESOLVED;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public UUID getPatientId() { return patientId; }
    public String getRuleCode() { return ruleCode; }
    public Severity getSeverity() { return severity; }
    public AlertStatus getStatus() { return status; }
    public String getMessage() { return message; }
    public Instant getRaisedAt() { return raisedAt; }
    public String getAcknowledgedBy() { return acknowledgedBy; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
}
