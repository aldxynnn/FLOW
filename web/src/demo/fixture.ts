import type {
  PublicTrackingResponse,
  TripResponse,
  TripRouteResponse,
  VehicleResponse
} from '../api/types';
import { ApiClientError } from '../api/client';

// In-memory dispatch exercise. Every page load starts a fresh, independent run.
const since = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString();
const routes: [number, number][][] = [
  [
    [106.88, -6.109],
    [106.885, -6.14],
    [106.884, -6.176],
    [106.875, -6.216],
    [106.875, -6.241],
    [106.901, -6.247],
    [106.94, -6.25],
    [106.973, -6.252],
    [107.002, -6.258]
  ],
  [
    [107.62, -6.973],
    [107.597, -6.958],
    [107.561, -6.929],
    [107.553, -6.895],
    [107.555, -6.84],
    [107.508, -6.819],
    [107.459, -6.783]
  ],
  [],
  [
    [106.67, -6.116],
    [106.71, -6.125],
    [106.746, -6.118],
    [106.778, -6.125],
    [106.83, -6.124],
    [106.88, -6.107]
  ],
  [
    [107.15, -6.286],
    [107.187, -6.312],
    [107.28, -6.348],
    [107.41, -6.436]
  ]
];
// The first vehicle moves along a short sample segment, then waits at the last point.
const demoStart = Date.now();
function simulatePing() {
  const progress = Math.min((Date.now() - demoStart) / 240_000, 1);
  const vehicle = trips[0]!;
  vehicle.longitude = 107.002 + 0.024 * progress;
  vehicle.latitude = -6.258 - 0.004 * progress;
  vehicle.lastLocationAt = since(0);
  routes[0]![8] = [vehicle.longitude, vehicle.latitude];
}

const drivers = ['aditya', 'reza', 'dimas', 'ari', 'bayu', 'indra', 'fajar'];
const trips: TripResponse[] = [
  ['Tanjung Priok, Jakarta', 'Cikarang, Bekasi', 'IN_PROGRESS'],
  ['Gedebage, Bandung', 'Purwakarta Hub', 'IN_PROGRESS'],
  ['Cikarang, Bekasi', 'Karawang DC', 'ASSIGNED'],
  ['Soekarno-Hatta Cargo', 'Tanjung Priok, Jakarta', 'COMPLETED'],
  ['Cikarang, Bekasi', 'Dawuan, Subang', 'COMPLETED']
].map(([origin, destination, status], i) => {
  const point = routes[i]?.at(-1);
  const completedAt = status === 'COMPLETED' ? since(i * 26) : null;
  return {
    id: i + 1,
    code: 'FLW-240' + (i + 1),
    origin: origin!,
    destination: destination!,
    vehiclePlate: 'B 920' + (i + 1) + ' FLW',
    driverUsername: drivers[i]!,
    status: status as TripResponse['status'],
    startedAt: point ? since(45 + i * 39) : null,
    completedAt,
    etaMinutes: [24, 48, 90, 0, 0][i]!,
    latitude: point?.[1] ?? null,
    longitude: point?.[0] ?? null,
    lastLocationAt: point ? (completedAt ?? since(i === 1 ? 6 : 0.15)) : null,
    trackingToken: String(i + 1)
  };
});
const vehicles: VehicleResponse[] = drivers.map((_, i) => ({
  id: i + 1,
  plateNumber: 'B 920' + (i + 1) + ' FLW',
  model: ['Hino 500', 'Isuzu Giga', 'Mitsubishi Fuso'][i % 3]!,
  type: 'TRUCK',
  status: i < 2 ? 'ON_TRIP' : i === 6 ? 'MAINTENANCE' : 'AVAILABLE',
  lastMaintenanceAt: since(23040),
  nextMaintenanceAt: since(-48960),
  maintenanceNotes: null
}));

function routeFor(trip: TripResponse): TripRouteResponse {
  const coordinates = routes[trip.id - 1] ?? [];
  return {
    tripId: trip.id,
    tripCode: trip.code,
    status: trip.status,
    coordinates,
    pointCount: coordinates.length,
    totalDistanceMeters: [
      26700 + Math.round(((trip.longitude ?? 107.002) - 107.002) * 111000),
      31500,
      0,
      24600,
      35100
    ][trip.id - 1]!,
    startedAt: trip.startedAt,
    completedAt: trip.completedAt,
    points: coordinates.map(([longitude, latitude], i) => ({
      longitude,
      latitude,
      recordedAt: new Date(
        Date.parse(trip.startedAt!) +
          ((Date.parse(trip.lastLocationAt!) - Date.parse(trip.startedAt!)) * i) /
            (coordinates.length - 1)
      ).toISOString()
    }))
  };
}
function receipt(trip: TripResponse) {
  return trip.completedAt
    ? {
        recipientName: 'Rama · Receiving desk',
        submittedAt: trip.completedAt,
        hasPhoto: false,
        photoUrl: null
      }
    : null;
}
export function demoTracking(id: number): PublicTrackingResponse {
  simulatePing();
  const trip = trips.find((t) => t.id === id);
  if (!trip) throw new ApiClientError(404, 'DEMO_MISSING', 'Shipment unavailable');
  const {
    code,
    origin,
    destination,
    status,
    etaMinutes,
    startedAt,
    completedAt,
    latitude,
    longitude,
    lastLocationAt
  } = trip;
  const step = completedAt ? 3 : startedAt ? 1 : 0;
  return {
    tripCode: code,
    origin,
    destination,
    status,
    etaMinutes,
    startedAt,
    completedAt,
    latitude,
    longitude,
    lastLocationAt,
    routeCoordinates: routeFor(trip).coordinates,
    expiresAt: null,
    progressPercent: completedAt ? 100 : startedAt ? 62 : 0,
    timeline: ['Dispatched', 'In transit', 'Delivered'].map((label, i) => ({
      step: ['DISPATCHED', 'IN_TRANSIT', 'DELIVERED'][i]!,
      label,
      status: i < step ? 'COMPLETED' : i === step ? 'CURRENT' : 'UPCOMING',
      timestamp: [startedAt, lastLocationAt, completedAt][i] ?? null
    })),
    pod: receipt(trip)
  };
}

