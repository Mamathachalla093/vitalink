package com.vitalink.device;

import com.vitalink.shared.DomainEvent;
import com.vitalink.shared.EventPublisher;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * A silent device is a clinical risk: no readings means no alerts. Hourly, flag ACTIVE devices
 * that haven't reported for 48 h and emit DeviceConnectivityLost (once per outage) so the care
 * team can call the patient. Runs on every replica; the per-row flag + optimistic locking make
 * concurrent runs harmless (ShedLock would be the next step at larger scale).
 */
@Component
public class ConnectivityWatchdog {
    static final Duration SILENCE_THRESHOLD = Duration.ofHours(48);

    private final DeviceRepository devices;
    private final EventPublisher events;
    private final MeterRegistry metrics;

    public ConnectivityWatchdog(DeviceRepository devices, EventPublisher events, MeterRegistry metrics) {
        this.devices = devices;
        this.events = events;
        this.metrics = metrics;
    }

    @Scheduled(cron = "${vitalink.watchdog.cron:0 7 * * * *}")
    @Transactional
    public int sweep() {
        Instant now = Instant.now();
        int flagged = 0;
        for (Device d : devices.findByStatusAndLastSeenAtBeforeAndConnectivityLostAtIsNull(DeviceStatus.ACTIVE, now.minus(SILENCE_THRESHOLD))) {
            if (d.markConnectivityLost(now)) {
                events.publish(new DomainEvent.DeviceConnectivityLost(d.getTenantId(), d.getId(), d.getPatientId(), d.getLastSeenAt(), now));
                flagged++;
            }
        }
        metrics.counter("vitalink.devices.connectivity_lost").increment(flagged);
        return flagged;
    }
}
