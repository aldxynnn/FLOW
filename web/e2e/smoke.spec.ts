import { expect, test, type Page, type WebSocketRoute } from '@playwright/test';

const MOCK_NOW = new Date().toISOString();
const MOCK_EARLIER = new Date(Date.now() - 5 * 60_000).toISOString();
const MOCK_EXPIRES = new Date(Date.now() + 7 * 86_400_000).toISOString();
const MOCK_HASH_1 = '8f4e2a19c7b603d41e9a5c8f2b1d7e304a6c9f0123456789abcdef0123456789';
const MOCK_HASH_2 = '3c7b91e04d5a82f619c3e7b4a0d8f1256e9a3c47890123456789abcdef987654';

const MOCK_TRIPS = [
  {
    id: 1,
    code: 'TRP-DEMO-001',
    origin: 'Tanjung Priok Logistics Hub, Jakarta Utara',
    destination: 'Kawasan Industri Cikarang, Bekasi',
    vehiclePlate: 'B 9101 FLW',
    driverUsername: 'demo_driver',
    status: 'IN_PROGRESS',
    etaMinutes: 42,
    startedAt: MOCK_EARLIER,
    completedAt: null,
    latitude: -6.2475,
    longitude: 106.8768,
    lastLocationAt: MOCK_NOW,
    trackingToken: 'demo-track-token-001',
    trackingTokenExpiresAt: MOCK_EXPIRES
  }
];

const MOCK_VEHICLES = [
  {
    id: 1,
    plateNumber: 'B 9101 FLW',
    model: 'Isuzu Elf NMR 71',
    type: 'TRUCK',
    status: 'ON_TRIP',
    lastMaintenanceAt: MOCK_EARLIER,
    nextMaintenanceAt: MOCK_EXPIRES,
    maintenanceNotes: null
  },
  {
    id: 2,
    plateNumber: 'B 9102 FLW',
    model: 'Mitsubishi Colt Diesel FE 74',
    type: 'VAN',
    status: 'AVAILABLE',
    lastMaintenanceAt: MOCK_EARLIER,
    nextMaintenanceAt: MOCK_EXPIRES,
    maintenanceNotes: 'Scheduled brake inspection'
  }
];

const MOCK_USERS = [
  { id: 1, username: 'demo_admin', role: 'ADMIN', enabled: true },
  { id: 2, username: 'demo_driver', role: 'DRIVER', enabled: true }
];

const MOCK_GEOFENCES = [
  {
    id: 1,
    name: 'Jakarta Logistics Hub',
    zoneType: 'HUB',
    active: true,
    polygon: [
      [106.855, -6.1],
      [106.95, -6.1],
      [106.95, -6.205],
      [106.855, -6.205],
      [106.855, -6.1]
    ],
    centerLat: -6.1525,
    centerLng: 106.9025,
    createdBy: 'system',
    createdAt: MOCK_EARLIER,
    updatedAt: MOCK_NOW
  },
  {
    id: 2,
    name: 'Cikarang Cold Storage',
    zoneType: 'COLD_STORAGE',
    active: true,
    polygon: [
      [107.115, -6.275],
      [107.205, -6.275],
      [107.205, -6.355],
      [107.115, -6.355],
      [107.115, -6.275]
    ],
    centerLat: -6.315,
    centerLng: 107.16,
    createdBy: 'system',
    createdAt: MOCK_EARLIER,
    updatedAt: MOCK_NOW
  }
];

