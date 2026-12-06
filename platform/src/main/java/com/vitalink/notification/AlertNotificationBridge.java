package com.vitalink.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vitalink.shared.DomainEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka → RabbitMQ bridge: turns AlertRaised events into routed notification work items. */
@Component
public class AlertNotificationBridge {
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;

    public AlertNotificationBridge(RabbitTemplate rabbit, ObjectMapper mapper) {
        this.rabbit = rabbit;
        this.mapper = mapper;
    }

    @KafkaListener(topics = "${vitalink.kafka.topics.alerts}", groupId = "vitalink-notifications")
    public void onAlert(String payload) throws Exception {
        JsonNode envelope = mapper.readTree(payload);
        if (!"AlertRaised".equals(envelope.path("type").asText())) return;
        var a = mapper.treeToValue(envelope.get("data"), DomainEvent.AlertRaised.class);
        var notification = new CareTeamNotification(a.alertId(), a.tenantId(), a.patientId(), a.severity(),
                a.ruleCode(), "/patients/" + a.patientId() + "?alert=" + a.alertId(), a.occurredAt());
        String routingKey = "alert." + a.severity().toLowerCase() + "." + a.tenantId();
        rabbit.convertAndSend(RabbitConfig.EXCHANGE, routingKey, notification);
    }
}
