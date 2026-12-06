package com.vitalink.alerting;

import com.vitalink.telemetry.VitalSign;

import java.time.Instant;

/** Framework-free value object the rule engine reasons about. */
public record VitalPoint(VitalSign sign, double value, Instant at) {}
