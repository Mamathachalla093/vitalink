package com.vitalink.graphql;

import com.vitalink.alerting.Alert;
import com.vitalink.alerting.AlertService;
import com.vitalink.alerting.AlertStream;
import com.vitalink.alerting.Severity;
import com.vitalink.shared.TenantContext;
import org.springframework.graphql.data.method.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Controller
public class AlertGraphQlController {
    private final AlertService alerts;
    private final AlertStream stream;

    public AlertGraphQlController(AlertService alerts, AlertStream stream) {
        this.alerts = alerts;
        this.stream = stream;
    }

    /** GraphQL shape for alerts pushed over the subscription (built from the Kafka event). */
    public record AlertView(UUID id, UUID patientId, String ruleCode, String severity, String status,
                            String message, Instant raisedAt, String acknowledgedBy) {}

    @QueryMapping
    public List<Alert> openAlerts(@Argument Severity severity) { return alerts.open(severity); }

    @MutationMapping
    @PreAuthorize("hasRole('CLINICIAN')")
    public Alert acknowledgeAlert(@Argument UUID alertId, Authentication auth) {
        return alerts.acknowledge(alertId, auth.getName());
    }

    @MutationMapping
    @PreAuthorize("hasRole('CLINICIAN')")
    public Alert resolveAlert(@Argument UUID alertId, @Argument String note, Authentication auth) {
        return alerts.resolve(alertId, auth.getName());
    }

    @SubscriptionMapping
    public Flux<AlertView> alertRaised(@Argument Severity minSeverity,
                                       @ContextValue(name = WebSocketTenantInterceptor.TENANT, required = false) String tenant) {
        String t = tenant != null ? tenant : TenantContext.current();
        return stream.stream(t, minSeverity == null ? Severity.WARNING : minSeverity)
                .map(a -> new AlertView(a.alertId(), a.patientId(), a.ruleCode(), a.severity(), "OPEN",
                        a.message(), a.occurredAt(), null));
    }
}
