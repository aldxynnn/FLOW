import { apiRequest } from './client';
import type {
  CreateGeofenceRequest,
  GeofenceEventResponse,
  GeofenceResponse
} from './types';

export function listGeofences(): Promise<GeofenceResponse[]> {
  return apiRequest<GeofenceResponse[]>('/geofences');
}

export function createGeofence(payload: CreateGeofenceRequest): Promise<GeofenceResponse> {
  return apiRequest<GeofenceResponse>('/geofences', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function toggleGeofence(id: number, active: boolean): Promise<GeofenceResponse> {
  return apiRequest<GeofenceResponse>(`/geofences/${id}/toggle`, {
    method: 'PATCH',
    body: JSON.stringify({ active })
  });
}

export function deleteGeofence(id: number): Promise<void> {
  return apiRequest<void>(`/geofences/${id}`, {
    method: 'DELETE'
  });
}

export function listGeofenceEvents(limit = 40): Promise<GeofenceEventResponse[]> {
  return apiRequest<GeofenceEventResponse[]>(`/geofences/events?limit=${limit}`);
}
