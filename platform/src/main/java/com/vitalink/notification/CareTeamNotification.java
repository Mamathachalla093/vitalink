package com.vitalink.notification;

import java.time.Instant;
import java.util.UUID;

/** Notification payload — deliberately carries no patient name/MRN (minimum-necessary PHI). */
public record CareTeamNotification(UUID alertId, String tenantId, UUID patientId, String severity,
                                   String ruleCode, String deepLink, Instant raisedAt) {}
