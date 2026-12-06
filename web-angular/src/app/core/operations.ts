import { gql } from 'apollo-angular';

export interface Observation { id: string; vitalSign: string; value: number; unit: string; effectiveAt: string; }
export interface Alert { id: string; patientId: string; ruleCode: string; severity: 'INFO' | 'WARNING' | 'CRITICAL'; status: string; message: string; raisedAt: string; acknowledgedBy?: string; }
export interface PatientRow { id: string; mrn: string; displayName: string; careProgram: string; riskScore: number; latestVitals: Observation[]; openAlerts: Alert[]; devices: { id: string; type: string; status: string; lastSeenAt?: string }[]; }
export interface Citation { source: string; section?: string; score: number; snippet: string; }
export interface CopilotAnswer { answer: string; engine: string; latencyMs: number; redactionsApplied: number; citations: Citation[]; }

const ALERT_FIELDS = `id patientId ruleCode severity status message raisedAt acknowledgedBy`;

export const WORKLIST = gql`
  query Worklist($program: CareProgram) {
    patients(page: 0, size: 50, careProgram: $program) {
      totalCount
      items {
        id mrn displayName careProgram riskScore
        latestVitals { id vitalSign value unit effectiveAt }
        openAlerts { ${ALERT_FIELDS} }
        devices { id type status lastSeenAt }
      }
    }
  }`;

export const PATIENT_DETAIL = gql`
  query PatientDetail($id: ID!, $since: DateTime) {
    patient(id: $id) {
      id mrn displayName careProgram birthDate riskScore
      devices { id serialNumber type status firmware lastSeenAt }
      openAlerts { ${ALERT_FIELDS} }
      observations(since: $since, first: 500) { id vitalSign value unit effectiveAt }
    }
  }`;

export const ACK_ALERT = gql`mutation Ack($id: ID!) { acknowledgeAlert(alertId: $id) { ${ALERT_FIELDS} } }`;

export const ALERT_RAISED = gql`subscription Live { alertRaised(minSeverity: WARNING) { ${ALERT_FIELDS} } }`;

export const ASK_COPILOT = gql`
  query Ask($q: String!, $patientId: ID, $engine: CopilotEngine) {
    askCopilot(question: $q, patientId: $patientId, engine: $engine) {
      answer engine latencyMs redactionsApplied
      citations { source section score snippet }
    }
  }`;
