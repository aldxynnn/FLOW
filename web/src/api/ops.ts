import { demoMode } from '../demo/mode';
import { API_BASE_URL, ApiClientError, apiRequest } from './client';
import type { PublicTrackingResponse, TripResponse } from './types';

export function issueTripTrackingToken(tripId: number): Promise<TripResponse> {
  return apiRequest<TripResponse>(`/trips/${tripId}/tracking-token`, {
    method: 'POST'
  });
}

/**
 * Public, unauthenticated customer tracking fetch.
 * Never attaches Bearer tokens or triggers auth refresh.
 */
export async function fetchPublicTracking(
  token: string
): Promise<PublicTrackingResponse> {
  if (demoMode) {
    const { demoTracking } = await import('../demo/fixture');
    return demoTracking(Number(token));
  }
  const encoded = encodeURIComponent(token);
  const response = await fetch(`${API_BASE_URL}/public/track/${encoded}`, {
    method: 'GET',
    headers: { Accept: 'application/json' }
  });

  if (!response.ok) {
    let message = `Unable to load tracking link (${response.status})`;
    let code = `HTTP_${response.status}`;
    try {
      const parsed = (await response.json()) as { message?: string; code?: string };
      if (parsed.message) message = parsed.message;
      if (parsed.code) code = parsed.code;
    } catch {
      // Ignore non-JSON error body
    }
    throw new ApiClientError(response.status, code, message);
  }

  return (await response.json()) as PublicTrackingResponse;
}

export function getPublicPodPhotoUrl(token: string): string {
  return `${API_BASE_URL}/public/track/${encodeURIComponent(token)}/pod/photo`;
}
