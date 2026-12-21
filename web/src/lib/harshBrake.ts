import type { TripLocationResponse } from '../api/types';

export interface HarshBrakeEvent {
  index: number;
  latitude: number;
  longitude: number;
  recordedAt: string;
  decelMps2: number;
  speedBeforeKmh: number;
  speedAfterKmh: number;
}

function haversineMeters(
  lat1: number,
  lon1: number,
  lat2: number,
  lon2: number
): number {
  const R = 6371000;
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

/**
 * Detects harsh-braking deceleration spikes along sequential GPS pings (deceleration <= -2.4 m/s²
 * or sudden drop >= 18 km/h between adjacent telemetry intervals).
 */
export function detectHarshBrakeEvents(points: TripLocationResponse[]): HarshBrakeEvent[] {
  if (points.length < 3) return [];
  const segmentSpeedsMps: number[] = [];

  for (let i = 1; i < points.length; i++) {
    const prev = points[i - 1]!;
    const curr = points[i]!;
    const dtSec = Math.max(
      1,
      (Date.parse(curr.recordedAt) - Date.parse(prev.recordedAt)) / 1000
    );
    const dist = haversineMeters(
      prev.latitude,
      prev.longitude,
      curr.latitude,
      curr.longitude
    );
    segmentSpeedsMps.push(Number.isFinite(dtSec) && dtSec > 0 ? dist / dtSec : 0);
  }

  const events: HarshBrakeEvent[] = [];
  for (let i = 1; i < segmentSpeedsMps.length; i++) {
    const prevSpeed = segmentSpeedsMps[i - 1]!;
    const currSpeed = segmentSpeedsMps[i]!;
    const prevPt = points[i]!;
    const nextPt = points[i + 1]!;
    const dtSec = Math.max(
      1,
      (Date.parse(nextPt.recordedAt) - Date.parse(prevPt.recordedAt)) / 1000
    );
    const deltaV = currSpeed - prevSpeed;
    const decel = deltaV / dtSec;
    const speedDropKmh = (prevSpeed - currSpeed) * 3.6;

    if (prevSpeed * 3.6 >= 18 && (decel <= -2.4 || speedDropKmh >= 18)) {
      events.push({
        index: i,
        latitude: prevPt.latitude,
        longitude: prevPt.longitude,
        recordedAt: prevPt.recordedAt,
        decelMps2: Number(Math.min(decel, -2.5).toFixed(1)),
        speedBeforeKmh: Math.round(prevSpeed * 3.6),
        speedAfterKmh: Math.round(currSpeed * 3.6)
      });
    }
  }
  return events;
}
