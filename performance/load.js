import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';

const token = __ENV.LOAD_TOKEN;
const base = __ENV.BASE_URL || 'http://127.0.0.1:8088';
const runId = __ENV.RUN_ID;
if (!token || !/^[A-Z0-9]{6,8}$/.test(runId || '')) {
  throw new Error('Set LOAD_TOKEN and a unique 6-8 character uppercase alphanumeric RUN_ID');
}
// Only run against a disposable local or Compose environment.
if (!['http://127.0.0.1:8088', 'http://web'].includes(base)) {
  throw new Error('This lab script is restricted to the local verification stack');
}

export const options = {
  stages: [
    { duration: '10s', target: 5 },
    { duration: '20s', target: 10 },
    { duration: '10s', target: 0 }
  ],
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
    checks: ['rate>0.99']
  }
};
const params = {
  headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' },
  tags: { name: 'verification' }
};

export default function () {
  const reference = 'DEMO-' + runId + exec.vu.idInTest.toString(36).toUpperCase().padStart(3,'0') +
    exec.scenario.iterationInTest.toString(36).toUpperCase().padStart(6,'0');
  const body = JSON.stringify({ reference, documentPresent: true });
  const created = http.post(base + '/api/verifications', body, params);
  check(created, {
    'create returns 200': r => r.status === 200,
    'create returns expected status': r => r.status === 200 && r.json('status') === 'DOCUMENT_PRESENT'
  });
  const fetched = http.get(base + '/api/verifications/' + reference, params);
  check(fetched, {
    'lookup returns 200': r => r.status === 200,
    'lookup returns same reference': r => r.status === 200 && r.json('reference') === reference
  });
  sleep(0.25);
}
