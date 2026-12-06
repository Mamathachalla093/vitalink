# Program Increment 26.4: Team "Signal" objectives (illustrative)

ART: Connected Care ART · PI length: 5 iterations + 1 IP iteration · Business owners: CMIO, VP Product

| # | Objective | BV (1–10) | Type |
|---|---|---|---|
| 1 | Clinicians see CRITICAL alerts on the console within 5 s of device measurement (p95) | 10 | Committed |
| 2 | Heart-failure weight-trend rule live for pilot tenants, with clinical sign-off | 9 | Committed |
| 3 | Live alert feed via GraphQL subscriptions replaces 30 s polling | 7 | Committed |
| 4 | Copilot answers IFU / protocol questions with citations; hybrid recall@5 ≥ 0.8 | 8 | Committed |
| 5 | Outbox and DLT enabler: zero lost events in chaos test (broker restart) | 8 | Committed (enabler) |
| 6 | LangChain4j engine A/B against Spring AI on the golden set; recommendation report | 5 | Uncommitted |
| 7 | FHIR R4 `Observation` export endpoint for EHR integration | 4 | Uncommitted |

**Risks (ROAMed):** model latency on CPU-only nodes (Mitigated: GPU node pool request); clinical sign-off
lead time for new rules (Owned: clinical safety officer); Kafka capacity at 10k devices (Accepted: load test with
the simulator in iteration 2).
