import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080/api/v1';

export const options = {
  stages: [
    { duration: '15s', target: 10 },
    { duration: '30s', target: 25 },
    { duration: '15s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<200'],
    http_req_failed: ['rate<0.01'],
  },
};

export default function () {
  const healthRes = http.get(`${BASE_URL}/health/live`);
  check(healthRes, {
    'health live is 200': (r) => r.status === 200,
  });

  const fxRes = http.get(`${BASE_URL}/currencies/rates`);
  check(fxRes, {
    'fx rates is 200': (r) => r.status === 200,
    'fx rates has BRL': (r) => r.json('rates.BRL') !== undefined,
  });

  const flightsRes = http.get(`${BASE_URL}/flights?cabinClass=BUSINESS&passengers=1&size=10`);
  check(flightsRes, {
    'flights search is 200': (r) => r.status === 200,
  });

  sleep(0.2);
}
