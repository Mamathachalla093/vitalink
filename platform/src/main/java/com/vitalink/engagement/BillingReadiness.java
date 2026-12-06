package com.vitalink.engagement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One row of the Billing & Engagement Radar: billing position, risk, reasons and the next action.
 *
 * @param deviceCode       device-supply code earned so far (99454, 99445) or null
 * @param projectedCode    device-supply code expected by period end at the current pace, or null
 * @param managementCode   management code earned so far (99457, 99470) or null
 * @param priority         0-100, higher = act sooner
 * @param revenueEarned    value of the codes already earned this period
 * @param revenueAtRisk    extra value still reachable this period if the team acts
 */
public record BillingReadiness(UUID patientId, String displayName, String careProgram,
                               int readingDays, int daysLeft, int projectedDays, Integer daysSinceLastReading,
                               Instant lastReadingAt, String deviceCode, String projectedCode,
                               int careMinutes, String managementCode, EngagementStatus status, int priority,
                               List<String> reasons, String recommendedAction, String outreachMessage,
                               double revenueEarned, double revenueAtRisk) {
}
