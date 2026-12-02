import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080/api/v1';
const FLIGHT_ID = __ENV.FLIGHT_ID || '33333333-3333-3333-3333-333333333301';

export const options = {
  vus: 20,
  iterations: 20,
  thresholds: {
    checks: ['rate>0.99'],
  },
};

export function setup() {
  const tokens = [];
  for (let i = 0; i < 20; i += 1) {
    const email = `k6-contender-${Date.now()}-${i}@skybook.io`;
    const reg = http.post(
      `${BASE_URL}/auth/register`,
      JSON.stringify({
        email,
        password: 'StrongPassword123!',
        fullName: `Contender ${i}`,
        phone: '+5511999999999',
      }),
      { headers: { 'Content-Type': 'application/json' } }
    );
    if (reg.status === 201) {
      tokens.push(reg.json('accessToken'));
    }
  }
  return { tokens };
}

export default function (data) {
  const token = data.tokens[__VU - 1];
  if (!token) {
    return;
  }
  const res = http.post(
    `${BASE_URL}/flights/${FLIGHT_ID}/seats/hold`,
    JSON.stringify({ seatNumbers: ['12A'] }),
    {
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
    }
  );

  check(res, {
    'seat contention yields deterministic 200 winner or 409/429 zero 5xx': (r) =>
      r.status === 200 || r.status === 409 || r.status === 429,
  });
}
