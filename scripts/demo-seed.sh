#!/usr/bin/env bash
# Enrols demo patients, registers devices and assigns them — matching the simulator's serials.
set -euo pipefail
API=${API:-http://localhost:8080}
TOKEN=$(curl -sf -X POST "$API/dev/token?user=admin.ali&roles=ADMIN,CLINICIAN" | sed -E 's/.*"access_token":"([^"]+)".*/\1/')
gql() { curl -sf "$API/graphql" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d "$1"; }
id_of() { sed -E 's/.*"id":"([^"]+)".*/\1/'; }

P1=$(gql '{"query":"mutation{registerPatient(input:{mrn:\"HF-1001\",givenName:\"Maria\",familyName:\"Santos\",birthDate:\"1948-03-14\",careProgram:HEART_FAILURE}){id}}"}' | id_of)
P2=$(gql '{"query":"mutation{registerPatient(input:{mrn:\"HTN-2002\",givenName:\"James\",familyName:\"Okafor\",birthDate:\"1961-09-02\",careProgram:HYPERTENSION}){id}}"}' | id_of)
P3=$(gql '{"query":"mutation{registerPatient(input:{mrn:\"COPD-3003\",givenName:\"Lin\",familyName:\"Chen\",birthDate:\"1955-12-20\",careProgram:COPD}){id}}"}' | id_of)

reg() { gql "{\"query\":\"mutation{registerDevice(input:{serialNumber:\\\"$1\\\",type:$2,firmware:\\\"1.4.2\\\"}){id}}\"}" | id_of; }
assign() { gql "{\"query\":\"mutation{assignDevice(deviceId:\\\"$1\\\",patientId:\\\"$2\\\"){id status}}\"}" >/dev/null; }

assign "$(reg OX-0001 PULSE_OXIMETER)" "$P1"
assign "$(reg WS-0001 WEIGHT_SCALE)" "$P1"
assign "$(reg BP-0001 BP_CUFF)" "$P2"
assign "$(reg OX-0002 PULSE_OXIMETER)" "$P3"
echo "Seeded patients: $P1 $P2 $P3"
echo "Now start telemetry:  docker compose -f deploy/docker-compose.yml --profile sim up -d simulator"
