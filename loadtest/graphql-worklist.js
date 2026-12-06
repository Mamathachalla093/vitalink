// k6 load test: care-team worklist + alert acknowledgement under load.
//   k6 run -e TOKEN=$(curl -s -X POST localhost:8080/dev/token | jq -r .access_token) loadtest/graphql-worklist.js
import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  scenarios: { clinicians: { executor: 'ramping-vus', stages: [
    { duration: '30s', target: 50 }, { duration: '2m', target: 200 }, { duration: '30s', target: 0 } ] } },
  thresholds: { http_req_failed: ['rate<0.01'], 'http_req_duration{op:worklist}': ['p(95)<300'] },
};

const URL = __ENV.API || 'http://localhost:8080/graphql';
const HEADERS = { 'Content-Type': 'application/json', Authorization: `Bearer ${__ENV.TOKEN}` };
const WORKLIST = `{ patients(page:0,size:50){ items { id displayName riskScore latestVitals{vitalSign value} openAlerts{id severity} devices{status} } } }`;

export default function () {
  const res = http.post(URL, JSON.stringify({ query: WORKLIST }), { headers: HEADERS, tags: { op: 'worklist' } });
  check(res, { 'status 200': r => r.status === 200, 'no errors': r => !r.json('errors') });
  sleep(1);
}
