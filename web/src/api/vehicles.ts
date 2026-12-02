import { apiRequest } from './client';
import type {
  CreateMaintenanceRequest,
  UpdateMaintenanceRequest,
  VehicleMaintenanceResponse,
  VehicleRequest,
  VehicleResponse,
  VehicleStatus
} from './types';

export function listVehicles(): Promise<VehicleResponse[]> {
  return apiRequest<VehicleResponse[]>('/vehicles');
}

export function createVehicle(payload: VehicleRequest): Promise<VehicleResponse> {
  return apiRequest<VehicleResponse>('/vehicles', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function updateVehicleStatus(
  id: number,
  status: VehicleStatus,
  notes?: string
): Promise<VehicleResponse> {
  const params = new URLSearchParams({ status });
  if (notes !== undefined && notes.trim().length > 0) {
    params.set('notes', notes.trim());
  }
  return apiRequest<VehicleResponse>(`/vehicles/${id}/status?${params.toString()}`, {
    method: 'PATCH'
  });
}

export function listVehicleMaintenance(
  id: number
): Promise<VehicleMaintenanceResponse[]> {
  return apiRequest<VehicleMaintenanceResponse[]>(`/vehicles/${id}/maintenance`);
}

export function createVehicleMaintenance(
  id: number,
  payload: CreateMaintenanceRequest
): Promise<VehicleMaintenanceResponse> {
  return apiRequest<VehicleMaintenanceResponse>(`/vehicles/${id}/maintenance`, {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function updateVehicleMaintenance(
  vehicleId: number,
  logId: number,
  payload: UpdateMaintenanceRequest
): Promise<VehicleMaintenanceResponse> {
  return apiRequest<VehicleMaintenanceResponse>(
    `/vehicles/${vehicleId}/maintenance/${logId}`,
    {
      method: 'PATCH',
      body: JSON.stringify(payload)
    }
  );
}
