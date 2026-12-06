package com.vitalink.shared;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes domain events to the outbox inside the caller's transaction (MANDATORY),
 * and also publishes them in-process so same-JVM listeners (e.g. GraphQL subscriptions)
 * react with zero latency.
 */
@Component
public class EventPublisher {

    private final OutboxRepository outbox;
    private final ObjectMapper mapper;
    private final ApplicationEventPublisher inProcess;
    private final TopicRouter router;

    public EventPublisher(OutboxRepository outbox, ObjectMapper mapper,
                          ApplicationEventPublisher inProcess, TopicRouter router) {
        this.outbox = outbox;
        this.mapper = mapper;
        this.inProcess = inProcess;
        this.router = router;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(DomainEvent event) {
        try {
            String json = mapper.writeValueAsString(new EventEnvelope(event.eventType(), event.tenantId(), event));
            outbox.save(new OutboxEvent(event.aggregateType(), event.aggregateId(),
                    event.eventType(), router.topicFor(event), json));
            inProcess.publishEvent(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise " + event.eventType(), e);
        }
    }

    /** Envelope on the wire: consumers dispatch on {@code type} without reflection tricks. */
    public record EventEnvelope(String type, String tenantId, Object data) {}
}
