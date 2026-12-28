import type { TripResponse } from '../api/types';

// Leave time for the dispatcher to share the link and the customer to open it.
export function isTrackingTokenUsable(
  trip: Pick<TripResponse, 'trackingToken' | 'trackingTokenExpiresAt'>
): boolean {
  if (!trip.trackingToken?.trim()) return false;
  if (!trip.trackingTokenExpiresAt) return true;
  const expiresAtMs = Date.parse(trip.trackingTokenExpiresAt);
  return Number.isFinite(expiresAtMs) && expiresAtMs > Date.now() + 60_000;
}
