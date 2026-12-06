package com.vitalink.telemetry;

import com.vitalink.alerting.AlertRepository;
import com.vitalink.alerting.AlertStatus;
import com.vitalink.device.DeviceService;
import com.vitalink.device.DeviceType;
import com.vitalink.patient.CareProgram;
import com.vitalink.patient.PatientService;
import com.vitalink.shared.AuditRepository;
import com.vitalink.shared.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end event flow on real infrastructure (Testcontainers):
 * telemetry → Observation → outbox → Kafka → alerting context → Alert.
 */
@Testcontainers
@SpringBootTest(properties = {"vitalink.copilot.seed=false", "spring.rabbitmq.listener.simple.auto-startup=false"})
class TelemetryToAlertIT {

    @Container @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @Container @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.0");

    @MockitoBean AuditRepository auditRepository;   // Mongo not needed for this flow
    @MockitoBean RabbitTemplate rabbitTemplate;     // notification side effects verified separately

    @Autowired PatientService patients;
    @Autowired DeviceService devices;
    @Autowired TelemetryIngestionService ingestion;
    @Autowired AlertRepository alerts;

    @Test
    void criticalSpo2ReadingProducesOpenCriticalAlert() {
        var patientId = TenantContext.callAs("it-tenant", () -> {
            var p = patients.enroll("MRN-0001", "Ada", "Lovelace", LocalDate.of(1950, 1, 1), CareProgram.COPD);
            var d = devices.register("OX-IT-1", DeviceType.PULSE_OXIMETER, "1.0.0");
            devices.assign(d.getId(), p.getId());
            return p.getId();
        });

        var result = TenantContext.callAs("it-tenant", () -> ingestion.ingest(new TelemetryReading(UUID.randomUUID(),
                "it-tenant", "OX-IT-1", VitalSign.SPO2, 85, Instant.now())));
        assertThat(result).isEqualTo(TelemetryIngestionService.IngestResult.ACCEPTED);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(alerts.findByTenantIdAndStatusOrderByRaisedAtDesc("it-tenant", AlertStatus.OPEN))
                        .anySatisfy(a -> {
                            assertThat(a.getPatientId()).isEqualTo(patientId);
                            assertThat(a.getRuleCode()).isEqualTo("SPO2_CRITICAL");
                        }));
    }
}
