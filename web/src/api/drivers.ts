import { apiRequest } from './client';
import type { DriverSummary } from './types';

export function listDrivers(): Promise<DriverSummary[]> {
  return apiRequest<DriverSummary[]>('/drivers');
}
