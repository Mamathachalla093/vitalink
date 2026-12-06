package com.vitalink.alerting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vitalink.shared.DomainEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Fans alerts out to GraphQL subscribers. Every replica consumes the alerts topic with its
 * own consumer group (random suffix), so a clinician connected to any pod sees every alert.
 */
@Component
public class AlertStream {
    private final Sinks.Many<DomainEvent.AlertRaised> sink = Sinks.many().multicast().directBestEffort();
    private final ObjectMapper mapper;

    public AlertStream(ObjectMapper mapper) { this.mapper = mapper; }

    @KafkaListener(topics = "${vitalink.kafka.topics.alerts}", groupId = "vitalink-stream-${random.uuid}",
                   properties = "auto.offset.reset=latest")
    public void onAlert(String payload) throws Exception {
        JsonNode envelope = mapper.readTree(payload);
        if ("AlertRaised".equals(envelope.path("type").asText())) {
            sink.tryEmitNext(mapper.treeToValue(envelope.get("data"), DomainEvent.AlertRaised.class));
        }
    }

    public Flux<DomainEvent.AlertRaised> stream(String tenantId, Severity minSeverity) {
        return sink.asFlux()
                .filter(a -> a.tenantId().equals(tenantId))
                .filter(a -> Severity.valueOf(a.severity()).atLeast(minSeverity));
    }
}
