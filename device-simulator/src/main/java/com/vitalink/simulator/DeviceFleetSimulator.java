package com.vitalink.simulator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simulates a fleet of home medical devices publishing telemetry to Kafka.
 * One virtual thread per device (Java 21) — 10,000 simulated devices cost a few MB of heap,
 * which makes it a realistic load generator for the ingestion pipeline.
 *
 * <pre>
 *   java -jar vitalink-device-simulator.jar --devices=OX-0001:PULSE_OXIMETER,BP-0001:BP_CUFF \
 *        --tenant=demo-health --interval=5s --deteriorate=OX-0001
 * </pre>
 */
public class DeviceFleetSimulator {

    enum Kind { PULSE_OXIMETER, BP_CUFF, WEIGHT_SCALE, GLUCOMETER }

    record Reading(UUID messageId, String tenantId, String deviceSerial, String vitalSign, double value, Instant measuredAt) {}

    record SimDevice(String serial, Kind kind, boolean deteriorating) {}

    public static void main(String[] args) throws Exception {
        Map<String, String> opts = parse(args);
        String bootstrap = opts.getOrDefault("bootstrap", System.getenv().getOrDefault("KAFKA_BOOTSTRAP", "localhost:9092"));
        String tenant = opts.getOrDefault("tenant", "demo-health");
        String topic = opts.getOrDefault("topic", "device.telemetry.v1");
        Duration interval = Duration.parse("PT" + opts.getOrDefault("interval", "5s").toUpperCase());
        Set<String> deteriorating = new HashSet<>(Arrays.asList(opts.getOrDefault("deteriorate", "").split(",")));

        List<SimDevice> fleet = new ArrayList<>();
        for (String spec : opts.getOrDefault("devices", "OX-0001:PULSE_OXIMETER,BP-0001:BP_CUFF,WS-0001:WEIGHT_SCALE").split(",")) {
            String[] p = spec.split(":");
            fleet.add(new SimDevice(p[0], Kind.valueOf(p[1]), deteriorating.contains(p[0])));
        }

        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        props.put(ProducerConfig.LINGER_MS_CONFIG, 20);

        ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        AtomicLong sent = new AtomicLong();

        try (var producer = new KafkaProducer<String, String>(props);
             var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            System.out.printf("Simulating %d devices for tenant %s every %s → %s%n", fleet.size(), tenant, interval, topic);
            for (SimDevice device : fleet) {
                executor.submit(() -> {
                    int tick = 0;
                    while (!Thread.currentThread().isInterrupted()) {
                        for (Reading r : readings(device, tenant, tick++)) {
                            producer.send(new ProducerRecord<>(topic, device.serial(), json.writeValueAsString(r)));
                            sent.incrementAndGet();
                        }
                        Thread.sleep(interval.toMillis());
                    }
                    return null;
                });
            }
            while (true) {
                Thread.sleep(10_000);
                System.out.printf("%s readings sent: %d%n", Instant.now(), sent.get());
            }
        }
    }

    /** Plausible physiology with noise; "deteriorating" devices drift toward alert thresholds. */
    static List<Reading> readings(SimDevice d, String tenant, int tick) {
        var rnd = ThreadLocalRandom.current();
        double drift = d.deteriorating() ? Math.min(tick, 40) : 0;
        Instant now = Instant.now();
        return switch (d.kind()) {
            case PULSE_OXIMETER -> List.of(
                    reading(d, tenant, "SPO2", clamp(97 - drift * 0.25 + rnd.nextGaussian(), 70, 100), now),
                    reading(d, tenant, "HEART_RATE", Math.round(74 + drift * 1.5 + rnd.nextGaussian() * 4), now));
            case BP_CUFF -> List.of(
                    reading(d, tenant, "SYSTOLIC_BP", Math.round(128 + drift * 1.4 + rnd.nextGaussian() * 6), now),
                    reading(d, tenant, "DIASTOLIC_BP", Math.round(82 + drift * 0.5 + rnd.nextGaussian() * 4), now));
            case WEIGHT_SCALE -> List.of(reading(d, tenant, "BODY_WEIGHT",
                    Math.round((82 + drift * 0.08 + rnd.nextGaussian() * 0.2) * 10) / 10.0, now));
            case GLUCOMETER -> List.of(reading(d, tenant, "GLUCOSE", Math.round(120 + drift * 5 + rnd.nextGaussian() * 15), now));
        };
    }

    static Reading reading(SimDevice d, String tenant, String sign, double value, Instant at) {
        return new Reading(UUID.randomUUID(), tenant, d.serial(), sign, value, at);
    }

    static double clamp(double v, double lo, double hi) { return Math.round(Math.max(lo, Math.min(hi, v)) * 10) / 10.0; }

    static Map<String, String> parse(String[] args) {
        Map<String, String> m = new HashMap<>();
        for (String a : args) if (a.startsWith("--") && a.contains("=")) m.put(a.substring(2, a.indexOf('=')), a.substring(a.indexOf('=') + 1));
        return m;
    }
}
