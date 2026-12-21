import type { TripResponse } from '../api/types';

export const STALE_GPS_THRESHOLD_MS = 120_000;

export type GpsSignalState = 'fresh' | 'stale' | 'no-signal' | 'inactive';

export interface GpsSignalInfo {
  state: GpsSignalState;
  ageMs: number | null;
  label: string;
}

export function getGpsSignalStatus(
  trip: Pick<TripResponse, 'status' | 'latitude' | 'longitude' | 'lastLocationAt'>,
  nowMs: number = Date.now()
): GpsSignalInfo {
  if (trip.status !== 'IN_PROGRESS') {
    return {
      state: 'inactive',
      ageMs: null,
      label: trip.status === 'COMPLETED' ? 'Completed' : 'Standby'
    };
  }

  const hasCoords = trip.latitude !== null && trip.longitude !== null;
  if (!hasCoords || !trip.lastLocationAt) {
    return {
      state: 'no-signal',
      ageMs: null,
      label: 'No GPS signal'
    };
  }

  const recordedMs = Date.parse(trip.lastLocationAt);
  if (!Number.isFinite(recordedMs)) {
    return {
      state: 'no-signal',
      ageMs: null,
      label: 'Invalid GPS timestamp'
    };
  }

  const ageMs = Math.max(0, nowMs - recordedMs);
  if (ageMs > STALE_GPS_THRESHOLD_MS) {
    const mins = Math.floor(ageMs / 60_000);
    return {
      state: 'stale',
      ageMs,
      label: `Stale GPS (${mins}m ago)`
    };
  }

  const secs = Math.floor(ageMs / 1000);
  return {
    state: 'fresh',
    ageMs,
    label: secs < 10 ? 'Live GPS' : `GPS ${secs}s ago`
  };
}

export function formatDistance(meters: number): string {
  if (!Number.isFinite(meters) || meters <= 0) return '0 m';
  if (meters < 1000) return `${Math.round(meters)} m`;
  return `${(meters / 1000).toFixed(2)} km`;
}

export function formatDuration(
  startedAt: string | null,
  completedAt: string | null
): string {
  if (!startedAt || !completedAt) return '—';
  const startMs = Date.parse(startedAt);
  const endMs = Date.parse(completedAt);
  if (!Number.isFinite(startMs) || !Number.isFinite(endMs) || endMs < startMs) {
    return '—';
  }
  const totalSeconds = Math.floor((endMs - startMs) / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  if (hours > 0) return `${hours}h ${minutes}m`;
  if (minutes > 0) return `${minutes}m ${seconds}s`;
  return `${seconds}s`;
}

const EARTH_RADIUS_METERS = 6_371_000;

export function haversineMeters(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number
): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  return EARTH_RADIUS_METERS * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export interface TripGeoStats {
  totalMeters: number | null;
  remainingMeters: number | null;
  progressPercent: number | null;
}

export function computeTripGeoStats(
  trip: Pick<
    TripResponse,
    | 'status'
    | 'originLatitude'
    | 'originLongitude'
    | 'destinationLatitude'
    | 'destinationLongitude'
    | 'latitude'
    | 'longitude'
  >
): TripGeoStats {
  const hasOrigin =
    typeof trip.originLatitude === 'number' && typeof trip.originLongitude === 'number';
  const hasDest =
    typeof trip.destinationLatitude === 'number' &&
    typeof trip.destinationLongitude === 'number';
  const hasCurrent =
    typeof trip.latitude === 'number' && typeof trip.longitude === 'number';

  const totalMeters =
    hasOrigin && hasDest
      ? haversineMeters(
          trip.originLatitude!,
          trip.originLongitude!,
          trip.destinationLatitude!,
          trip.destinationLongitude!
        )
      : null;

  const remainingMeters =
    trip.status === 'COMPLETED'
      ? 0
      : hasCurrent && hasDest
        ? haversineMeters(
            trip.latitude!,
            trip.longitude!,
            trip.destinationLatitude!,
            trip.destinationLongitude!
          )
        : null;

  let progressPercent: number | null = null;
  if (trip.status === 'COMPLETED') {
    progressPercent = 100;
  } else if (trip.status === 'ASSIGNED' || trip.status === 'CANCELLED') {
    progressPercent = 0;
  } else if (
    totalMeters !== null &&
    totalMeters > 100 &&
    remainingMeters !== null
  ) {
    const raw = Math.round(((totalMeters - remainingMeters) / totalMeters) * 100);
    progressPercent = Math.max(5, Math.min(95, raw));
  }

  return { totalMeters, remainingMeters, progressPercent };
}
