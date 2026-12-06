<div align="center">

<img src="docs/assets/banner.svg" alt="VitalLink" width="100%"/>

[![CI](https://github.com/Mamathachalla093/vitalink/actions/workflows/ci.yml/badge.svg)](https://github.com/Mamathachalla093/vitalink/actions/workflows/ci.yml)
[![Live demo](https://img.shields.io/badge/▶_Live_demo-Streamlit-ff4b4b?style=for-the-badge)](https://vitalink-care.streamlit.app)
[![Billing radar](https://img.shields.io/badge/💰_Billing_radar-read_the_case-fbbf24?style=for-the-badge)](docs/engagement-radar.md)

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk) ![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5-6db33f?logo=springboot) ![GraphQL](https://img.shields.io/badge/API-GraphQL-e10098?logo=graphql) ![Kafka](https://img.shields.io/badge/Events-Kafka-231f20?logo=apachekafka) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-pgvector-336791?logo=postgresql) ![MongoDB](https://img.shields.io/badge/Audit-MongoDB-47a248?logo=mongodb) ![Angular](https://img.shields.io/badge/Angular-20-dd0031?logo=angular) ![React](https://img.shields.io/badge/React-19-61dafb?logo=react) ![Kubernetes](https://img.shields.io/badge/K8s-ready-326ce5?logo=kubernetes) ![FHIR](https://img.shields.io/badge/HL7-FHIR_R4-e34c26)

**Remote patient monitoring that catches deterioration early, and keeps the clinic's monthly revenue from slipping away.**

</div>

---

## 💰 New: Billing & Engagement Radar

<div align="center">
<img src="docs/assets/radar-demo.gif" alt="Radar re-ranks as the care team acts" width="92%"/>
<br/><sub>▲ Real engine output: each call or reading re-ranks the worklist and moves money from <b>at risk</b> to <b>earned</b>.</sub>
<br/><br/>
<img src="docs/assets/rpm-codes-2026.svg" alt="2026 RPM codes" width="92%"/>
</div>

<table>
<tr>
<td align="center" width="25%">🔴<br/><b>Silent</b><br/><sub>no reading for 3+ days</sub><br/>→ call today</td>
<td align="center" width="25%">🟠<br/><b>At risk</b><br/><sub>pace below 16 days</sub><br/>→ reading reminder</td>
<td align="center" width="25%">🟣<br/><b>Needs care time</b><br/><sub>under 20 min / no live call</sub><br/>→ check-in call</td>
<td align="center" width="25%">🟢<br/><b>On track</b><br/><sub>codes secured</sub><br/>→ nothing to do</td>
</tr>
</table>

```mermaid
flowchart LR
  A[📟 Readings] --> E{{💰 Radar engine}}
  B[📞 Logged calls] --> E
  C[🧑 Program · age] --> E
  E --> W[📋 Who to call today]
  E --> REV[💵 Earned vs at risk]
  W --> M[💬 Privacy-safe text]
  style E fill:#fbbf24,color:#0b1220,stroke:#f59e0b
```

<details>
<summary><b>📊 Full dashboard (click)</b></summary>

![Billing radar](docs/assets/billing-radar.png)
</details>

<details>
<summary><b>🔌 GraphQL (click)</b></summary>

```graphql
{ engagementSummary { silent atRisk revenueEarned revenueAtRisk }
  billingRadar(first: 5) { displayName status priority revenueAtRisk recommendedAction outreachMessage } }

mutation { logCareTouch(input: {patientId: "…", minutes: 12, interactive: true, channel: PHONE}) { id } }
```
</details>

---

## 🩺 The platform

```mermaid
flowchart LR
  subgraph Devices
    OX[🫁 Oximeter]
    BP[🩸 BP cuff]
    SC[⚖️ Scale]
  end
  Devices -->|Kafka telemetry| TEL[📡 Telemetry]
  TEL -->|outbox| RULES[🧪 Rule engine]
  RULES -->|outbox| ALR[🚨 Alerts]
  ALR -->|GraphQL subscription| UI[🖥️ Angular console]
  ALR -->|RabbitMQ| NOTE[📟 Pager · SMS]
  ALR --> AUD[(🗂️ Audit · MongoDB)]
  TEL --> RADAR[💰 Billing radar]
  UI --> COP[🧠 RAG copilot]
  COP --> VEC[(pgvector + tsvector · RRF)]
  EHR[🏥 Epic / Oracle Health] -->|FHIR R4| TEL
  style RADAR fill:#fbbf24,color:#0b1220
```

<table>
<tr>
<td align="center">🧱<br/><b>DDD</b><br/><sub>7 bounded contexts</sub></td>
<td align="center">📨<br/><b>Outbox</b><br/><sub>no dual writes</sub></td>
<td align="center">⚡<br/><b>Virtual threads</b><br/><sub>10k-device sim</sub></td>
<td align="center">🧠<br/><b>Hybrid RAG</b><br/><sub>Spring AI · LangChain4j</sub></td>
<td align="center">🔐<br/><b>Multi-tenant</b><br/><sub>JWT · roles · PHI audit</sub></td>
<td align="center">🏛️<br/><b>ArchUnit</b><br/><sub>rules as tests</sub></td>
</tr>
</table>

---

## ✅ Proof, not promises

| | Check | Where |
|---|---|---|
| 🟢 | Builds and tests on every push | [![CI](https://github.com/Mamathachalla093/vitalink/actions/workflows/ci.yml/badge.svg)](https://github.com/Mamathachalla093/vitalink/actions/workflows/ci.yml) |
| 💰 | Billing rules pinned by unit tests | [`BillingReadinessEngineTest`](platform/src/test/java/com/vitalink/engagement/BillingReadinessEngineTest.java) |
| 🧪 | Clinical rules traced to requirements | [`RuleEngineTest`](platform/src/test/java/com/vitalink/alerting/RuleEngineTest.java) |
| 🏛️ | Boundaries enforced (billing + clinical logic stay framework-free) | [`ArchitectureTest`](platform/src/test/java/com/vitalink/architecture/ArchitectureTest.java) |
| 🔁 | Live demo = same numbers as Java | [`test_engine.py`](showcase/test_engine.py) |
| 🔒 | Texts never reveal a condition | `outreachMessagesNeverRevealTheCondition` |

---

<details>
<summary><b>🚀 Run it locally</b></summary>

```bash
docker compose -f deploy/docker-compose.yml up -d --build
./scripts/demo-seed.sh
docker compose -f deploy/docker-compose.yml --profile sim up -d simulator
cd web-angular && npm install && npm start      # http://localhost:4200
cd admin-react && npm install && npm run dev    # http://localhost:5173
```
GraphiQL → http://localhost:8080/graphiql · `mvn verify` runs unit, ArchUnit and Testcontainers tests.
</details>

<details>
<summary><b>🗂️ Repository map</b></summary>

```
platform/          Spring Boot modular monolith (one package per bounded context)
  └─ engagement/   💰 Billing & Engagement Radar
device-simulator/  Kafka load generator on virtual threads
web-angular/       Care-team console      admin-react/  Knowledge Ops console
showcase/          Live Streamlit demo    deploy/       docker-compose · Kubernetes
docs/              architecture · ADRs · SAFe · interview guide · JD coverage
```
</details>

<div align="center">

[![Architecture](https://img.shields.io/badge/📐-Architecture-0f3d4a?style=flat-square)](docs/architecture.md)
[![Radar](https://img.shields.io/badge/💰-Billing_radar-fbbf24?style=flat-square)](docs/engagement-radar.md)
[![ADRs](https://img.shields.io/badge/🧭-ADRs-0f3d4a?style=flat-square)](docs/adr)
[![JD map](https://img.shields.io/badge/🎯-JD_coverage-0f3d4a?style=flat-square)](docs/jd-coverage.md)
[![Interview](https://img.shields.io/badge/🎤-Interview_guide-0f3d4a?style=flat-square)](docs/interview-guide.md)

<sub>Built by <a href="https://github.com/Mamathachalla093">Mamatha Challa</a> · synthetic data only · not a medical device</sub>
</div>
