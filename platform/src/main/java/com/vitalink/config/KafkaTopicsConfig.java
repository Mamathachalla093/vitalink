package com.vitalink.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration
public class KafkaTopicsConfig {

    // 12 partitions keyed by patient/device id → ordered per patient, parallel across patients
    @Bean NewTopic telemetryTopic(@Value("${vitalink.kafka.topics.telemetry}") String name) {
        return TopicBuilder.name(name).partitions(12).replicas(1).config("retention.ms", String.valueOf(7L * 24 * 3600 * 1000)).build();
    }
    @Bean NewTopic clinicalEventsTopic(@Value("${vitalink.kafka.topics.clinical-events}") String name) {
        return TopicBuilder.name(name).partitions(12).replicas(1).build();
    }
    @Bean NewTopic alertsTopic(@Value("${vitalink.kafka.topics.alerts}") String name) {
        return TopicBuilder.name(name).partitions(6).replicas(1).build();
    }

    /** Retry with exponential back-off, then park the poison message on <topic>.DLT instead of blocking the partition. */
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template) {
        var backOff = new ExponentialBackOff(500, 2.0);
        backOff.setMaxElapsedTime(10_000);
        var handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), backOff);
        handler.addNotRetryableExceptions(com.fasterxml.jackson.core.JsonProcessingException.class);
        return handler;
    }
}
