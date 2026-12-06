package com.vitalink.device;

import com.vitalink.shared.DomainException;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Aggregate root of the Device context (a connected medical device in the fleet). */
@Entity
@Table(name = "device")
public class Device {
    @Id
    private UUID id;
    private String tenantId;
    private String serialNumber;
    @Enumerated(EnumType.STRING)
    private DeviceType deviceType;
    private String firmware;
    @Enumerated(EnumType.STRING)
    private DeviceStatus status;
    private UUID patientId;
    private Instant lastSeenAt;
    private Instant connectivityLostAt;
    @Version
    private long version;

    protected Device() {}

    public static Device register(String tenantId, String serialNumber, DeviceType type, String firmware) {
        var d = new Device();
        d.id = UUID.randomUUID();
        d.tenantId = tenantId;
        d.serialNumber = serialNumber;
        d.deviceType = type;
        d.firmware = firmware;
        d.status = DeviceStatus.REGISTERED;
        return d;
    }

    public void assignTo(UUID patientId) {
        if (status == DeviceStatus.RETIRED) throw new DomainException("Retired device cannot be assigned");
        this.patientId = patientId;
        moveTo(DeviceStatus.ACTIVE);
    }

    public void suspend() { moveTo(DeviceStatus.SUSPENDED); }

    /** Called on each telemetry message; only ACTIVE, assigned devices may report clinical data. */
    public void heartbeat(Instant at) {
        if (status != DeviceStatus.ACTIVE || patientId == null)
            throw new DomainException("Device " + serialNumber + " is " + status + " and cannot report telemetry");
        if (lastSeenAt == null || at.isAfter(lastSeenAt)) lastSeenAt = at;
        connectivityLostAt = null; // device is back online
    }

    /** @return true the first time the device is flagged silent (so the watchdog alerts once per outage). */
    public boolean markConnectivityLost(Instant now) {
        if (connectivityLostAt != null) return false;
        connectivityLostAt = now;
        return true;
    }

    private void moveTo(DeviceStatus target) {
        if (status == target) return;
        if (!status.canTransitionTo(target)) throw new DomainException("Illegal device transition " + status + " -> " + target);
        status = target;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public String getSerialNumber() { return serialNumber; }
    public DeviceType getDeviceType() { return deviceType; }
    public String getFirmware() { return firmware; }
    public DeviceStatus getStatus() { return status; }
    public UUID getPatientId() { return patientId; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public Instant getConnectivityLostAt() { return connectivityLostAt; }
}
