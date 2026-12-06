package com.vitalink.device;

import com.vitalink.patient.PatientService;
import com.vitalink.shared.DomainEvent;
import com.vitalink.shared.EventPublisher;
import com.vitalink.shared.NotFoundException;
import com.vitalink.shared.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class DeviceService {
    private final DeviceRepository devices;
    private final PatientService patients;
    private final EventPublisher events;

    public DeviceService(DeviceRepository devices, PatientService patients, EventPublisher events) {
        this.devices = devices;
        this.patients = patients;
        this.events = events;
    }

    @Transactional
    public Device register(String serial, DeviceType type, String firmware) {
        return devices.save(Device.register(TenantContext.current(), serial, type, firmware));
    }

    @Transactional
    public Device assign(UUID deviceId, UUID patientId) {
        var patient = patients.get(patientId);          // enforces tenant isolation + existence
        Device device = get(deviceId);
        device.assignTo(patient.getId());
        events.publish(new DomainEvent.DeviceAssigned(device.getTenantId(), device.getId(), patient.getId(),
                device.getDeviceType().name(), Instant.now()));
        return device;
    }

    @Transactional
    public Device suspend(UUID deviceId, String reason) {
        Device device = get(deviceId);
        device.suspend();
        events.publish(new DomainEvent.DeviceSuspended(device.getTenantId(), device.getId(), reason, Instant.now()));
        return device;
    }

    @Transactional(readOnly = true)
    public Device get(UUID id) {
        return devices.findByIdAndTenantId(id, TenantContext.current())
                .orElseThrow(() -> new NotFoundException("Device", id));
    }
}
