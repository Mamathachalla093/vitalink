# Features and enablers, prioritised by WSJF

WSJF = (User/Business Value + Time Criticality + Risk Reduction / Opportunity Enablement) ÷ Job Size
(relative Fibonacci estimates)

| Feature / Enabler | UBV | TC | RR/OE | CoD | Size | WSJF | Requirement IDs → tests |
|---|---|---|---|---|---|---|---|
| F1 Critical SpO2 alerting | 13 | 13 | 8 | 34 | 3 | **11.3** | REQ-ALR-001 → `RuleEngineTest.criticalSpo2…` |
| E1 Transactional outbox + DLT | 5 | 8 | 13 | 26 | 3 | **8.7** | REQ-EVT-001 → `TelemetryToAlertIT` |
| F2 HF weight-gain trend rule | 13 | 8 | 5 | 26 | 3 | **8.7** | REQ-ALR-004 → `RuleEngineTest.heartFailureWeightGain…` |
| F3 Live alert subscription | 8 | 5 | 3 | 16 | 2 | **8.0** | REQ-UI-002 |
| F4 Risk-ranked worklist | 8 | 5 | 5 | 18 | 3 | **6.0** | REQ-UI-001 → `RiskScorer` tests, `dashboard.component.spec.ts` |
| F5 Cited RAG copilot | 13 | 3 | 8 | 24 | 8 | **3.0** | REQ-AI-001..005 → `RagBuildingBlocksTest`, eval gate |
| E2 PHI redaction guardrail | 3 | 5 | 13 | 21 | 2 | **10.5** | REQ-SEC-003 → `RagBuildingBlocksTest.phiRedactor…` |
| F6 FHIR Observation export | 5 | 2 | 8 | 15 | 5 | **3.0** | backlog |
