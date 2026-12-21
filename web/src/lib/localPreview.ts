import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

/**
 * Dev-only local design preview harness activated exclusively via `?preview=1` (or `VITE_LOCAL_PREVIEW=true`).
 * Lets reviewers inspect every FLOW v3.0 Cargo Diorama view locally without requiring PostgreSQL/PostGIS running.
 * Completely inactive in production builds, unit tests, and Playwright E2E tests.
 */
export function maybeEnableLocalDesignPreview(): boolean {
  if (!import.meta.env.DEV) return false;
  if (typeof window === 'undefined') return false;

  const params = new URLSearchParams(window.location.search);
  const enabled =
    params.get('preview') === '1' ||
    import.meta.env.VITE_LOCAL_PREVIEW === 'true';

  if (!enabled) return false;

  const now = new Date().toISOString();
  const earlier = new Date(Date.now() - 28 * 60_000).toISOString();
  const nextWeek = new Date(Date.now() + 7 * 86_400_000).toISOString();
  const hash1 = '8f4e2a19c7b603d41e9a5c8f2b1d7e304a6c9f0123456789abcdef0123456789';
  const hash2 = '3c7b91e04d5a82f619c3e7b4a0d8f1256e9a3c47890123456789abcdef987654';
  const hash3 = 'c91d4f20a8e7631b5d2a9f4c7e0b3182a4f6d9023456789abcdef1122334455';

  const mockTrips = [
    {
      id: 1,
      code: 'TRP-CKR-001',
      origin: 'Tanjung Priok Port, Jakarta Utara',
      destination: 'Cikarang Hub · Dock B4',
      vehiclePlate: 'B 9101 FLW',
      driverUsername: 'budi_santoso',
      status: 'IN_PROGRESS',
      etaMinutes: 25,
      startedAt: earlier,
      completedAt: null,
      latitude: -6.2248,
      longitude: 106.8265,
      lastLocationAt: now,
      trackingToken: 'demo-track-token-001',
      trackingTokenExpiresAt: nextWeek
    },
    {
      id: 2,
      code: 'TRP-BDG-002',
      origin: 'Cikarang Industrial Hub',
      destination: 'Gedebage Cold Storage, Bandung',
      vehiclePlate: 'B 9103 FLW',
      driverUsername: 'ahmad_fauzi',
      status: 'ASSIGNED',
      etaMinutes: 55,
      startedAt: null,
      completedAt: null,
      latitude: -6.298,
      longitude: 107.145,
      lastLocationAt: earlier,
      trackingToken: 'demo-track-token-002',
      trackingTokenExpiresAt: nextWeek
    },
    {
      id: 3,
      code: 'TRP-SMG-003',
      origin: 'Marunda Logistics Park',
      destination: 'Karawang East Depot',
      vehiclePlate: 'B 9102 FLW',
      driverUsername: 'hendra_kusuma',
      status: 'COMPLETED',
      etaMinutes: 0,
      startedAt: earlier,
      completedAt: now,
      latitude: -6.315,
      longitude: 107.295,
      lastLocationAt: now,
      trackingToken: 'demo-track-token-003',
      trackingTokenExpiresAt: nextWeek
    }
  ];

  const mockVehicles = [
    {
      id: 1,
      plateNumber: 'B 9101 FLW',
      model: 'Isuzu Elf NMR 71',
      type: 'TRUCK',
      status: 'ON_TRIP',
      lastMaintenanceAt: earlier,
      nextMaintenanceAt: nextWeek,
      maintenanceNotes: 'Brakes & tires inspected prior to Priok corridor.'
    },
    {
      id: 2,
      plateNumber: 'B 9102 FLW',
      model: 'Mitsubishi Colt Diesel FE 74',
      type: 'VAN',
      status: 'AVAILABLE',
      lastMaintenanceAt: earlier,
      nextMaintenanceAt: nextWeek,
      maintenanceNotes: 'Ready in Bay 2 for afternoon dispatch.'
    },
    {
      id: 3,
      plateNumber: 'B 9103 FLW',
      model: 'Hino Dutro 136 HD',
      type: 'TRUCK',
      status: 'MAINTENANCE',
      lastMaintenanceAt: earlier,
      nextMaintenanceAt: nextWeek,
      maintenanceNotes: 'Scheduled ABS sensor calibration & fluid service.'
    }
  ];

  const mockRoute = {
    tripId: 1,
    tripCode: 'TRP-CKR-001',
    status: 'IN_PROGRESS',
    pointCount: 7,
    totalDistanceMeters: 36900,
    startedAt: earlier,
    completedAt: null,
    coordinates: [
      [106.879, -6.112],
      [106.862, -6.145],
      [106.845, -6.178],
      [106.835, -6.205],
      [106.8342, -6.2065],
      [106.831, -6.216],
      [106.8265, -6.2248]
    ],
    points: [
      { latitude: -6.112, longitude: 106.879, recordedAt: new Date(Date.now() - 24 * 60_000).toISOString() },
      { latitude: -6.145, longitude: 106.862, recordedAt: new Date(Date.now() - 20 * 60_000).toISOString() },
      { latitude: -6.178, longitude: 106.845, recordedAt: new Date(Date.now() - 16 * 60_000).toISOString() },
      { latitude: -6.205, longitude: 106.835, recordedAt: new Date(Date.now() - 13 * 60_000).toISOString() },
      // Sudden deceleration between point 4 & 5 to trigger Harsh-Brake Marker in playback!
      { latitude: -6.2065, longitude: 106.8342, recordedAt: new Date(Date.now() - 12 * 60_000).toISOString() },
      { latitude: -6.216, longitude: 106.831, recordedAt: new Date(Date.now() - 6 * 60_000).toISOString() },
      { latitude: -6.2248, longitude: 106.8265, recordedAt: now }
    ]
  };

  const originalFetch = window.fetch.bind(window);
  window.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
    const urlStr = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url;
    if (!urlStr.includes('/api/')) {
      return originalFetch(input, init);
    }

    const okJson = (body: unknown) =>
      new Response(JSON.stringify(body), {
        status: 200,
        headers: { 'Content-Type': 'application/json' }
      });

    if (urlStr.endsWith('/api/auth/login')) {
      let username = 'demo_admin';
      try {
        const body = typeof init?.body === 'string' ? JSON.parse(init.body) : {};
        if (body.username) username = String(body.username);
      } catch {
        // ignore parse errors
      }
      const role = username.toLowerCase().includes('dispatch') ? 'DISPATCHER' : 'ADMIN';
      return okJson({
        accessToken: 'preview-access',
        refreshToken: 'preview-refresh',
        tokenType: 'Bearer',
        expiresIn: 900,
        username,
        role
      });
    }
    if (urlStr.endsWith('/api/auth/me')) return okJson({ username: 'demo_admin', role: 'ADMIN' });
    if (urlStr.endsWith('/api/auth/logout')) return new Response(null, { status: 204 });
    if (urlStr.endsWith('/api/auth/ws-ticket')) return okJson({ ticket: 'preview-ws', expiresIn: 30 });
    if (urlStr.endsWith('/api/dashboard/summary')) {
      return okJson({
        activeTrips: 14,
        assignedTrips: 4,
        completedTrips: 38,
        totalTrips: 56,
        activeDrivers: 14,
        activeVehicles: 14,
        availableVehicles: 5
      });
    }
    if (urlStr.endsWith('/api/trips')) return okJson(mockTrips);
    if (/\/api\/trips\/\d+\/route$/.test(urlStr)) return okJson(mockRoute);
    if (/\/api\/trips\/\d+\/pod$/.test(urlStr)) {
      return okJson({
        id: 1,
        tripId: 1,
        driverUsername: 'budi_santoso',
        recipientName: 'Hendra Wijaya (Dock B4)',
        notes: 'Pallets sealed & verified at Cikarang gate.',
        hasPhoto: false,
        photoUrl: null,
        photoContentType: null,
        photoSizeBytes: null,
        latitude: -6.2248,
        longitude: 106.8265,
        submittedBy: 'budi_santoso',
        submittedAt: now,
        verification: {
          id: 9,
          tripId: 1,
          podId: 1,
          recipientName: 'Hendra Wijaya (Dock B4)',
          driverUsername: 'budi_santoso',
          captureSource: 'Android CameraX',
          integrityPassed: true,
          integrityNotes: 'EXIF GPS matched within 18m of Dock B4 polygon.',
          aiConfidence: 0.96,
          aiStatus: 'VERIFIED',
          extractedWaybill: 'WB-2026-9101-CKR',
          aiSummary: 'Signed waybill stamp clearly legible; pallet seal intact.',
          auditProvider: 'GEMINI',
          photoContentType: 'image/jpeg',
          photoSizeBytes: 184320,
          latitude: -6.2248,
          longitude: 106.8265,
          auditedAt: now
        }
      });
    }
    if (/\/api\/trips\/\d+\/issues$/.test(urlStr)) {
      return okJson([
        {
          id: 12,
          tripId: 1,
          tripCode: 'TRP-CKR-001',
          driverUsername: 'budi_santoso',
          category: 'TRAFFIC_DELAY',
          severity: 'MEDIUM',
          status: 'ACKNOWLEDGED',
          description: 'Congestion near Semanggi interchange toll entry (+8 min).',
          latitude: -6.2248,
          longitude: 106.8265,
          reportedBy: 'budi_santoso',
          reportedAt: earlier,
          resolutionNote: 'Rerouted via elevated toll lane.',
          resolvedBy: 'demo_admin',
          resolvedAt: null
        }
      ]);
    }
    if (/\/api\/trips\/\d+$/.test(urlStr)) return okJson(mockTrips[0]);
    if (urlStr.endsWith('/api/vehicles')) return okJson(mockVehicles);
    if (/\/api\/vehicles\/\d+\/maintenance/.test(urlStr)) {
      return okJson([
        {
          id: 4,
          vehicleId: 1,
          plateNumber: 'B 9101 FLW',
          title: '20,000 km Brake & Axle Inspection',
          description: 'Front pad thickness 82%, fluids topped.',
          status: 'COMPLETED',
          scheduledAt: earlier,
          completedAt: now,
          createdBy: 'demo_admin',
          createdAt: earlier
        }
      ]);
    }
    if (urlStr.endsWith('/api/drivers')) {
      return okJson([
        { username: 'budi_santoso', role: 'DRIVER', enabled: true },
        { username: 'ahmad_fauzi', role: 'DRIVER', enabled: true }
      ]);
    }
    if (urlStr.endsWith('/api/drivers/safety-scores')) {
      return okJson([
        {
          driverUsername: 'budi_santoso',
          safetyScore: 96,
          rating: 'EXCELLENT',
          harshBrakingCount: 1,
          rapidAccelerationCount: 0,
          overspeedCount: 0,
          totalTelemetryPings: 412,
          lastEventAt: now,
          updatedAt: now
        },
        {
          driverUsername: 'ahmad_fauzi',
          safetyScore: 88,
          rating: 'GOOD',
          harshBrakingCount: 2,
          rapidAccelerationCount: 1,
          overspeedCount: 0,
          totalTelemetryPings: 295,
          lastEventAt: earlier,
          updatedAt: now
        }
      ]);
    }
    if (urlStr.endsWith('/api/users')) {
      return okJson([
        { id: 1, username: 'demo_admin', role: 'ADMIN', enabled: true },
        { id: 2, username: 'budi_santoso', role: 'DRIVER', enabled: true },
        { id: 3, username: 'ahmad_fauzi', role: 'DRIVER', enabled: true }
      ]);
    }
    if (urlStr.endsWith('/api/geofences')) {
      return okJson([
        {
          id: 1,
          name: 'Tanjung Priok Port Terminal',
          zoneType: 'HUB',
          active: true,
          polygon: [
            [106.865, -6.1],
            [106.905, -6.1],
            [106.905, -6.135],
            [106.865, -6.135],
            [106.865, -6.1]
          ],
          centerLat: -6.1175,
          centerLng: 106.885,
          createdBy: 'demo_admin',
          createdAt: earlier,
          updatedAt: now
        },
        {
          id: 2,
          name: 'Cikarang Industrial Hub',
          zoneType: 'WAREHOUSE',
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
          createdBy: 'demo_admin',
          createdAt: earlier,
          updatedAt: now
        }
      ]);
    }
    if (urlStr.includes('/api/geofences/events')) {
      return okJson([
        {
          id: 1,
          geofenceId: 1,
          geofenceName: 'Tanjung Priok Port Terminal',
          zoneType: 'HUB',
          subjectId: 'budi_santoso',
          vehiclePlate: 'B 9101 FLW',
          tripCode: 'TRP-CKR-001',
          eventType: 'EXIT',
          dwellSeconds: 740,
          latitude: -6.112,
          longitude: 106.879,
          occurredAt: earlier
        }
      ]);
    }
    if (urlStr.includes('/api/audit-logs')) {
      return okJson({
        items: [
          {
            id: 3,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'POD_VERIFIED',
            entityType: 'TRIP',
            entityId: '1',
            details: 'Gemini Vision verified waybill WB-2026-9101-CKR (96%)',
            ipAddress: '127.0.0.1',
            createdAt: now,
            prevHash: hash2,
            entryHash: hash3,
            criticalEvent: true
          },
          {
            id: 2,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'TRIP_ASSIGNED',
            entityType: 'TRIP',
            entityId: '1',
            details: 'Dispatched TRP-CKR-001 (B 9101 FLW) to budi_santoso',
            ipAddress: '127.0.0.1',
            createdAt: earlier,
            prevHash: hash1,
            entryHash: hash2,
            criticalEvent: true
          },
          {
            id: 1,
            actorUsername: 'demo_admin',
            actorRole: 'ADMIN',
            action: 'AUTH_LOGIN',
            entityType: 'USER',
            entityId: '1',
            details: 'Operator session authenticated',
            ipAddress: '127.0.0.1',
            createdAt: earlier,
            prevHash: 'GENESIS',
            entryHash: hash1,
            criticalEvent: false
          }
        ],
        page: 0,
        size: 25,
        totalElements: 3,
        totalPages: 1
      });
    }
    if (urlStr.endsWith('/api/audit/verify-chain')) {
      return okJson({
        valid: true,
        totalRecordsChecked: 3,
        verifiedAt: now,
        firstBrokenRecordId: null,
        latestEntryHash: hash3,
        failureReason: null
      });
    }
    if (urlStr.includes('/api/public/track/')) {
      return okJson({
        tripCode: 'TRP-CKR-001',
        origin: 'Tanjung Priok Port, Jakarta Utara',
        destination: 'Cikarang Hub · Dock B4',
        status: 'IN_PROGRESS',
        etaMinutes: 25,
        progressPercent: 68,
        startedAt: earlier,
        completedAt: null,
        latitude: -6.2248,
        longitude: 106.8265,
        lastLocationAt: now,
        routeCoordinates: mockRoute.coordinates,
        timeline: [
          { step: 'DISPATCHED', label: 'Order Dispatched from Tanjung Priok', status: 'COMPLETED', timestamp: earlier },
          { step: 'IN_TRANSIT', label: 'In Transit along Jakarta–Cikarang Corridor', status: 'CURRENT', timestamp: now },
          { step: 'DELIVERED', label: 'Delivered & POD Verified at Dock B4', status: 'UPCOMING', timestamp: null }
        ],
        pod: {
          recipientName: 'Hendra Wijaya (Warehouse Supervisor)',
          submittedAt: now,
          hasPhoto: false,
          photoUrl: null
        },
        expiresAt: nextWeek
      });
    }

    return originalFetch(input, init);
  };

  if (params.get('view') === 'login') {
    useAuthStore.getState().clearSession();
  } else {
    useAuthStore.getState().setSession('preview-access', 'preview-refresh', {
      username: 'demo_admin',
      role: 'ADMIN'
    });
    useOpsStore.getState().setWsStatus('online', 0);
  }

  return true;
}