const MOCK_SIM_VEHICLES = [
  {
    id: 'SIM-01',
    tripCode: 'TWIN-001',
    vehiclePlate: 'B 9201 FLW',
    corridor: 'Jakarta → Bandung (Trans-Java)',
    origin: 'Jakarta Logistics Hub',
    destination: 'Bandung Distribution Center',
    cargoType: 'COLD_CHAIN',
    capacityKg: 10_000,
    cargoWeightKg: 6_400,
    status: 'ACTIVE',
    latitude: -6.32,
    longitude: 107.16,
    bearing: 112,
    speedKmh: 68,
    etaMinutes: 84,
    progressPercent: 44,
    routeCoordinates: [
      [106.88, -6.12],
      [107.16, -6.32],
      [107.62, -6.92]
    ],
    cargoTempCelsius: 4.2,
    doorOpen: false,
    fuelPercent: 78,
    lastUpdatedAt: MOCK_NOW
  },
  {
    id: 'SIM-02',
    tripCode: 'TWIN-002',
    vehiclePlate: 'B 9202 FLW',
    corridor: 'Jakarta → Semarang',
    origin: 'Tanjung Priok',
    destination: 'Semarang Hub',
    cargoType: 'STANDARD',
    capacityKg: 12_000,
    cargoWeightKg: 7_200,
    status: 'ACTIVE',
    latitude: -6.35,
    longitude: 107.31,
    bearing: 95,
    speedKmh: 72,
    etaMinutes: 210,
    progressPercent: 31,
    routeCoordinates: [
      [106.88, -6.12],
      [107.31, -6.35],
      [110.42, -6.97]
    ],
    cargoTempCelsius: null,
    doorOpen: false,
    fuelPercent: 85,
    lastUpdatedAt: MOCK_NOW
  }
];

const MOCK_HAZARD = {
  id: 'HZ-CIKAMPEK-1',
  label: 'Tol Jakarta–Cikampek KM 47 Flood',
  type: 'FLOOD',
  centerLat: -6.355,
  centerLng: 107.305,
  radiusMeters: 9_000,
  polygon: [
    [107.25, -6.3],
    [107.36, -6.3],
    [107.36, -6.41],
    [107.25, -6.41],
    [107.25, -6.3]
  ],
  createdAt: MOCK_NOW,
  affectedVehicleIds: ['SIM-01', 'SIM-02']
};

function buildXraySnapshot(pingsTotal: number, batchesTotal: number) {
  const ratio = batchesTotal > 0 ? Number((pingsTotal / batchesTotal).toFixed(1)) : 1.0;
  return {
    timestamp: new Date().toISOString(),
    pingsReceivedTotal: pingsTotal,
    pingsPerSecond: 42.5,
    dbBatchesWrittenTotal: batchesTotal,
    dbCompressionRatio: ratio,
    bufferDepth: 128,
    bufferCapacity: 10_000,
    flushIntervalSeconds: 3,
    lastFlushBatchSize: 120,
    lastFlushAt: MOCK_NOW,
    droppedPingsTotal: 0,
    activeWsSessions: 3,
    apiLatencyP95Ms: 28.4,
    apiLatencyP50Ms: 9.2,
    jvmHeapUsedMb: 184,
    jvmHeapMaxMb: 512,
    jvmHeapUsagePercent: 36,
    simulatorRunning: true,
    activeSimVehicles: 30,
    pipelineStages: [
      { id: 'drivers', label: 'Drivers', status: 'ACTIVE', metric: '42.5 pings/s', detail: 'GPS ingestion' },
      { id: 'ws-broker', label: 'WS Broker', status: 'ACTIVE', metric: '3 clients', detail: '/ws/ops' },
      { id: 'batch-buffer', label: 'Batch Buffer', status: 'ACTIVE', metric: '128 / 10000', detail: 'Flush every 3s' },
      { id: 'postgis', label: 'PostGIS', status: 'ACTIVE', metric: `${ratio}x ratio`, detail: `${batchesTotal} batches` },
      { id: 'canvas-3d', label: '3D Canvas', status: 'ACTIVE', metric: 'p95 28.4ms', detail: 'deck.gl' }
    ]
  };
}

