import { apiFetchBlob, apiRequest } from './client';
import type {
  AssignTripRequest,
  CancelTripRequest,
  CreateTripRequest,
  TripExportFilter,
  TripIssueResponse,
  TripLocationResponse,
  TripPodResponse,
  TripResponse,
  TripRouteResponse,
  UpdateTripIssueRequest
} from './types';

export function listTrips(): Promise<TripResponse[]> {
  return apiRequest<TripResponse[]>('/trips');
}

export function getTrip(id: number): Promise<TripResponse> {
  return apiRequest<TripResponse>(`/trips/${id}`);
}

export function createTrip(payload: CreateTripRequest): Promise<TripResponse> {
  return apiRequest<TripResponse>('/trips', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function assignTrip(
  id: number,
  payload: AssignTripRequest
): Promise<TripResponse> {
  return apiRequest<TripResponse>(`/trips/${id}/assign`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function cancelTrip(
  id: number,
  payload?: CancelTripRequest
): Promise<TripResponse> {
  return apiRequest<TripResponse>(`/trips/${id}/cancel`, {
    method: 'POST',
    body: JSON.stringify(payload ?? {})
  });
}

export function getTripLocations(id: number): Promise<TripLocationResponse[]> {
  return apiRequest<TripLocationResponse[]>(`/trips/${id}/locations`);
}

export function getTripRoute(id: number): Promise<TripRouteResponse> {
  return apiRequest<TripRouteResponse>(`/trips/${id}/route`);
}

export function getTripPod(id: number): Promise<TripPodResponse> {
  return apiRequest<TripPodResponse>(`/trips/${id}/pod`);
}

export function getTripPodPhotoBlob(id: number): Promise<Blob> {
  return apiFetchBlob(`/trips/${id}/pod/photo`);
}

export function listTripIssues(id: number): Promise<TripIssueResponse[]> {
  return apiRequest<TripIssueResponse[]>(`/trips/${id}/issues`);
}

export function updateTripIssue(
  tripId: number,
  issueId: number,
  payload: UpdateTripIssueRequest
): Promise<TripIssueResponse> {
  return apiRequest<TripIssueResponse>(`/trips/${tripId}/issues/${issueId}`, {
    method: 'PATCH',
    body: JSON.stringify(payload)
  });
}

export function exportTripsCsv(filter: TripExportFilter): Promise<Blob> {
  const params = new URLSearchParams();
  if (filter.status) params.set('status', filter.status);
  if (filter.driverUsername) params.set('driverUsername', filter.driverUsername);
  if (filter.vehiclePlate) params.set('vehiclePlate', filter.vehiclePlate);
  if (filter.from) params.set('from', filter.from);
  if (filter.to) params.set('to', filter.to);
  const qs = params.toString();
  return apiFetchBlob(`/trips/export${qs ? `?${qs}` : ''}`);
}
