package com.vitalink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * VitalLink — connected-care SaaS for remote patient monitoring (RPM).
 *
 * <p>Modular monolith organised by DDD bounded contexts (patient, device, telemetry,
 * alerting, notification, copilot). Contexts talk to each other through domain events
 * (transactional outbox → Kafka), never by reaching into each other's tables, so any
 * context can be extracted into its own service later without a rewrite.
 */
@SpringBootApplication
@EnableScheduling
@ConfigurationPropertiesScan
public class VitalLinkApplication {
    public static void main(String[] args) {
        SpringApplication.run(VitalLinkApplication.class, args);
    }
}
