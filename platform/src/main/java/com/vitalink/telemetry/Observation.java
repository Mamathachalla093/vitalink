package com.vitalink.telemetry;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "observation")
public class Observation {
    @Id
    private UUID id;
    private String tenantId;
    private UUID patientId;
    private UUID deviceId;
    private String loincCode;
    @Enumerated(EnumType.STRING)
    private VitalSign vitalSign;
    private double valueNumeric;
    private String unit;
    private Instant effectiveAt;
    private Instant ingestedAt;

    protected Observation() {}

    public Observation(UUID id, String tenantId, UUID patientId, UUID deviceId, VitalSign sign, double value, Instant effectiveAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.patientId = patientId;
        this.deviceId = deviceId;
        this.vitalSign = sign;
        this.loincCode = sign.loinc();
        this.unit = sign.unit();
        this.valueNumeric = value;
        this.effectiveAt = effectiveAt;
        this.ingestedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public UUID getPatientId() { return patientId; }
    public UUID getDeviceId() { return deviceId; }
    public String getLoincCode() { return loincCode; }
    public VitalSign getVitalSign() { return vitalSign; }
    public double getValue() { return valueNumeric; }
    public String getUnit() { return unit; }
    public Instant getEffectiveAt() { return effectiveAt; }
}
