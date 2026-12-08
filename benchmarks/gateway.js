import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate, Counter } from 'k6/metrics';

const success = new Rate('stream_success');
const fallback = new Counter('fallback_requests');
const rateLimited = new Counter('rate_limited_requests');
const base = __ENV.BASE_URL || 'http://localhost:8080';
const key = __ENV.API_KEY || 'ag-demo-key';

export const options = {
  vus: Number(__ENV.VUS || 5),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    stream_success: ['rate>0.99'],
    http_req_duration: ['p(95)<5000'],
  },
};

export default function () {
  const payload = JSON.stringify({
    model: 'demo-model',
    messages: [{ role: 'user', content: 'Say hello.' }],
    max_tokens: 16,
    stream: true,
    stream_options: { include_usage: true },
  });
  const response = http.post(`${base}/v1/chat/completions`, payload, {
    headers: { Authorization: `Bearer ${key}`, 'Content-Type': 'application/json' },
    timeout: '30s',
  });
  const ok = check(response, {
    'stream completed': (r) => r.status === 200 && r.body.includes('data: [DONE]'),
  });
  success.add(ok);
  rateLimited.add(response.status === 429 ? 1 : 0);
  fallback.add(response.headers['X-Fallback-Triggered'] === 'true' ? 1 : 0);
  sleep(Number(__ENV.PAUSE_SECONDS || 0.2));
}

export function handleSummary(data) {
  return {
    [__ENV.RESULT_FILE || 'benchmarks/results/gateway.json']: JSON.stringify(data, null, 2),
    stdout: `${JSON.stringify(data.metrics, null, 2)}\n`,
  };
}
