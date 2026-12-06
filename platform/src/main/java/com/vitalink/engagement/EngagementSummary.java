package com.vitalink.engagement;

import java.time.LocalDate;

/** Programme-level totals for the period: who needs attention and what it is worth. */
public record EngagementSummary(LocalDate periodStart, LocalDate periodEnd, int daysLeft, int patients,
                                int silent, int atRisk, int needsCareTime, int onTrack,
                                double revenueEarned, double revenueAtRisk) {
}
