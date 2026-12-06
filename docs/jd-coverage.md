# Job-Description Coverage Map

Every requirement in both postings, mapped to where VitalLink demonstrates it.

## AKAASA / Haystack partner: Java Full Stack Engineer (healthcare SaaS)
| Requirement | Where |
|---|---|
| Java (Java 21 ideal) | `pom.xml` (`java.version=21`). Sealed `DomainEvent` with exhaustive `switch` in `shared/TopicRouter`; sealed `ClinicalRule` with record variants; virtual threads (`spring.threads.virtual.enabled`, `DeviceFleetSimulator`); `List.getFirst()/getLast()` (SequencedCollection); pattern-matching `switch` in `GraphQlErrorResolver` |
| Spring Boot | `platform/` (Boot 3.5): web, GraphQL, JPA, Mongo, Kafka, AMQP, Security, Actuator |
| Angular front end | `web-angular/`: standalone components, signals, `input()`, control flow (`@for/@if`), lazy routes, Apollo |
| Strong GraphQL: design and build APIs | `resources/graphql/schema.graphqls`; `graphql/*Controller` (queries, mutations, **subscriptions**, `@BatchMapping` against N+1, `@SchemaMapping`), custom scalars, typed errors, JWT over graphql-ws, `@PreAuthorize` per field, schema-diff gate in CI |
| Postgres | Flyway `V1`–`V4` (`V4__engagement.sql` adds `care_touch` and a tenant/time index); native `DISTINCT ON` query; `SKIP LOCKED` outbox polling; pgvector HNSW; `tsvector` GIN |
| Docker | `platform/Dockerfile` (layered, non-root, ZGC), `deploy/docker-compose.yml` with 11 services |
| Kubernetes | `deploy/k8s/base`: probes, HPA tied to partition count, PDB, restricted Pod Security, topology spread, graceful shutdown |
| Kafka | Topics with partitioning by patient, idempotent producer, outbox relay, 4 consumer groups, retry with back-off plus DLT (`KafkaTopicsConfig`) |
| Domain-driven design | One package per bounded context; aggregates `Patient`, `Device` (state machine), `Alert`; domain events; tenant as part of identity; framework-free rule engine |
| Event-driven design | Ingestion → `ObservationRecorded` → Alerting → `AlertRaised` → Notifications / Stream / Audit, all asynchronous and decoupled |
| Business impact | `engagement/`: Billing & Engagement Radar for the 2026 RPM codes (99445/99454, 99470/99457); ranked worklist, revenue at risk, privacy-safe outreach; see `docs/engagement-radar.md` |
| SaaS product development | Multi-tenancy (JWT `tenant` claim → `TenantContext` → every query), propagated across threads with Micrometer context-propagation |
| Healthcare / medical devices | LOINC/UCUM observations, plausibility filter, device lifecycle, clinical rules with tests that trace back to requirements, PHI audit, minimum-necessary notifications |
| SAFe | `docs/safe/`: PI objectives, features and enablers with WSJF, ART and team topology, Definition of Done |
| Healthcare interoperability | `fhir/FhirObservationController`: FHIR R4 searchset Bundle |
| GitLab / GitHub | `.github/workflows/ci.yml` (backend with Testcontainers, Angular, React, showcase, Docker); `.gitlab-ci.yml`: build, test (Testcontainers on dind), SAST, secret, dependency and container scanning, image push, kustomize deploy, manual production release |

## BeaconFire: Java Full Stack Developer with AI Integration
| Requirement | Where |
|---|---|
| Java 8/17, Spring Boot | Java 21 superset; Spring Boot 3.5 |
| SQL **and** NoSQL | Postgres (JPA + JdbcTemplate); MongoDB audit log (`shared/AuditEntry`, `AuditRepository`) |
| Kafka **and** RabbitMQ | Kafka for the event log; RabbitMQ topic exchange, pager and digest queues, DLX (`notification/RabbitConfig`) |
| Angular 2+, React.js, HTML5, CSS, JS, TS | `web-angular/` (Angular 20, TS) and `admin-react/` (React 19, TS, Vite) |
| Clean, maintainable, reusable code | Ports and adapters (`CopilotEngine` with two adapters), pure domain classes, small services |
| Testing | ArchUnit architecture tests; JUnit 5 + AssertJ unit tests; Testcontainers end-to-end test (`TelemetryToAlertIT`); Angular component spec with `ApolloTestingController` |
| Code reviews | `docs/safe/definition-of-done.md` review checklist; GitLab MR pipeline gates |
| Agile Scrum, full lifecycle | `docs/safe/` (iterations inside PIs), ADRs in `docs/adr/` |
| Technical documentation (apps, APIs, deployment) | README, `docs/architecture.md`, GraphQL schema descriptions, ADRs, runbook in the README |
| Ship to production: APIs, monitoring/observability, cost/performance, CI/CD, security | Actuator, Prometheus custom metrics, OTel to Jaeger; virtual threads, HNSW index, batched resolvers; local Ollama keeps inference cost at zero; OAuth2 resource server, RBAC, PHI redaction |
| **RAG pipelines with Spring AI** | `copilot/engine/SpringAiCopilot`, `HybridRetriever` (`VectorStore` + `SearchRequest` filter expressions), `LlmReranker` (structured output `.entity()`), `KnowledgeIngestionService` (`TikaDocumentReader`), tool calling (`@Tool`) |
| **RAG pipelines with LangChain4j** | `config/LangChain4jConfig` (`AiServices`, `EmbeddingStoreContentRetriever` with dynamic tenant filter, `PgVectorEmbeddingStore`), `LangChain4jCopilot` (`Result.sources()` → citations), `EmbeddingStoreIngestor` + `DocumentSplitters.recursive` |
| Vector database integration | pgvector (two stores, HNSW, cosine) |
| Chunking strategies | `copilot/rag/ChunkingStrategy` (sealed: `FixedWindow` with overlap and boundary snapping, `SectionAware` with heading-path metadata) and LangChain4j's recursive splitter |
| Embeddings | `nomic-embed-text` (768-d) via Ollama in both frameworks |
| Retrieval optimisation | Hybrid dense + lexical search, **Reciprocal Rank Fusion**, candidate-k vs top-k, similarity threshold, tenant pre-filtering |
| Reranking | `LlmReranker` (listwise LLM rerank with graceful fallback); a cross-encoder can replace it through the same interface |
| Evaluation | `RagEvaluationService` + `knowledge/eval-set.json` → recall@5 and MRR per retrieval mode; CI quality gate |
| AI/LLM concepts | Grounding, citations, tool use, guardrails (PHI redaction, no-dosing rule), prompt shared across engines for fair A/B comparison |
| Weblogic / Tomcat | Embedded Tomcat on virtual threads |
