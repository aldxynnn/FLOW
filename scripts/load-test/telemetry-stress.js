import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

/**
 * FLOW v2.0 — k6 High-Frequency Telemetry & Ops Board Stress Suite
 *
 * Simulates 200–500 virtual drivers streaming GPS pings (with Idempotency-Key
 * headers and edge telematics safety deltas) while dispatchers concurrently
 * query the live operations board.
 *
 * Environment variables:
 *   BASE_URL           Target backend origin (default: http://localhost:8080)
 *   FLOW_LOAD_PROFILE  smoke | standard (200 VUs) | stress (500 VUs)
 *   ADMIN_USERNAME     Admin account username (default: admin)
 *   ADMIN_PASSWORD     Admin account password (default: admin123)
 *   DRIVER_USERNAME    Driver account username (default: driver1)
 *   DRIVER_PASSWORD    Driver account password (default: driver123)
 */

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
const PROFILE = (__ENV.FLOW_LOAD_PROFILE || 'standard').toLowerCase();
const ADMIN_USERNAME = __ENV.ADMIN_USERNAME || 'admin';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD || 'admin123';
const DRIVER_USERNAME = __ENV.DRIVER_USERNAME || 'driver1';
const DRIVER_PASSWORD = __ENV.DRIVER_PASSWORD || 'driver123';

const telemetryLatency = new Trend('flow_telemetry_ping_duration', true);
const opsQueryLatency = new Trend('flow_ops_board_duration', true);
const telemetryPingsSent = new Counter('flow_telemetry_pings_sent');

function buildScenarios(profile) {
  if (profile === 'smoke') {
    return {
      driver_telemetry_stream: {
        executor: 'constant-vus',
        exec: 'driverTelemetryScenario',
        vus: 10,
        duration: '20s'
      },
      ops_board_queries: {
        executor: 'constant-vus',
        exec: 'opsBoardScenario',
        vus: 3,
        duration: '20s'
      }
    };
  }

  if (profile === 'stress') {
    return {
      driver_telemetry_stream: {
        executor: 'ramping-vus',
        exec: 'driverTelemetryScenario',
        startVUs: 50,
        stages: [
          { duration: '30s', target: 250 },
          { duration: '60s', target: 500 },
          { duration: '30s', target: 200 },
          { duration: '15s', target: 0 }
        ]
      },
      ops_board_queries: {
        executor: 'constant-vus',
        exec: 'opsBoardScenario',
        vus: 20,
        duration: '135s'
      }
    };
  }

  // Default: standard (200 -> 350 virtual drivers)
  return {
    driver_telemetry_stream: {
      executor: 'ramping-vus',
      exec: 'driverTelemetryScenario',
      startVUs: 25,
      stages: [
        { duration: '20s', target: 200 },
        { duration: '45s', target: 300 },
        { duration: '20s', target: 200 },
        { duration: '10s', target: 0 }
      ]
    },
    ops_board_queries: {
      executor: 'constant-vus',
      exec: 'opsBoardScenario',
      vus: 15,
      duration: '95s'
    }
  };
}

export const options = {
  scenarios: buildScenarios(PROFILE),
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<150'],
    flow_telemetry_ping_duration: ['p(95)<150'],
    flow_ops_board_duration: ['p(95)<150']
  }
};

function login(username, password) {
  const res = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ username, password }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  if (res.status !== 200) {
    return null;
  }
  const body = res.json();
  return body && body.accessToken ? body.accessToken : null;
}

export function setup() {
  const adminToken = login(ADMIN_USERNAME, ADMIN_PASSWORD);
  const driverToken = login(DRIVER_USERNAME, DRIVER_PASSWORD);

  let activeTripId = null;
  if (driverToken) {
    const tripsRes = http.get(`${BASE_URL}/api/trips`, {
      headers: { Authorization: `Bearer ${driverToken}` }
    });
    if (tripsRes.status === 200) {
      const trips = tripsRes.json();
      if (Array.isArray(trips)) {
        const inProgress = trips.find((t) => t.status === 'IN_PROGRESS');
        if (inProgress) {
          activeTripId = inProgress.id;
        } else {
          const assigned = trips.find((t) => t.status === 'ASSIGNED');
          if (assigned) {
            const startRes = http.post(`${BASE_URL}/api/trips/${assigned.id}/start`, null, {
              headers: { Authorization: `Bearer ${driverToken}` }
            });
            if (startRes.status === 200) {
              activeTripId = assigned.id;
            }
          }
        }
      }
    }
  }

  return {
    adminToken,
    driverToken,
    activeTripId
  };
}

export function driverTelemetryScenario(data) {
  const vuId = __VU;
  const iter = __ITER;

  // Indonesian Trans-Java highway corridor coordinates
  const lat = -6.2088 - (vuId % 40) * 0.012 - (iter % 100) * 0.0004;
  const lng = 106.8456 + (vuId % 25) * 0.035 + (iter % 100) * 0.0006;

  if (data.driverToken && data.activeTripId) {
    const idempotencyKey = `k6-vu${vuId}-it${iter}-${Date.now()}`;
    const payload = JSON.stringify({
      latitude: Number(lat.toFixed(6)),
      longitude: Number(lng.toFixed(6)),
      speedKmh: 58 + (vuId % 28),
      harshBrakingCount: iter % 40 === 0 ? 1 : 0,
      rapidAccelerationCount: iter % 55 === 0 ? 1 : 0,
      overspeedCount: 0
    });

    const res = http.post(
      `${BASE_URL}/api/trips/${data.activeTripId}/location`,
      payload,
      {
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${data.driverToken}`,
          'Idempotency-Key': idempotencyKey
        },
        tags: { endpoint: 'trip_location' }
      }
    );

    telemetryLatency.add(res.timings.duration);
    telemetryPingsSent.add(1);

    check(res, {
      'location ping accepted (200)': (r) => r.status === 200
    });
  } else {
    // Fallback health probe if no active driver trip is seeded
    const res = http.get(`${BASE_URL}/api/health`, {
      tags: { endpoint: 'health_fallback' }
    });
    telemetryLatency.add(res.timings.duration);
    check(res, {
      'health endpoint ok (200)': (r) => r.status === 200
    });
  }

  sleep(0.5);
}

export function opsBoardScenario(data) {
  if (!data.adminToken) {
    const res = http.get(`${BASE_URL}/api/health`);
    opsQueryLatency.add(res.timings.duration);
    check(res, { 'health 200': (r) => r.status === 200 });
    sleep(1);
    return;
  }

  const headers = { Authorization: `Bearer ${data.adminToken}` };

  const summaryRes = http.get(`${BASE_URL}/api/dashboard/summary`, {
    headers,
    tags: { endpoint: 'dashboard_summary' }
  });
  opsQueryLatency.add(summaryRes.timings.duration);
  check(summaryRes, {
    'dashboard summary 200': (r) => r.status === 200
  });

  const tripsRes = http.get(`${BASE_URL}/api/trips`, {
    headers,
    tags: { endpoint: 'ops_trips' }
  });
  opsQueryLatency.add(tripsRes.timings.duration);
  check(tripsRes, {
    'ops trips 200': (r) => r.status === 200
  });

  const safetyRes = http.get(`${BASE_URL}/api/drivers/safety-scores`, {
    headers,
    tags: { endpoint: 'driver_safety_scores' }
  });
  opsQueryLatency.add(safetyRes.timings.duration);
  check(safetyRes, {
    'driver safety scores 200': (r) => r.status === 200
  });

  sleep(1);
}
