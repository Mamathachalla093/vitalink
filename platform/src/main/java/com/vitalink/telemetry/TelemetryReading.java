package com.vitalink.telemetry;

import java.time.Instant;
import java.util.UUID;

/** Wire format published by devices / gateways onto {@code device.telemetry.v1}. */
public record TelemetryReading(UUID messageId, String tenantId, String deviceSerial,
                               VitalSign vitalSign, double value, Instant measuredAt) {}
