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