async function installMockBackend(page: Page) {
  let activeOpsWs: WebSocketRoute | null = null;
  let simRunning = false;
  let xrayPings = 1200;
  let xrayBatches = 10;

  await page.routeWebSocket('**/ws/ops**', (ws) => {
    activeOpsWs = ws;
    ws.onMessage(() => {});
  });

  await page.routeWebSocket('**/ws/driver-bridge**', (ws) => {
    ws.onMessage(() => {});
  });

  // Prevent external map style/tile fetches from slowing down or logging network errors in offline CI.
  await page.route('https://tiles.openfreemap.org/**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ version: 8, sources: {}, layers: [] })
    })
  );
  await page.route('https://tile.openstreetmap.org/**', (route) =>
    route.fulfill({ status: 204, body: '' })
  );

  await page.route('**/api/**', async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();

    const json = (body: unknown, status = 200) =>
      route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify(body)
      });

    if (method === 'POST' && path.endsWith('/api/auth/login')) {
      return json({
        accessToken: 'e2e-mock-access-token',
        refreshToken: 'e2e-mock-refresh-token',
        tokenType: 'Bearer',
        expiresIn: 900,
        username: 'demo_admin',
        role: 'ADMIN'
      });
    }
    if (method === 'GET' && path.endsWith('/api/auth/me')) {
      return json({ username: 'demo_admin', role: 'ADMIN' });
    }
    if (method === 'POST' && path.endsWith('/api/auth/ws-ticket')) {
      return json({ ticket: 'e2e-mock-ws-ticket', expiresIn: 30 });
    }
    if (method === 'GET' && path.endsWith('/api/dashboard/summary')) {
      return json({
        activeTrips: 1,
        assignedTrips: 0,
        completedTrips: 1,
        totalTrips: 2,
        availableVehicles: 2,
        activeVehicles: 1,
        activeDrivers: 1
      });
    }
    if (method === 'GET' && path.endsWith('/api/trips')) {
      return json(MOCK_TRIPS);
    }
    if (method === 'GET' && path.endsWith('/api/vehicles')) {
      return json(MOCK_VEHICLES);
    }
    if (method === 'GET' && path.endsWith('/api/drivers')) {
      return json([{ username: 'demo_driver', role: 'DRIVER', enabled: true }]);
    }
    if (method === 'GET' && path.endsWith('/api/drivers/safety-scores')) {
      return json([
        {
          driverUsername: 'demo_driver',
          safetyScore: 94,
          rating: 'EXCELLENT',
          harshBrakingCount: 1,
          rapidAccelerationCount: 0,
          overspeedCount: 0,
          totalTelemetryPings: 320,
          lastEventAt: MOCK_NOW,
          updatedAt: MOCK_NOW
        }
      ]);
    }
    if (method === 'GET' && path.endsWith('/api/users')) {
      return json(MOCK_USERS);
    }
    if (method === 'GET' && path.endsWith('/api/geofences')) {
      return json(MOCK_GEOFENCES);
    }
    if (method === 'GET' && path.endsWith('/api/geofences/events')) {
      return json([]);
    }
    if (method === 'GET' && path.endsWith('/api/driver-bridge/sessions')) {
      return json([]);
    }
    if (method === 'GET' && path.endsWith('/api/driver-bridge/pod-verifications')) {
      return json([]);
    }
    if (method === 'POST' && path.endsWith('/api/driver-bridge/pair')) {
      return json({
        sessionId: 'BRG-E2E-01',
        token: 'signed-e2e-bridge-token',
        pairingPath: '/driver-live/signed-e2e-bridge-token',
        driverLabel: 'Phone Bridge Driver',
        vehiclePlate: 'B 9901 PWA',
        tripId: 1,
        tripCode: 'TRP-DEMO-001',
        destinationName: 'Kawasan Industri Cikarang, Bekasi',
        destinationLat: -6.315,
        destinationLng: 107.16,
        status: 'WAITING',
        createdAt: MOCK_NOW,
        expiresAt: MOCK_EXPIRES
      });
    }
    if (method === 'GET' && path.includes('/api/driver-bridge/live/')) {
      return json({
        sessionId: 'BRG-E2E-01',
        driverLabel: 'Phone Bridge Driver',
        vehiclePlate: 'B 9901 PWA',
        tripId: 1,
        tripCode: 'TRP-DEMO-001',
        destinationName: 'Kawasan Industri Cikarang, Bekasi',
        destinationLat: -6.315,
        destinationLng: 107.16,
        status: 'CONNECTED',
        connectedAt: MOCK_NOW,
        lastPingAt: null,
        latitude: null,
        longitude: null,
        heading: null,
        speedKmh: null,
        accuracyMeters: null,
        pingCount: 0,
        expiresAt: MOCK_EXPIRES,
        latestPodVerification: null
      });
    }
    if (method === 'POST' && path.includes('/api/driver-bridge/live/') && path.endsWith('/telemetry')) {
      return json({
        sessionId: 'BRG-E2E-01',
        acceptedCount: 1,
        duplicatesIgnored: 0,
        status: 'STREAMING',
        serverTimestamp: MOCK_NOW
      });
    }
    if (method === 'GET' && path.endsWith('/api/ops/cold-chain/alerts')) {
      return json([]);
    }
    if (method === 'GET' && path.endsWith('/api/ops/simulator/state')) {
      return json({
        running: simRunning,
        tickNumber: simRunning ? 12 : 0,
        vehicleCount: simRunning ? 30 : 0,
        vehicles: simRunning ? MOCK_SIM_VEHICLES : [],
        hazards: [],
        stats: {
          totalVehicles: simRunning ? 30 : 0,
          activeVehicles: simRunning ? 28 : 0,
          coldChainVehicles: simRunning ? 10 : 0,
          reroutedVehicles: 0,
          brokenDownVehicles: 0,
          rescueVehicles: 0,
          staleVehicles: 0,
          idleVehicles: simRunning ? 2 : 0,
          bufferedPingsPending: 0,
          batchesFlushed: simRunning ? 4 : 0
        }
      });
    }
    if (method === 'POST' && path.endsWith('/api/ops/simulator/start')) {
      simRunning = true;
      return json({
        running: true,
        tickNumber: 1,
        vehicleCount: 30,
        vehicles: MOCK_SIM_VEHICLES,
        hazards: [],
        stats: {
          totalVehicles: 30,
          activeVehicles: 28,
          coldChainVehicles: 10,
          reroutedVehicles: 0,
          brokenDownVehicles: 0,
          rescueVehicles: 0,
          staleVehicles: 0,
          idleVehicles: 2,
          bufferedPingsPending: 30,
          batchesFlushed: 1
        }
      });
    }
    if (method === 'POST' && path.endsWith('/api/ops/chaos/hazard')) {
      const eventPayload = {
        hazard: MOCK_HAZARD,
        affectedCount: 2,
        reroutedTrips: [
          {
            vehicleId: 'SIM-01',
            tripCode: 'TWIN-001',
            previousEtaMinutes: 84,
            newEtaMinutes: 102,
            detourDistanceKm: 18.4,
            routingSource: 'OSRM'
          }
        ],
        timestamp: MOCK_NOW
      };
      activeOpsWs?.send(JSON.stringify({ type: 'HAZARD_REROUTE', data: eventPayload }));
      return json(eventPayload);
    }
    if (method === 'POST' && path.endsWith('/api/ops/chaos/thermal-spike')) {
      return json({
        id: 'ALT-THERM-1',
        type: 'THERMAL_EXCURSION',
        severity: 'CRITICAL',
        subjectId: 'SIM-01',
        vehiclePlate: 'B 9201 FLW',
        tripCode: 'TWIN-001',
        latitude: -6.32,
        longitude: 107.16,
        cargoTempCelsius: 11.4,
        doorOpen: false,
        fuelPercent: 78,
        timeToSpoilageMinutes: 38,
        recommendedColdStorage: {
          geofenceId: 2,
          name: 'Cikarang Cold Storage',
          zoneType: 'COLD_STORAGE',
          distanceKm: 2.1,
          centerLat: -6.315,
          centerLng: 107.16
        },
        message: 'Cargo temp 11.4°C exceeds 8.0°C pharma threshold.',
        acknowledged: false,
        occurredAt: MOCK_NOW
      });
    }
    if (method === 'POST' && path.endsWith('/api/ops/ai-dispatch/command')) {
      return json({
        commandId: 'CMD-E2E-1',
        command: 'Banjir Cikampek, alihkan truk & draft notifikasi keterlambatan 15 menit',
        locale: 'id-ID',
        provider: 'LOCAL_FALLBACK',
        fallbackReason: 'Deterministic local parser active (no GEMINI_API_KEY configured).',
        summary: 'Created Cikampek flood hazard, rerouted 2 active vehicles, and drafted 1 SLA delay alert.',
        totalDurationMs: 44,
        executionTrace: [
          {
            stepIndex: 1,
            toolName: 'create_hazard_zone',
            category: 'HAZARD / SPATIAL',
            arguments: { lat: -6.355, lng: 107.305, radiusMeters: 9000, label: 'Banjir Cikampek' },
            durationMs: 12,
            status: 'SUCCESS',
            outcomeSummary: 'Registered circular hazard HZ-CIKAMPEK-1 (radius 9.0 km).'
          },
          {
            stepIndex: 2,
            toolName: 'reroute_affected_trips',
            category: 'ROUTING / OSRM',
            arguments: { hazardId: 'HZ-CIKAMPEK-1' },
            durationMs: 21,
            status: 'SUCCESS',
            outcomeSummary: 'Rerouted 2 active vehicles around flooded segment.'
          },
          {
            stepIndex: 3,
            toolName: 'draft_delay_notifications',
            category: 'COMMS / SLA',
            arguments: { minDelayMinutes: 15 },
            durationMs: 11,
            status: 'SUCCESS',
            outcomeSummary: 'Drafted 1 PII-redacted customer SLA update.'
          }
        ],
        mapMutation: {
          focusLatitude: -6.355,
          focusLongitude: 107.305,
          focusZoom: 10.5,
          focusLabel: 'Banjir Cikampek',
          highlightedVehicleIds: ['SIM-01', 'SIM-02'],
          highlightedHazardId: 'HZ-CIKAMPEK-1'
        },
        delayNotificationDrafts: [
          {
            tripCode: 'TWIN-001',
            vehicleId: 'SIM-01',
            vehiclePlate: 'B 9201 FLW',
            destination: 'Bandung Distribution Center',
            status: 'REROUTED',
            estimatedDelayMinutes: 18,
            channel: 'WHATSAPP_SLA',
            message: 'Shipment TWIN-001 is taking a precautionary flood detour (+18m ETA).'
          }
        ],
        simulatorState: null,
        executedAt: MOCK_NOW
      });
    }
    if (method === 'GET' && path.endsWith('/api/ops/replay')) {
      const anomaly = {
        id: 'ANOM-1',
        bucketIndex: 1,
        timestamp: MOCK_NOW,
        type: 'THERMAL_EXCURSION',
        severity: 'CRITICAL',
        label: 'SIM-01 cargo 11.4°C',
        vehicleId: 'SIM-01',
        latitude: -6.32,
        longitude: 107.16
      };
      return json({
        from: MOCK_EARLIER,
        to: MOCK_NOW,
        bucketIntervalSeconds: 10,
        totalBuckets: 2,
        totalVehiclesTracked: 2,
        totalAnomalies: 1,
        anomalies: [anomaly],
        buckets: [
          {
            bucketIndex: 0,
            timestamp: MOCK_EARLIER,
            vehicles: MOCK_SIM_VEHICLES.map((v) => ({ ...v, source: 'SIMULATOR' })),
            hazards: [],
            anomalies: [],
            metrics: {
              activeVehicles: 2,
              averageSpeedKmh: 70.0,
              coldChainCount: 1,
              averageCargoTempCelsius: 4.2,
              anomalyCount: 0
            }
          },
          {
            bucketIndex: 1,
            timestamp: MOCK_NOW,
            vehicles: MOCK_SIM_VEHICLES.map((v) => ({
              ...v,
              latitude: v.latitude - 0.02,
              longitude: v.longitude + 0.03,
              source: 'SIMULATOR'
            })),
            hazards: [MOCK_HAZARD],
            anomalies: [anomaly],
            metrics: {
              activeVehicles: 2,
              averageSpeedKmh: 64.5,
              coldChainCount: 1,
              averageCargoTempCelsius: 11.4,
              anomalyCount: 1
            }
          }
        ]
      });
    }
    if (method === 'GET' && path.endsWith('/api/audit-logs')) {
      return json({
        items: [
          {
            id: 2,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'HAZARD_REROUTE',
            entityType: 'SIMULATOR',
            entityId: 'HZ-CIKAMPEK-1',
            details: 'Rerouted 2 vehicles around Cikampek flood zone',
            ipAddress: '127.0.0.1',
            createdAt: MOCK_NOW,
            prevHash: MOCK_HASH_1,
            entryHash: MOCK_HASH_2,
            criticalEvent: true
          },
          {
            id: 1,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'AUTH_LOGIN',
            entityType: 'USER',
            entityId: '1',
            details: 'User logged in',
            ipAddress: '127.0.0.1',
            createdAt: MOCK_EARLIER,
            prevHash: 'GENESIS',
            entryHash: MOCK_HASH_1,
            criticalEvent: false
          }
        ],
        page: 0,
        size: 25,
        totalElements: 2,
        totalPages: 1
      });
    }
    if (method === 'GET' && path.endsWith('/api/audit/verify-chain')) {
      return json({
        valid: true,
        totalRecordsChecked: 2,
        verifiedAt: MOCK_NOW,
        firstBrokenRecordId: null,
        latestEntryHash: MOCK_HASH_2,
        failureReason: null
      });
    }
    if (method === 'GET' && path.endsWith('/api/ops/xray/snapshot')) {
      return json(buildXraySnapshot(xrayPings, xrayBatches));
    }
    if (method === 'GET' && path.endsWith('/api/ops/xray/metrics')) {
      const snap = buildXraySnapshot(xrayPings, xrayBatches);
      return route.fulfill({
        status: 200,
        headers: {
          'Content-Type': 'text/event-stream',
          'Cache-Control': 'no-cache'
        },
        body: `event: xray-metrics\ndata: ${JSON.stringify(snap)}\n\n`
      });
    }
    if (method === 'POST' && path.endsWith('/api/ops/xray/burst-test')) {
      xrayPings += 600;
      xrayBatches += 1;
      return json({
        vehicleCount: 200,
        pingsEnqueued: 600,
        batchesFlushed: 1,
        bufferDepthAfter: 0,
        dbCompressionRatio: 600.0,
        elapsedMs: 14,
        triggeredAt: MOCK_NOW,
        summary: 'Flushed 600 synthetic GPS pings from 200 vehicles in 1 compressed DB batch (600.0x).'
      });
    }
    if (method === 'GET' && path.includes('/api/public/track/')) {
      return json({
        tripCode: 'TRP-DEMO-001',
        origin: 'Tanjung Priok Logistics Hub, Jakarta Utara',
        destination: 'Kawasan Industri Cikarang, Bekasi',
        status: 'IN_PROGRESS',
        etaMinutes: 42,
        progressPercent: 65,
        startedAt: MOCK_EARLIER,
        completedAt: null,
        latitude: -6.2475,
        longitude: 106.8768,
        lastLocationAt: MOCK_NOW,
        routeCoordinates: [
          [106.8805, -6.1045],
          [106.8768, -6.2475]
        ],
        timeline: [
          { step: 'DISPATCHED', label: 'Order Dispatched', status: 'COMPLETED', timestamp: MOCK_EARLIER },
          { step: 'IN_TRANSIT', label: 'In Transit to Destination', status: 'CURRENT', timestamp: MOCK_NOW },
          { step: 'DELIVERED', label: 'Delivered & POD Verified', status: 'UPCOMING', timestamp: null }
        ],
        pod: {
          recipientName: 'Hendra Wijaya (Warehouse Supervisor)',
          submittedAt: MOCK_NOW,
          hasPhoto: false,
          photoUrl: null
        },
        expiresAt: MOCK_EXPIRES
      });
    }

    return json({});
  });
}

