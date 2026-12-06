package com.vitalink.notification;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Delivers notifications. Channel adapters (PagerDuty, Twilio SMS, SES email) would plug in
 * behind {@link #deliver}; an exception rejects the message and RabbitMQ dead-letters it.
 */
@Component
public class NotificationWorker {
    private static final Logger log = LoggerFactory.getLogger(NotificationWorker.class);
    private final MeterRegistry metrics;

    public NotificationWorker(MeterRegistry metrics) { this.metrics = metrics; }

    @RabbitListener(queues = RabbitConfig.PAGER_QUEUE)
    public void page(CareTeamNotification n) {
        deliver("pager", n);
    }

    @RabbitListener(queues = RabbitConfig.DIGEST_QUEUE)
    public void digest(CareTeamNotification n) {
        deliver("digest", n);
    }

    @RabbitListener(queues = RabbitConfig.DEAD_LETTER_QUEUE)
    public void deadLetter(CareTeamNotification n) {
        log.error("NOTIFICATION_DEAD_LETTERED alert={} tenant={}", n.alertId(), n.tenantId());
        metrics.counter("vitalink.notifications.dead_lettered").increment();
    }

    private void deliver(String channel, CareTeamNotification n) {
        log.info("[{}] {} alert {} for patient {} → {}", channel, n.severity(), n.ruleCode(), n.patientId(), n.deepLink());
        metrics.counter("vitalink.notifications.sent", "channel", channel, "severity", n.severity()).increment();
    }
}
