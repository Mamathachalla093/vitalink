# ADR-002: Transactional outbox for domain events

**Context.** Saving an alert and then publishing to Kafka are two writes. If the process crashes between them,
the system either has an alert nobody is notified about or a notification for an alert that doesn't exist. In a
clinical system both outcomes are unacceptable.

**Decision.** `EventPublisher` writes the event to `outbox_event` in the same database transaction as the
aggregate (`Propagation.MANDATORY` enforces this). `OutboxRelay` polls with `FOR UPDATE SKIP LOCKED`, publishes
with an idempotent producer (`acks=all`), and marks rows as published.

**Consequences.** At-least-once delivery, so consumers are idempotent (observation id = device messageId; alerts
are deduplicated per rule within a window). Latency is about the poll interval (500 ms). Debezium CDC can later
replace the poller without changing producers.
