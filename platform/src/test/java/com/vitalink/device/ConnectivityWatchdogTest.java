package com.vitalink.device;

import com.vitalink.shared.DomainEvent;
import com.vitalink.shared.EventPublisher;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ConnectivityWatchdogTest {

    @Test
    void silentDeviceIsFlaggedOncePerOutageAndClearedByNextReading() {
        Device device = Device.register("t1", "OX-9", DeviceType.PULSE_OXIMETER, "1.0");
        device.assignTo(UUID.randomUUID());
        device.heartbeat(Instant.now().minus(Duration.ofHours(60)));

        DeviceRepository repo = mock(DeviceRepository.class);
        when(repo.findByStatusAndLastSeenAtBeforeAndConnectivityLostAtIsNull(eq(DeviceStatus.ACTIVE), any()))
                .thenReturn(List.of(device));
        EventPublisher events = mock(EventPublisher.class);
        var watchdog = new ConnectivityWatchdog(repo, events, new SimpleMeterRegistry());

        assertThat(watchdog.sweep()).isEqualTo(1);
        assertThat(watchdog.sweep()).isZero(); // same outage → no duplicate alert
        verify(events, times(1)).publish(any(DomainEvent.DeviceConnectivityLost.class));

        device.heartbeat(Instant.now());
        assertThat(device.getConnectivityLostAt()).isNull();
    }
}