async function expectNoHorizontalOverflow(page: Page, contextLabel: string) {
  const overflow = await page.evaluate(() => {
    return document.documentElement.scrollWidth - document.documentElement.clientWidth;
  });
  expect(overflow, `Horizontal overflow (${overflow}px) detected in ${contextLabel}`).toBeLessThanOrEqual(1);
}

test('full v2.0 ops journey: Login -> 3D Map -> Simulator -> Chaos -> Voice AI -> Time Machine -> Audit Chain -> X-Ray', async ({
  page
}) => {
  const consoleErrors: string[] = [];
  const pageErrors: string[] = [];

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      consoleErrors.push(msg.text());
    }
  });
  page.on('pageerror', (err) => {
    pageErrors.push(err.message);
  });

  await page.setViewportSize({ width: 1280, height: 800 });

  if (!process.env.E2E_USE_LIVE_API) {
    await installMockBackend(page);
  }

  await page.goto('/');

  // 1. Login page -> 1-click Demo Admin sign-in
  await expect(page.getByRole('heading', { name: /Sign in/i })).toBeVisible();
  await page.getByRole('button', { name: /Admin/i }).click();
  await expect(page.getByLabel('Username')).toHaveValue('demo_admin');
  await page.getByRole('button', { name: /^Sign in$/i }).click();

  // 2. 3D Tactical Fleet Map (or graceful 2D fallback) & zero horizontal overflow at 1280px
  await expect(page.getByRole('heading', { name: '3D Tactical Fleet Map' })).toBeVisible();
  await expect(page.getByText('Active Execution')).toBeVisible();
  await expect(page.getByText('TRP-DEMO-001').first()).toBeVisible();
  await expect(page.getByText('Driver Safety Score (Edge Telematics)')).toBeVisible();
  await expectNoHorizontalOverflow(page, 'Overview @ 1280x800');

  // Also assert top-left map legend does not overlap MapLibre top-right controls when WebGL canvas renders
  const legendOverlap = await page.evaluate(() => {
    const navCtrl = document.querySelector('.maplibregl-ctrl-top-right');
    const legendBtn = Array.from(document.querySelectorAll('button')).find((b) =>
      /3D Tilt|2D Flat/.test(b.textContent ?? '')
    );
    const legendBox = legendBtn?.closest('div');
    if (!navCtrl || !legendBox) return false;
    const a = navCtrl.getBoundingClientRect();
    const b = legendBox.getBoundingClientRect();
    if (a.width === 0 || b.width === 0) return false;
    return !(b.right <= a.left || b.left >= a.right || b.bottom <= a.top || b.top >= a.bottom);
  });
  expect(legendOverlap, 'Map top-left legend bar overlapped MapLibre top-right controls').toBe(false);

  // Check 1920x1080 wide desktop viewport
  await page.setViewportSize({ width: 1920, height: 1080 });
  await expectNoHorizontalOverflow(page, 'Overview @ 1920x1080');
  await page.setViewportSize({ width: 1280, height: 800 });

  // 3. Digital Twin Simulator -> Start
  await page.getByRole('button', { name: /Simulation & Chaos/i }).click();
  const chaosDialog = page.getByRole('dialog', { name: 'Simulation and Chaos Controls' });
  await expect(chaosDialog).toBeVisible();
  await chaosDialog.getByRole('button', { name: /Start Digital Twin/i }).click();
  await expect(chaosDialog.getByText('Live Twin')).toBeVisible();

  // 4. Chaos Injector -> Hazard Reroute & Thermal Spike
  await chaosDialog.getByRole('button', { name: /Inject Hazard & Reroute Affected Trips/i }).click();
  await expect(chaosDialog.getByText(/Rerouted 2 active trips via detour solver/i)).toBeVisible();
  await chaosDialog.getByRole('button', { name: /Thermal Spike/i }).click();
  await page.keyboard.press('Escape');
  await expect(chaosDialog).toBeHidden();
  await expect(page.getByText('THERMAL EXCURSION').first()).toBeVisible();

  // 5. Voice / AI Dispatcher Command Palette -> Live Agent Execution Trace
  await page.getByRole('button', { name: /Voice AI/i }).click();
  const aiDialog = page.getByRole('dialog', { name: 'AI Voice Dispatcher Command Palette' });
  await expect(aiDialog).toBeVisible();
  await aiDialog.getByRole('button', { name: /Banjir Cikampek/i }).click();
  await expect(aiDialog.getByText('Live Agent Execution Trace')).toBeVisible();
  await expect(aiDialog.getByText('create_hazard_zone')).toBeVisible();
  await expect(aiDialog.getByText('reroute_affected_trips')).toBeVisible();
  await expect(aiDialog.getByText(/Drafted Customer SLA Notifications/i)).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(aiDialog).toBeHidden();

  // 6. Global Fleet Time Machine -> REPLAY mode, scrub frame & return to LIVE
  const scrubber = page.getByTestId('time-machine-scrubber');
  await scrubber.getByRole('button', { name: 'REPLAY' }).click();
  await expect(scrubber.getByText(/Frame 2\/2/)).toBeVisible();
  await scrubber.getByRole('button', { name: '16x' }).click();
  await scrubber.getByRole('button', { name: 'Previous snapshot' }).click();
  await expect(scrubber.getByText(/Frame 1\/2/)).toBeVisible();
  await scrubber.getByRole('button', { name: 'LIVE' }).click();

  // 7. Phone-as-a-Truck QR Bridge modal opens & renders pairing URL
  await page.getByRole('button', { name: /Pair Your Phone Live/i }).click();
  const pairDialog = page.getByRole('dialog', { name: 'Pair Your Phone Live' });
  await expect(pairDialog).toBeVisible();
  await expect(pairDialog.getByLabel('Shareable driver bridge URL')).toHaveValue(/\/driver-live\//);
  await page.keyboard.press('Escape');
  await expect(pairDialog).toBeHidden();

  // 8. Engineering X-Ray Drawer -> SSE/Snapshot metrics + 200-Vehicle Burst Test
  await page.getByRole('button', { name: /X-Ray/i }).click();
  const xrayDialog = page.getByRole('dialog', { name: 'Engineering X-Ray Telemetry Overlay' });
  await expect(xrayDialog).toBeVisible();
  await expect(xrayDialog.getByText('Live Architecture Flow')).toBeVisible();
  await xrayDialog.getByRole('button', { name: /Run 200-Vehicle Burst Test/i }).click();
  await expect(xrayDialog.getByText(/Flushed 600 synthetic GPS pings/i)).toBeVisible();
  await page.keyboard.press('Escape');
  await expect(xrayDialog).toBeHidden();

  // 9. Navigation tabs + SHA-256 Audit Chain Verification
  const tabs = ['Trips', 'Vehicles', 'Reports', 'Audit Log', 'People', 'Profile'] as const;
  for (const tabLabel of tabs) {
    await page.getByRole('navigation').getByRole('button', { name: tabLabel }).click();
    await expect(page.locator('header').getByText(tabLabel, { exact: true })).toBeVisible();
    await expectNoHorizontalOverflow(page, `${tabLabel} @ 1280x800`);
    if (tabLabel === 'Audit Log') {
      await page.getByRole('button', { name: /Verify Ledger Integrity/i }).click();
      await expect(page.getByTestId('audit-chain-verification-badge')).toContainText(
        'Cryptographic Chain Verified'
      );
      await expect(page.getByTestId('audit-chain-verification-badge')).toContainText('HEAD ');
    }
  }

  expect(pageErrors, `Unexpected uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join('; ')}`).toEqual([]);
});

