package com.vitalink.engagement;

import java.time.Instant;
import java.util.UUID;

/**
 * Everything the engine needs about one patient for the current billing period.
 * Plain data (no JPA, no Spring) so the engine stays framework-free and unit-testable.
 *
 * @param readingDays        distinct days with at least one device reading this period
 * @param lastReadingAt      most recent reading ever received, or null if none
 * @param careMinutes        care-team minutes logged this period
 * @param interactiveContact whether at least one real-time two-way contact happened this period
 */
public record PatientMonth(UUID patientId, String givenName, String displayName, String careProgram,
                           int ageYears, int readingDays, Instant lastReadingAt,
                           int careMinutes, boolean interactiveContact) {
}
