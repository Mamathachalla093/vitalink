package com.vitalink.shared;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TopicRouter {
    private final String clinicalEvents;
    private final String alerts;

    public TopicRouter(@Value("${vitalink.kafka.topics.clinical-events}") String clinicalEvents,
                       @Value("${vitalink.kafka.topics.alerts}") String alerts) {
        this.clinicalEvents = clinicalEvents;
        this.alerts = alerts;
    }

    /** Exhaustive switch over the sealed hierarchy — adding an event forces a routing decision. */
    public String topicFor(DomainEvent event) {
        return switch (event) {
            case DomainEvent.AlertRaised a -> alerts;
            case DomainEvent.AlertAcknowledged a -> alerts;
            case DomainEvent.PatientEnrolled p -> clinicalEvents;
            case DomainEvent.DeviceAssigned d -> clinicalEvents;
            case DomainEvent.DeviceSuspended d -> clinicalEvents;
            case DomainEvent.DeviceConnectivityLost d -> clinicalEvents;
            case DomainEvent.ObservationRecorded o -> clinicalEvents;
        };
    }
}
