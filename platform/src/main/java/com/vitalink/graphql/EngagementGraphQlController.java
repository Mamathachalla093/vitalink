package com.vitalink.graphql;

import com.vitalink.engagement.BillingReadiness;
import com.vitalink.engagement.CareTouch;
import com.vitalink.engagement.EngagementService;
import com.vitalink.engagement.EngagementStatus;
import com.vitalink.engagement.EngagementSummary;
import com.vitalink.engagement.TouchChannel;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.UUID;

@Controller
public class EngagementGraphQlController {
    private final EngagementService engagement;

    public EngagementGraphQlController(EngagementService engagement) {
        this.engagement = engagement;
    }

    public record LogCareTouchInput(UUID patientId, int minutes, boolean interactive, TouchChannel channel) {}

    @QueryMapping
    public List<BillingReadiness> billingRadar(@Argument EngagementStatus status, @Argument int first) {
        return engagement.radar(status, first);
    }

    @QueryMapping
    public EngagementSummary engagementSummary() {
        return engagement.summary();
    }

    @MutationMapping
    @PreAuthorize("hasRole('CLINICIAN')")
    public CareTouch logCareTouch(@Argument LogCareTouchInput input, Authentication auth) {
        return engagement.logTouch(input.patientId(), input.minutes(), input.interactive(), input.channel(), auth.getName());
    }
}
