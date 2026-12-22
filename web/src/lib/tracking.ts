import type { TripResponse } from '../api/types';

/**
 * Returns true when the trip already carries a public customer tracking token
 * with at least 60 seconds remaining before expiration.
 */
export function isTrackingTokenUsable(trip: TripResponse): boolean {
  if (!trip.trackingToken) return false;
  if (!trip.trackingTokenExpiresAt) return true;
  const expiresAtMs = Date.parse(trip.trackingTokenExpiresAt);
  return Number.isFinite(expiresAtMs) && expiresAtMs > Date.now() + 60_000;
}
