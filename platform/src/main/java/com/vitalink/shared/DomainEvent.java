package com.vitalink.shared;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events published by the bounded contexts. A sealed hierarchy (Java 21) means
 * every consumer that switches over events gets a compile error when a new event type
 * is added and not handled — a cheap, strong guarantee for an event-driven system.
 */
public sealed interface DomainEvent {

    String tenantId();
    Instant occurredAt();

    /** Aggregate type used for the outbox row and the Kafka message key prefix. */
    String aggregateType();
    String aggregateId();

    default String eventType() { return getClass().getSimpleName(); }

    record PatientEnrolled(String tenantId, UUID patientId, String careProgram, Instant occurredAt)
            implements DomainEvent {
        public String aggregateType() { return "Patient"; }
        public String aggregateId() { return patientId.toString(); }
    }

    record DeviceAssigned(String tenantId, UUID deviceId, UUID patientId, String deviceType, Instant occurredAt)
            implements DomainEvent {
        public String aggregateType() { return "Device"; }
        public String aggregateId() { return deviceId.toString(); }
    }

    record DeviceSuspended(String tenantId, UUID deviceId, String reason, Instant occurredAt)
            implements DomainEvent {
        public String aggregateType() { return "Device"; }
        public String aggregateId() { return deviceId.toString(); }
    }

    record DeviceConnectivityLost(String tenantId, UUID deviceId, UUID patientId, Instant lastSeenAt, Instant occurredAt)
            implements DomainEvent {
        public String aggregateType() { return "Device"; }
        public String aggregateId() { return deviceId.toString(); }
    }

    record ObservationRecorded(String tenantId, UUID observationId, UUID patientId, String vitalSign,
                               double value, String unit, Instant occurredAt) implements DomainEvent {
        public String aggregateType() { return "Observation"; }
        public String aggregateId() { return patientId.toString(); }
    }

    record AlertRaised(String tenantId, UUID alertId, UUID patientId, String ruleCode, String severity,
                       String message, Instant occurredAt) implements DomainEvent {
        public String aggregateType() { return "Alert"; }
        public String aggregateId() { return patientId.toString(); }
    }

    record AlertAcknowledged(String tenantId, UUID alertId, String acknowledgedBy, Instant occurredAt)
            implements DomainEvent {
        public String aggregateType() { return "Alert"; }
        public String aggregateId() { return alertId.toString(); }
    }
}
