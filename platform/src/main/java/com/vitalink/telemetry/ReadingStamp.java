package com.vitalink.telemetry;

import java.time.Instant;
import java.util.UUID;

/** Lightweight (patient, time) projection of an observation: enough to count reading days without loading values. */
public record ReadingStamp(UUID patientId, Instant effectiveAt) {
}
