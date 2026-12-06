package com.vitalink.device;

import com.vitalink.shared.DomainException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceLifecycleTest {

    @Test
    void registeredDeviceCannotReportTelemetryUntilAssigned() {
        Device d = Device.register("demo", "OX-1", DeviceType.PULSE_OXIMETER, "1.0");
        assertThatThrownBy(() -> d.heartbeat(Instant.now())).isInstanceOf(DomainException.class);
        d.assignTo(UUID.randomUUID());
        d.heartbeat(Instant.now());
        assertThat(d.getStatus()).isEqualTo(DeviceStatus.ACTIVE);
        assertThat(d.getLastSeenAt()).isNotNull();
    }

    @Test
    void suspendedDeviceIsBlockedAndRetiredIsTerminal() {
        Device d = Device.register("demo", "BP-1", DeviceType.BP_CUFF, "2.1");
        d.assignTo(UUID.randomUUID());
        d.suspend();
        assertThatThrownBy(() -> d.heartbeat(Instant.now())).isInstanceOf(DomainException.class);
        assertThat(DeviceStatus.RETIRED.canTransitionTo(DeviceStatus.ACTIVE)).isFalse();
    }
}
