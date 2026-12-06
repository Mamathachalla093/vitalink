# ADR-003: Kafka for events, RabbitMQ for notification work

**Decision.** Kafka is the durable, replayable, ordered-per-key **event log** that several contexts read
independently. RabbitMQ carries **commands and work items** that need per-message acknowledgement, TTL, priority
routing by severity (`alert.critical.#` → pager) and dead-lettering for failed deliveries.

**Why not only Kafka?** Per-message retry with DLQ, TTL on pager messages and routing-key fan-out are native in
RabbitMQ and would have to be built by hand on Kafka.
