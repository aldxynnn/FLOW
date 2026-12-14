import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

/**
 * FLOW v2.2.0 — k6 High-Frequency Telemetry & Ops Board Stress Suite
 *
 * Simulates virtual drivers streaming GPS pings (with Idempotency-Key headers and
 * edge telematics safety deltas) while dispatchers concurrently query the live
 * operations board. Fails fast in setup() if credentials or trips are unavailable
 * instead of silently probing /api/health.
 *
 * Environment variables:
 *   BASE_URL           Target backend origin (default: http://localhost:8080)
 *   FLOW_LOAD_PROFILE  smoke | standard (200 VUs) | stress (500 VUs)
 *   ADMIN_USERNAME     Admin account username (default: demo_admin)
 *   ADMIN_PASSWORD     Admin account password (default: FlowDemo!2026)
 *   DRIVER_USERNAME    Driver account username (default: demo_driver)
 *   DRIVER_PASSWORD    Driver account password (default: FlowDemo!2026)
 */

const BASE_URL = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
const PROFILE = (__ENV.FLOW_LOAD_PROFILE || 'standard').toLowerCase();
const ADMIN_USERNAME = __ENV.ADMIN_USERNAME || 'demo_admin';
const ADMIN_PASSWORD = __ENV.ADMIN_PASSWORD || 'FlowDemo!2026';
const DRIVER_USERNAME = __ENV.DRIVER_USERNAME || 'demo_driver';
const DRIVER_PASSWORD = __ENV.DRIVER_PASSWORD || 'FlowDemo!2026';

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

  // Default: standard (200 -> 300 virtual drivers)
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

function loginOrFail(label, username, password) {
  const res = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ username, password }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  if (res.status !== 200) {
    throw new Error(
      `Load test setup failed: ${label} login (${username}) returned HTTP ${res.status}. ` +
        `Set ADMIN_USERNAME/ADMIN_PASSWORD and DRIVER_USERNAME/DRIVER_PASSWORD or enable FLOW_DEMO_SEED_ENABLED=true.`
    );
  }
  const body = res.json();
  if (!body || !body.accessToken) {
    throw new Error(`Load test setup failed: ${label} login response missing accessToken.`);
  }
  return body.accessToken;
}

export function setup() {
  const adminToken = loginOrFail('admin', ADMIN_USERNAME, ADMIN_PASSWORD);
  const driverToken = loginOrFail('driver', DRIVER_USERNAME, DRIVER_PASSWORD);

  const tripsRes = http.get(`${BASE_URL}/api/trips`, {
    headers: { Authorization: `Bearer ${driverToken}` }
  });
  if (tripsRes.status !== 200) {
    throw new Error(`Load test setup failed: GET /api/trips returned HTTP ${tripsRes.status}.`);
  }

  const trips = tripsRes.json();
  if (!Array.isArray(trips) || trips.length === 0) {
    throw new Error(
      `Load test setup failed: driver ${DRIVER_USERNAME} has no assigned or in-progress trips to benchmark.`
    );
  }

  let activeTripId = null;
  const inProgress = trips.find((t) => t.status === 'IN_PROGRESS');
  if (inProgress) {
    activeTripId = inProgress.id;
  } else {
    const assigned = trips.find((t) => t.status === 'ASSIGNED');
    if (assigned) {
      const startRes = http.post(`${BASE_URL}/api/trips/${assigned.id}/start`, null, {
        headers: { Authorization: `Bearer ${driverToken}` }
      });
      if (startRes.status !== 200) {
        throw new Error(
          `Load test setup failed: POST /api/trips/${assigned.id}/start returned HTTP ${startRes.status}.`
        );
      }
      activeTripId = assigned.id;
    }
  }

  if (!activeTripId) {
    throw new Error(
      `Load test setup failed: no IN_PROGRESS or ASSIGNED trip available for ${DRIVER_USERNAME}.`
    );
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

  sleep(0.5);
}

export function opsBoardScenario(data) {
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
