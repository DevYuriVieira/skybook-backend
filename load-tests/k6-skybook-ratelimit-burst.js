import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080/api/v1';

export const options = {
  vus: 5,
  duration: '15s',
  thresholds: {
    http_req_duration: ['p(95)<150'],
  },
};

export default function () {
  const payload = JSON.stringify({
    email: 'burst-test@skybook.io',
    password: 'WrongPassword123!',
  });

  const res = http.post(`${BASE_URL}/auth/login`, payload, {
    headers: { 'Content-Type': 'application/json' },
  });

  check(res, {
    'enforces auth or triggers 429 rate limit without 5xx': (r) => r.status === 401 || r.status === 429,
    '429 includes Retry-After header': (r) => r.status !== 429 || Boolean(r.headers['Retry-After']),
  });
}
