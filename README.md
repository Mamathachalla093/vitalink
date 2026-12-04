# VitalLink — Connected Care Platform

[![CI](https://github.com/Mamathachalla093/vitalink/actions/workflows/ci.yml/badge.svg)](https://github.com/Mamathachalla093/vitalink/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange) ![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f) ![GraphQL](https://img.shields.io/badge/API-GraphQL-e10098) ![Kafka](https://img.shields.io/badge/Events-Kafka-231f20) ![RAG](https://img.shields.io/badge/AI-Spring%20AI%20%7C%20LangChain4j-14b8a6) [![Live demo](https://img.shields.io/badge/Live%20demo-Streamlit-ff4b4b)](https://vitalink-care.streamlit.app)

**▶ Live interactive demo: https://vitalink-care.streamlit.app** ([source](showcase/)) · **Source:** https://github.com/Mamathachalla093/vitalink

**A remote patient monitoring (RPM) SaaS for health systems.** Connected medical devices (pulse oximeters,
blood pressure cuffs, scales) stream readings into the platform. A clinical rules engine, driven by events,
turns those readings into ranked alerts for the care team. A **RAG clinical copilot** answers questions from
device manuals (IFUs) and care protocols, cites its sources, and works on de-identified patient context.

Stack: **Java 21 · Spring Boot 3.5 · Spring for GraphQL · PostgreSQL + pgvector · MongoDB · Kafka · RabbitMQ ·
Spring AI · LangChain4j · Angular 20 · React 19 · Docker · Kubernetes · GitLab CI · SAFe**

```
 Devices ──► Kafka device.telemetry.v1 ──► Telemetry context ──► Observation (Postgres)
                                                  │ outbox
                                                  ▼
                                   Kafka clinical.events.v1 ──► Alerting context (rule engine)
                                                                        │ outbox
                                                                        ▼
                     Angular console ◄── GraphQL subscription ◄── Kafka clinical.alerts.v1 ──► RabbitMQ ──► pager / SMS / digest
                            │                                            └──► Audit log (MongoDB)
                            ▼
                  GraphQL API ──► Copilot ──► hybrid retrieval (pgvector + tsvector, RRF) ──► LLM rerank ──► LLM (+ tools)
                                     └── Spring AI engine  |  LangChain4j engine  (switchable per request)
 React Knowledge Ops ──► REST /api/knowledge (ingest · retrieval debugger · evaluation)
```

## Why this project exists
I built it to show that I can do the work in two job descriptions, using the same kind of system a
healthcare / medical-device SaaS company runs. See **[docs/company-analysis.md](docs/company-analysis.md)**
for the research, and **[docs/jd-coverage.md](docs/jd-coverage.md)** for a line-by-line map from each JD
requirement to the code that meets it.

## Highlights
| Area | What's implemented |
|---|---|
| **Domain-driven design** | Bounded contexts (patient, device, telemetry, alerting, notification, copilot) as a modular monolith. Aggregates enforce invariants (device lifecycle state machine, alert lifecycle). Contexts communicate only through events. |
| **Event-driven** | Transactional outbox → Kafka (no dual writes), idempotent consumers, keys per patient for ordering, retry + dead-letter topics. RabbitMQ handles notification work queues with a DLX. |
| **GraphQL** | Queries, mutations and **subscriptions** (graphql-ws with JWT on `connection_init`). `@BatchMapping` prevents N+1. Custom scalars, typed errors, method-level security. Breaking-change checks on the schema in CI. |
| **Java 21** | Records, sealed interfaces with exhaustive pattern-matching `switch`, virtual threads (Tomcat, listeners, and a 10k-device simulator), `SequencedCollection`. |
| **RAG** | Two pipelines (Spring AI and LangChain4j) over pgvector. Section-aware and fixed-window chunking. **Hybrid dense + lexical retrieval with Reciprocal Rank Fusion**, LLM listwise reranking, citations, tool calling, PHI redaction, and an evaluation harness (recall@5, MRR) used as a CI quality gate. |
| **Healthcare** | LOINC-coded, FHIR-style observations. Checks for physiologically plausible readings. Multi-tenant isolation. HIPAA-style PHI access audit in MongoDB. Minimum-necessary PHI in notifications. Rule → test traceability in the style of IEC 62304. |
| **Interoperability** | HL7 **FHIR R4** `Observation` search API (LOINC + UCUM) so EHRs (Epic, Oracle Health) can pull remote-monitoring data into the chart. |
| **Reliability & safety** | Device **connectivity watchdog** (silent 48 h → event, once per outage). GraphQL **depth and complexity limits**. Per-user **LLM rate limiting** (token bucket). |
| **Architecture as code** | **ArchUnit** tests enforce bounded-context boundaries, cycle-freedom, framework-free clinical logic, and minimum-necessary PHI in notifications. |
| **Production** | Actuator probes, Prometheus metrics (time-to-acknowledge, alerts per rule, copilot latency), OpenTelemetry tracing, hardened K8s manifests (HPA, PDB, restricted PSS), GitLab CI with SAST, secret, dependency and container scanning. |

## Run it locally

**Quickest (Windows):** double-click `run-demo.bat` to start the interactive demo at http://localhost:8501.

Prerequisites: Docker, JDK 21, Maven 3.9, Node 22.

```bash
docker compose -f deploy/docker-compose.yml up -d --build     # infra + platform + Ollama models (first pull takes a while)
./scripts/demo-seed.sh                                         # enrol 3 patients, register + assign devices
docker compose -f deploy/docker-compose.yml --profile sim up -d simulator   # stream telemetry (2 devices deteriorate)

cd web-angular && npm install && npm start     # care console  → http://localhost:4200
cd admin-react && npm install && npm run dev   # knowledge ops → http://localhost:5173
```
- GraphiQL: http://localhost:8080/graphiql (get a token with `curl -X POST localhost:8080/dev/token`)
- RabbitMQ: http://localhost:15672 · Jaeger: http://localhost:16686 · Prometheus: http://localhost:9090
- Switch copilot engine: `askCopilot(question: "...", engine: LANGCHAIN4J)`

Tests: `mvn verify` runs unit tests plus Testcontainers integration tests (Postgres + pgvector, Kafka).

## Repository layout
```
platform/            Spring Boot modular monolith (one package per bounded context)
device-simulator/    Kafka load generator on virtual threads
web-angular/         Care-team console (Angular 20, signals, Apollo, graphql-ws)
admin-react/         Knowledge Ops console (React 19, Vite)
deploy/              docker-compose, Kubernetes (kustomize), Prometheus
showcase/            Interactive Streamlit demo (live monitor, event flow, rule lab, RAG lab, role fit)
loadtest/            k6 GraphQL load test
docs/                company analysis, JD coverage, architecture, ADRs, SAFe artefacts, interview guide
```

> All clinical content, devices and patients here are **synthetic** and for demonstration only. This is not a medical device.
