# Architecture

## Context map
```mermaid
flowchart LR
  subgraph Edge
    DEV[Home devices / hub] -->|device.telemetry.v1| K[(Kafka)]
  end
  subgraph Platform[VitalLink platform - modular monolith]
    T[Telemetry context] -->|outbox: ObservationRecorded| K
    K --> A[Alerting context]
    A -->|outbox: AlertRaised| K
    K --> N[Notification bridge]
    K --> S[Alert stream]
    K --> AU[Audit]
    P[Patient context] --- D[Device context]
    C[Copilot context]
    E[Engagement context: Billing radar]
    G[GraphQL API]
  end
  K --> T
  N --> R[(RabbitMQ)] --> W[Pager / SMS / Digest workers]
  AU --> M[(MongoDB audit_log)]
  T & A & P & D --> PG[(Postgres)]
  C --> PGV[(pgvector + tsvector)]
  E -. reads .-> T
  E -. reads .-> P
  E --> PG
  C --> LLM[Ollama: llama3.1 + nomic-embed]
  S -- graphql-ws --> UI[Angular care console]
  G --> UI
  C --> OPS[React knowledge ops]
```

## Key flows
1. **Telemetry → alert.** `TelemetryIngestionService` deduplicates on `messageId`, rejects implausible values,
   and checks that the device is ACTIVE and assigned. It then persists an `Observation` and writes
   `ObservationRecorded` to the **outbox** in the same transaction. `OutboxRelay` publishes to Kafka. `AlertService`
   consumes the event, loads 72 h of history, runs `RuleEngine`, deduplicates alerts per rule within 30 min, saves
   the `Alert`, and emits `AlertRaised` (also through the outbox).
2. **Alert fan-out.** `AlertRaised` reaches three independent consumer groups: notifications (Kafka → RabbitMQ
   with a routing key by severity), live UI (each pod has its own group, which pushes to a Reactor sink and then
   to GraphQL subscribers), and audit (MongoDB).
3. **Copilot.** Redact PHI → hybrid retrieve (dense top-20 plus lexical top-20, fused with RRF) → LLM rerank to
   top-6 → grounded prompt with numbered context → optional `recentVitals` tool call (tenant-checked and audited)
   → answer with citations. The LangChain4j engine runs the same flow through `AiServices`, so the two pipelines
   can be compared on identical prompts.

4. **Billing & Engagement Radar.** `EngagementService` loads reading timestamps for the month (a lightweight
   `ReadingStamp` projection), the last reading per patient, and logged `CareTouch` minutes: four queries in total.
   It builds one `PatientMonth` per patient and hands them to the framework-free `BillingReadinessEngine`, which
   returns a ranked worklist with codes, revenue at risk, the next action and a privacy-safe message. Engagement
   is a leaf context: it reads `patient` and `telemetry`, and ArchUnit stops anything from depending on it.
   Details: [engagement-radar.md](engagement-radar.md).

## Decisions (see `adr/`)
- ADR-001: Modular monolith first, with service extraction along bounded-context lines later.
- ADR-002: Transactional outbox instead of dual writes.
- ADR-003: Kafka for the event log, RabbitMQ for notification work queues.
- ADR-004: Hybrid retrieval with RRF on Postgres instead of a separate search cluster.
- ADR-005: Two AI frameworks behind one port.

## Scaling notes
- Telemetry has 12 partitions keyed by device serial. Ordering is preserved per device, and up to 12 consumers
  run in parallel. The HPA maximum is aligned with this.
- Observations are indexed on `(tenant, patient, effective_at desc)`. At scale, partition the table by month
  (pg_partman) or move raw telemetry to TimescaleDB, keeping Postgres for aggregates.
- The outbox relay uses `SKIP LOCKED`, so every replica can relay without double-sending.
- Virtual threads let blocking JDBC and Kafka code scale without reactive rewrites.
