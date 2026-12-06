package com.vitalink.shared;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

/** Relays committed outbox rows to Kafka (at-least-once; consumers are idempotent). */
@Component
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final Counter relayed;

    public OutboxRelay(OutboxRepository outbox, KafkaTemplate<String, String> kafka, MeterRegistry metrics) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.relayed = Counter.builder("vitalink.outbox.relayed").description("Events relayed to Kafka").register(metrics);
    }

    @Scheduled(fixedDelayString = "${vitalink.outbox.poll-interval-ms}")
    @Transactional
    public void relay() {
        for (OutboxEvent event : outbox.findUnpublished(Limit.of(200))) {
            try {
                // key = aggregate id → per-patient ordering inside a partition
                kafka.send(event.getTopic(), event.getAggregateId(), event.getPayload()).get(5, TimeUnit.SECONDS);
                event.markPublished();
                relayed.increment();
            } catch (Exception e) {
                log.warn("Outbox relay paused at event {} ({}): {}", event.getId(), event.getEventType(), e.getMessage());
                return; // keep ordering; retry on the next tick
            }
        }
    }
}
