package com.vitalink.telemetry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vitalink.device.Device;
import com.vitalink.device.DeviceRepository;
import com.vitalink.shared.DomainEvent;
import com.vitalink.shared.DomainException;
import com.vitalink.shared.EventPublisher;
import com.vitalink.shared.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Ingests raw device telemetry from Kafka, validates it against the device registry and
 * physiological limits, persists a FHIR-style Observation and emits ObservationRecorded.
 * Idempotent: the device's messageId becomes the observation id, so redeliveries are no-ops.
 */
@Service
public class TelemetryIngestionService {
    private static final Logger log = LoggerFactory.getLogger(TelemetryIngestionService.class);

    private final ObservationRepository observations;
    private final DeviceRepository devices;
    private final EventPublisher events;
    private final ObjectMapper mapper;
    private final MeterRegistry metrics;

    public TelemetryIngestionService(ObservationRepository observations, DeviceRepository devices,
                                     EventPublisher events, ObjectMapper mapper, MeterRegistry metrics) {
        this.observations = observations;
        this.devices = devices;
        this.events = events;
        this.mapper = mapper;
        this.metrics = metrics;
    }

    @Transactional
    @KafkaListener(topics = "${vitalink.kafka.topics.telemetry}", groupId = "vitalink-telemetry", concurrency = "3")
    public void onMessage(String json) throws Exception {
        TelemetryReading reading = mapper.readValue(json, TelemetryReading.class);
        TenantContext.callAs(reading.tenantId(), () -> {
            ingest(reading);
            return null;
        });
    }

    @Transactional
    public IngestResult ingest(TelemetryReading r) {
        if (observations.existsById(r.messageId())) return count(IngestResult.DUPLICATE);
        if (!r.vitalSign().isPlausible(r.value())) {
            log.info("Discarding implausible {}={} from {}", r.vitalSign(), r.value(), r.deviceSerial());
            return count(IngestResult.IMPLAUSIBLE);
        }
        Device device = devices.findByTenantIdAndSerialNumber(r.tenantId(), r.deviceSerial()).orElse(null);
        if (device == null) return count(IngestResult.UNKNOWN_DEVICE);
        try {
            device.heartbeat(r.measuredAt());
        } catch (DomainException e) {
            return count(IngestResult.DEVICE_NOT_ACTIVE);
        }
        var obs = observations.save(new Observation(r.messageId(), r.tenantId(), device.getPatientId(),
                device.getId(), r.vitalSign(), r.value(), r.measuredAt()));
        events.publish(new DomainEvent.ObservationRecorded(r.tenantId(), obs.getId(), obs.getPatientId(),
                r.vitalSign().name(), r.value(), r.vitalSign().unit(), Instant.now()));
        return count(IngestResult.ACCEPTED);
    }

    private IngestResult count(IngestResult result) {
        metrics.counter("vitalink.telemetry.ingested", "result", result.name()).increment();
        return result;
    }

    public enum IngestResult { ACCEPTED, DUPLICATE, IMPLAUSIBLE, UNKNOWN_DEVICE, DEVICE_NOT_ACTIVE }
}
