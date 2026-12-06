package com.vitalink.graphql;

import com.vitalink.device.Device;
import com.vitalink.device.DeviceService;
import com.vitalink.device.DeviceType;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.util.UUID;

@Controller
public class DeviceGraphQlController {
    private final DeviceService devices;

    public DeviceGraphQlController(DeviceService devices) { this.devices = devices; }

    public record RegisterDeviceInput(String serialNumber, DeviceType type, String firmware) {}

    @MutationMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Device registerDevice(@Argument RegisterDeviceInput input) {
        return devices.register(input.serialNumber(), input.type(), input.firmware());
    }

    @MutationMapping
    @PreAuthorize("hasRole('CLINICIAN')")
    public Device assignDevice(@Argument UUID deviceId, @Argument UUID patientId) {
        return devices.assign(deviceId, patientId);
    }

    @MutationMapping
    @PreAuthorize("hasAnyRole('CLINICIAN','ADMIN')")
    public Device suspendDevice(@Argument UUID deviceId, @Argument String reason) {
        return devices.suspend(deviceId, reason);
    }

    @SchemaMapping(typeName = "Device", field = "type")
    public DeviceType type(Device device) { return device.getDeviceType(); }
}