test('mobile PWA: /driver-live/:token renders cleanly at 390x844 and streams GPS ping', async ({
  page
}) => {
  const consoleErrors: string[] = [];
  const pageErrors: string[] = [];
  page.on('console', (msg) => {
    if (msg.type() === 'error') consoleErrors.push(msg.text());
  });
  page.on('pageerror', (err) => pageErrors.push(err.message));

  await page.setViewportSize({ width: 390, height: 844 });
  if (!process.env.E2E_USE_LIVE_API) {
    await installMockBackend(page);
  }

  await page.goto('/driver-live/signed-e2e-bridge-token');
  await expect(page.getByText('FLOW Driver Live')).toBeVisible();
  await expect(page.getByText('B 9901 PWA • Phone Bridge Driver')).toBeVisible();

  await page.getByRole('button', { name: /Test Ping/i }).click();
  await expect(page.getByText('1 ping sent')).toBeVisible();
  await expectNoHorizontalOverflow(page, '/driver-live/:token @ 390x844');

  expect(pageErrors, `Unexpected uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join('; ')}`).toEqual([]);
});

test('public customer tracking: /track/:token renders sanitized ETA, timeline, POD with zero driver PII', async ({
  page
}) => {
  const consoleErrors: string[] = [];
  const pageErrors: string[] = [];
  page.on('console', (msg) => {
    if (msg.type() === 'error') consoleErrors.push(msg.text());
  });
  page.on('pageerror', (err) => pageErrors.push(err.message));

  if (!process.env.E2E_USE_LIVE_API) {
    await installMockBackend(page);
  }

  // Mobile viewport
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/track/demo-track-token-001');
  await expect(page.getByRole('heading', { name: 'TRP-DEMO-001' })).toBeVisible();
  await expect(page.getByText('42 min')).toBeVisible();
  await expect(page.getByText('65%')).toBeVisible();
  await expect(page.getByText('Shipment Progress Timeline')).toBeVisible();
  await expect(page.getByText('Hendra Wijaya (Warehouse Supervisor)')).toBeVisible();
  await expect(page.getByText('demo_driver')).toHaveCount(0);
  await expectNoHorizontalOverflow(page, '/track/:token @ 390x844');

  // Desktop viewport
  await page.setViewportSize({ width: 1280, height: 800 });
  await expectNoHorizontalOverflow(page, '/track/:token @ 1280x800');

  expect(pageErrors, `Unexpected uncaught page errors: ${pageErrors.join('; ')}`).toEqual([]);
  expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join('; ')}`).toEqual([]);
});
