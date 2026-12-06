package com.vitalink.notification;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ topology for care-team notifications. Kafka is the durable event log
 * (replayable, ordered per patient); RabbitMQ is the work queue for side effects that need
 * per-message ack, retry and dead-lettering (pager, SMS, email) — each tool where it fits.
 */
@Configuration
public class RabbitConfig {
    public static final String EXCHANGE = "care-team.notifications";
    public static final String DLX = "care-team.notifications.dlx";
    public static final String PAGER_QUEUE = "notify.pager";
    public static final String DIGEST_QUEUE = "notify.digest";
    public static final String DEAD_LETTER_QUEUE = "notify.dead-letter";

    @Bean TopicExchange notificationsExchange() { return new TopicExchange(EXCHANGE, true, false); }
    @Bean FanoutExchange deadLetterExchange() { return new FanoutExchange(DLX, true, false); }

    @Bean Queue pagerQueue() {
        return QueueBuilder.durable(PAGER_QUEUE).deadLetterExchange(DLX).ttl(15 * 60_000).build();
    }
    @Bean Queue digestQueue() {
        return QueueBuilder.durable(DIGEST_QUEUE).deadLetterExchange(DLX).build();
    }
    @Bean Queue deadLetterQueue() { return QueueBuilder.durable(DEAD_LETTER_QUEUE).build(); }

    @Bean Binding pagerBinding() { return BindingBuilder.bind(pagerQueue()).to(notificationsExchange()).with("alert.critical.#"); }
    @Bean Binding digestBinding() { return BindingBuilder.bind(digestQueue()).to(notificationsExchange()).with("alert.*.#"); }
    @Bean Binding dlqBinding() { return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()); }

    @Bean MessageConverter jsonMessageConverter() { return new Jackson2JsonMessageConverter(); }
}
