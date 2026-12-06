package com.vitalink.engagement;

import com.vitalink.shared.DomainException;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Care-team time spent on a monitored patient (call, video, message). Feeds the treatment-management
 * codes (99457 / 99470), which require logged minutes and at least one real-time interactive contact.
 * Stores ids and minutes only: no clinical notes, following minimum-necessary PHI.
 */
@Entity
@Table(name = "care_touch")
public class CareTouch {
    static final int MAX_MINUTES = 240;

    @Id
    private UUID id;
    private String tenantId;
    private UUID patientId;
    private Instant occurredAt;
    private int minutes;
    private boolean interactive;
    @Enumerated(EnumType.STRING)
    private TouchChannel channel;
    private String loggedBy;

    protected CareTouch() {}

    public static CareTouch log(String tenantId, UUID patientId, int minutes, boolean interactive,
                                TouchChannel channel, String loggedBy, Instant occurredAt) {
        if (minutes < 1 || minutes > MAX_MINUTES) throw new DomainException("Minutes must be between 1 and " + MAX_MINUTES);
        if (channel == null) throw new DomainException("Channel is required");
        if (interactive && !channel.isRealTime()) throw new DomainException(channel + " is not a real-time interactive contact");
        var t = new CareTouch();
        t.id = UUID.randomUUID();
        t.tenantId = tenantId;
        t.patientId = patientId;
        t.minutes = minutes;
        t.interactive = interactive;
        t.channel = channel;
        t.loggedBy = loggedBy;
        t.occurredAt = occurredAt;
        return t;
    }

    public UUID getId() { return id; }
    public String getTenantId() { return tenantId; }
    public UUID getPatientId() { return patientId; }
    public Instant getOccurredAt() { return occurredAt; }
    public int getMinutes() { return minutes; }
    public boolean isInteractive() { return interactive; }
    public TouchChannel getChannel() { return channel; }
    public String getLoggedBy() { return loggedBy; }
}
