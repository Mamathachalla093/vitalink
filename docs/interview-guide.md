# Interview Guide: Presenting VitalLink

## 30-second pitch
> "I researched the role, a healthcare/medical-device SaaS team on Java 21, GraphQL, Kafka and Angular in SAFe,
> and built a working version of that kind of product. VitalLink takes telemetry from connected devices, runs
> event-driven clinical rules, and pushes ranked alerts to clinicians over GraphQL subscriptions. On top of that
> I added a RAG copilot, built with both Spring AI and LangChain4j, that answers questions from device manuals
> and care protocols with citations. I measure its retrieval quality in CI."

**Business add-on (say it when they ask "what makes it different?"):**
> "Clinics are paid for remote monitoring per patient, per month, and the codes have thresholds. In 2026 CMS added
> 99445 and 99470, so I built a Billing & Engagement Radar. It ranks who the care team should call today, using
> clinical risk plus the revenue at stake, and gives a privacy-safe text to send. The billing rules are plain Java,
> kept framework-free by an ArchUnit rule and pinned by unit tests."

Lead with the domain for AKAASA's client. Lead with the RAG depth for BeaconFire.

## 5-minute live demo script
1. **Worklist** (Angular): patients sorted by risk score. Start the simulator with `--deteriorate=OX-0001`.
2. Within about a minute a **CRITICAL SpO2 alert** appears in the live feed with no page refresh. Explain the path:
   Kafka → outbox → alerting → subscription. **Acknowledge** it and point to the `time_to_ack` metric in Prometheus.
3. **Patient detail**: sparklines; the weight trend triggers `HF_WEIGHT_GAIN_72H`. Explain why trend rules
   beat thresholds for heart failure.
4. **Copilot**: "The patient's oximeter shows E-07, what should they do?" Show the cited answer. Switch the
   engine to LangChain4j and compare. Then ask with a patient ID: "Is this patient deteriorating?" The tool
   call fetches de-identified vitals.
5. **Knowledge Ops** (React): the retrieval debugger shows that the dense column misses "E-07" while lexical
   finds it and RRF puts it first. Run the evaluation and show hybrid beating dense on recall@5 and MRR.
6. **GraphiQL**: show the schema, a batched `patients { latestVitals openAlerts }` query, and the subscription.
7. **Billing radar** (live demo tab "💰 Billing radar"): slide to day 10, log a 10-minute call for a patient and
   watch revenue move from *at risk* to *earned*. In GraphiQL: `billingRadar(first: 5)` and `logCareTouch`.
8. **Code**: `TopicRouter` (sealed exhaustive switch), `EventPublisher` (MANDATORY propagation),
   `ClinicalRule` (sealed records), `.gitlab-ci.yml`.

Before the demo, run the stack once so the Ollama models are pulled. A CPU-only laptop answers in 5–20 s.

## Questions you should expect, with crisp answers
**Why the outbox and not `kafkaTemplate.send()` after save?** A crash between the two writes loses or invents
events. The outbox makes the event part of the same transaction. The relay gives at-least-once delivery, so
consumers are idempotent.

**How do you avoid N+1 in GraphQL?** `@BatchMapping`: Spring wires a DataLoader per field, so a page of 50
patients costs one query for `latestVitals` (a `DISTINCT ON` query) instead of 50.

**How do subscriptions work across 3 pods?** Each pod consumes the alerts topic in its own consumer group, so
every pod sees every alert and pushes to its own WebSocket clients. Authentication happens in `connection_init`
because browsers can't set headers on a WebSocket.

**Why hybrid search?** Embeddings blur exact tokens like error codes and model numbers. Full-text search catches
them, and RRF merges the two rankings without calibrating scores. I measure it: the eval harness reports
recall@5 and MRR for each mode.

**Spring AI vs LangChain4j?** Spring AI integrates more tightly with Boot (auto-config, observability,
`VectorStore`, `.entity()` structured output). LangChain4j has the more declarative `AiServices` and richer RAG
building blocks. I put both behind one port with the same prompt and tools so the comparison is fair.

**How do you keep PHI safe with an LLM?** The model runs locally by default. Free text is redacted with
regexes before prompting. The tool returns de-identified data (age band, not DOB) and is tenant-checked. Every
AI query and PHI read is audited in MongoDB. Notifications carry IDs, not names.

**How does this fit SAFe?** Features and enablers are prioritised by WSJF, PI objectives carry business value,
requirement IDs trace to tests (useful for an IEC 62304 design history file), and the DoD includes clinical
sign-off for new rules. See `docs/safe/`.

**What would you do next?** A FHIR R4 export, Debezium CDC for the outbox, TimescaleDB for raw telemetry,
a cross-encoder reranker, and per-tenant rule configuration with a clinical approval workflow.

**Why is the billing engine not a Spring bean?** Billing rules decide money and change every year. As plain
records and one class they are tested in milliseconds without a database, and ArchUnit fails the build if anyone
adds a framework dependency. `EngagementService` does the I/O (4 queries per radar, no N+1) and passes plain data in.

**How do you avoid leaking PHI in reminder texts?** The text never names a condition or program; a test checks
every status. `care_touch` stores minutes and channel only, no clinical notes.

## Honest limits (say these before they're asked)
- Clinical content, devices and patients are synthetic. Rules are illustrative, not clinically validated.
- Dev authentication uses locally minted HMAC tokens. In production, an OIDC IdP (e.g. Keycloak) is
  configured through `OIDC_ISSUER`.
- The PHI redactor is regex-based. A production system would add an NER-based de-identification service.
- Billing rates are approximate national averages and configurable. Real billing also depends on payer rules,
  consent and documentation that a production system would check.