function report(params: URLSearchParams) {
  const data = trips.filter((t) => {
    const matches = !['driverUsername', 'status', 'vehiclePlate'].some(
      (k) => params.has(k) && params.get(k) !== t[k as keyof TripResponse]
    );
    const from = params.get('from'),
      to = params.get('to');
    return (
      matches &&
      (!from || (t.startedAt && t.startedAt >= from)) &&
      (!to || (t.startedAt && t.startedAt <= to))
    );
  });
  const rows = data.map((t) => [
    t.code,
    t.origin,
    t.destination,
    t.vehiclePlate,
    t.driverUsername,
    t.status,
    t.startedAt,
    t.completedAt
  ]);
  return new Response(
    [
      'Trip,Origin,Destination,Plate,Driver,Status,Started,Completed',
      ...rows.map((row) => row.map((v) => '"' + (v ?? '').replaceAll('"', '""') + '"').join(','))
    ].join('\r\n'),
    { headers: { 'Content-Type': 'text/csv' } }
  );
}

export function demoRequest(path: string, options: RequestInit): Response {
  const { pathname, searchParams } = new URL(path, 'https://demo.invalid');
  const method = options.method ?? 'GET';
  const json = (data: unknown) => Response.json(data);
  const missing = () => Response.json({ message: 'Unavailable in this demo.' }, { status: 404 });
  simulatePing();
  const active = trips.filter((t) => t.status === 'IN_PROGRESS');
  if (pathname === '/auth/logout') return new Response(null, { status: 204 });
  if (pathname === '/dashboard/summary')
    return json({
      activeTrips: active.length,
      assignedTrips: trips.filter((t) => t.status === 'ASSIGNED').length,
      totalTrips: trips.length,
      completedTrips: trips.filter((t) => t.status === 'COMPLETED').length,
      activeDrivers: active.length,
      activeVehicles: active.length,
      availableVehicles: vehicles.filter((v) => v.status === 'AVAILABLE').length
    });
  if (pathname === '/trips/export') return report(searchParams);
  if (pathname === '/trips' && method === 'GET') return json(trips);
  if (pathname === '/drivers')
    return json(drivers.map((username) => ({ username, role: 'DRIVER', enabled: true })));
  if (pathname === '/vehicles') return json(vehicles);
  if (/^\/vehicles\/\d+\/maintenance$/.test(pathname)) return json([]);
  if (pathname === '/drivers/safety-scores')
    return json(
      drivers.slice(0, 4).map((driverUsername, i) => ({
        driverUsername,
        safetyScore: 97 - i * 4,
        rating: i < 2 ? 'EXCELLENT' : 'GOOD',
        harshBrakingCount: i,
        rapidAccelerationCount: i % 2,
        overspeedCount: 0,
        totalTelemetryPings: 414 - i * 19,
        updatedAt: since(i),
        lastEventAt: since(65 + i)
      }))
    );
  if (pathname === '/geofences/events') return json([]);
  if (pathname === '/geofences')
    return json([
      {
        id: 1,
        name: 'Priok terminal',
        zoneType: 'HUB',
        centerLat: -6.11,
        centerLng: 106.88,
        active: true,
        polygon: [
          [106.87, -6.1],
          [106.89, -6.1],
          [106.89, -6.12],
          [106.87, -6.12],
          [106.87, -6.1]
        ],
        createdBy: 'demo',
        createdAt: since(420),
        updatedAt: since(32)
      }
    ]);
  const [, id, action] = pathname.match(/^\/trips\/(\d+)(?:\/([\w-]+))?$/) ?? [];
  const trip = trips.find((t) => t.id === Number(id));
  if (!trip) return missing();
  if (action === 'assign' && method === 'POST' && trip.status === 'ASSIGNED') {
    const { driverUsername } = JSON.parse(String(options.body));
    if (!drivers.includes(driverUsername)) return missing();
    trip.driverUsername = driverUsername;
  }
  if (action === 'cancel' && method === 'POST' && trip.status === 'ASSIGNED')
    trip.status = 'CANCELLED';
  if (action === 'issues') return json([]);
  if (action === 'route') return json(routeFor(trip));
  if (action === 'pod') {
    if (!trip.completedAt) return missing();
    return json({
      ...receipt(trip),
      id: trip.id,
      tripId: trip.id,
      driverUsername: trip.driverUsername,
      submittedBy: trip.driverUsername,
      notes: 'Unloaded at dock 04',
      latitude: trip.latitude,
      longitude: trip.longitude
    });
  }
  if (!action || ['assign', 'cancel', 'tracking-token'].includes(action)) return json(trip);
  return missing();
}
