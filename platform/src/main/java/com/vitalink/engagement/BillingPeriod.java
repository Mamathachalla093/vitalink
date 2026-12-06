package com.vitalink.engagement;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** A monthly RPM billing period, both dates inclusive. */
public record BillingPeriod(LocalDate start, LocalDate end) {

    public BillingPeriod {
        if (end.isBefore(start)) throw new IllegalArgumentException("Billing period ends before it starts");
    }

    public static BillingPeriod monthOf(LocalDate day) {
        LocalDate first = day.withDayOfMonth(1);
        return new BillingPeriod(first, first.plusMonths(1).minusDays(1));
    }

    /** Days from the start up to and including {@code today}. */
    public int daysElapsed(LocalDate today) {
        return (int) ChronoUnit.DAYS.between(start, clamp(today)) + 1;
    }

    /** Calendar days still to come after {@code today}. */
    public int daysLeft(LocalDate today) {
        return (int) ChronoUnit.DAYS.between(clamp(today), end);
    }

    private LocalDate clamp(LocalDate d) {
        return d.isBefore(start) ? start : d.isAfter(end) ? end : d;
    }
}
