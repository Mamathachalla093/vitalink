package com.vitalink.engagement;

/** Where a monitored patient stands this billing period, most urgent first. */
public enum EngagementStatus {
    /** No readings for 3+ days: a clinical blind spot (no readings means no alerts). */
    SILENT,
    /** Can still reach the 16-day device code, but only if readings resume now. */
    AT_RISK,
    /** Readings are fine; care-team time is short of the 20-minute management code. */
    NEEDS_CARE_TIME,
    /** On course for full device and management codes. */
    ON_TRACK
}
