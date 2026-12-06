# Billing & Engagement Radar

> Who should the care team contact **today** so patients stay engaged, and the clinic keeps the monthly
> remote-monitoring revenue it has already earned the right to bill?

![Radar demo](assets/radar-demo.gif)

## The problem
Remote patient monitoring (RPM) is paid **per patient, per calendar month**, and each code has a threshold:

| Code | What it needs | Approx. 2026 national rate* |
|---|---|---|
| **99454** | Device readings on **16+ days** in the month | ≈ $48 |
| **99445** *(new in 2026)* | Device readings on **2–15 days** | ≈ $48 |
| **99457** | **20+ minutes** of care-team time, with at least one real-time call | ≈ $54 |
| **99470** *(new in 2026)* | **10–19 minutes** of care-team time, with at least one real-time call | ≈ $26 |

\*Rates vary by locality and year. They live in `application.yml` (`vitalink.engagement.*`) so each clinic
sets its own.

From January 2026, CMS pays for RPM with fewer than 16 days of data (99445) and for 10–19 minutes of management
time (99470). CMS also kept the rule that every management code needs at least one real-time interaction:
phone or video counts, a text message does not.

**The insight behind the radar:** once 99445 pays about the same as 99454, the money is no longer lost at day
15. It is lost when a patient goes **silent** (fewer than 2 reading days, so nothing is billable), and when
the care team is a few **minutes** short of 99457. Both are fixed by the same action: a short call. So the
radar ranks patients by clinical risk *and* by money at stake, and tells the team exactly what to do.

## How it works
```mermaid
flowchart LR
  D[📟 Device readings<br/>telemetry context] --> R
  T[📞 Care-team calls<br/>care_touch table] --> R
  P[🧑 Patient + program<br/>patient context] --> R
  R{{💰 BillingReadinessEngine<br/>pure Java, no Spring}} --> W[📋 Ranked worklist]
  R --> S[📊 Monthly summary<br/>earned · at risk]
  W --> A[✅ Next action<br/>call · reminder · none]
  W --> M[💬 Privacy-safe text<br/>never names a condition]
```

```mermaid
stateDiagram-v2
  [*] --> SILENT: no reading for 3+ days
  [*] --> AT_RISK: pace below 16 days, still reachable
  [*] --> NEEDS_CARE_TIME: under 20 min or no live call
  [*] --> ON_TRACK
  SILENT --> ON_TRACK: call + reading arrives
  AT_RISK --> ON_TRACK: daily readings resume
  NEEDS_CARE_TIME --> ON_TRACK: check-in call logged
```

**Priority score (0–100):** silence (30) · high-risk program (heart failure 25; COPD and post-surgical 20) ·
age 75+ (10) · reading pace short (20) · care time short (10) · not yet billable (5).

**Revenue at risk:** for each patient, the fee of the best code still reachable this month minus the fee
already earned, for device supply and for management time. It is zero on the last day of the month, because
nothing more can be recovered.

## API
```graphql
query Today {
  engagementSummary { daysLeft patients silent atRisk needsCareTime onTrack revenueEarned revenueAtRisk }
  billingRadar(first: 20) {
    displayName status priority readingDays projectedDays deviceCode managementCode
    revenueAtRisk recommendedAction outreachMessage reasons
  }
}

mutation AfterTheCall {          # CLINICIAN role
  logCareTouch(input: { patientId: "…", minutes: 12, interactive: true, channel: PHONE }) { id minutes }
}
```

## Design decisions
| Decision | Why |
|---|---|
| Engine is plain Java (records, no Spring) | Billing logic decides money. An ArchUnit rule keeps it framework-free, so it is unit-tested in milliseconds and easy to review. |
| `engagement` is a **leaf** context | It reads `patient` and `telemetry`; nothing depends on it (enforced by ArchUnit). It could become its own service later. |
| 4 queries per radar, whatever the patient count | Reading days come from a lightweight `(patientId, time)` projection, grouped in memory; no N+1. |
| `care_touch` stores minutes and channel only | Minimum-necessary PHI: no clinical notes in a billing table. |
| A text message cannot be marked "interactive" | Mirrors the CMS real-time interaction rule; `CareTouch.log` rejects it. |
| Outreach texts never name a condition | Texts can be read by family or on a lock screen. A test checks every status. |
| Python port in the showcase + parity tests | The live demo runs the same rules; `test_engine.py` asserts the same numbers as `BillingReadinessEngineTest`. |

## Sources
- Maryland Health Care Commission, *2026 Medicare Physician Fee Schedule: Summary of Telehealth Changes* (new RPM codes 99445 and 99470 for fewer than 16 days): https://mhcc.maryland.gov/mhcc/pages/hit/hit/documents/hit_2026_medicare_physician_fee_sched_telehealth_upd.pdf
- CMS, *CY 2026 Physician Fee Schedule Final Rule (CMS-1832-F)*: https://www.cms.gov/medicare/payment/fee-schedules/physician/federal-regulation-notices/cms-1832-f
- CMS MLN Matters MM14315, *Medicare Physician Fee Schedule Final Rule Summary: CY 2026*: https://www.cms.gov/files/document/mm14315-medicare-physician-fee-schedule-final-rule-summary-cy-2026.pdf
- Real-time interaction required for 99470, 99457 and 99458: https://www.barchart.com/story/news/36439128/2026-new-remote-patient-monitoring-rpm-cpt-codes

> Rates shown are approximate and for demonstration. This is not billing or legal advice; always confirm codes
> and rates with your MAC and payer contracts.
