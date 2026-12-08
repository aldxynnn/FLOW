import { apiRequest } from './client';
import type { DriverSafetyScoreResponse, DriverSummary } from './types';

export function listDrivers(): Promise<DriverSummary[]> {
  return apiRequest<DriverSummary[]>('/drivers');
}

export function listDriverSafetyScores(): Promise<DriverSafetyScoreResponse[]> {
  return apiRequest<DriverSafetyScoreResponse[]>('/drivers/safety-scores');
}

export function getMyDriverSafetyScore(): Promise<DriverSafetyScoreResponse> {
  return apiRequest<DriverSafetyScoreResponse>('/drivers/safety-scores/me');
}
