import { apiRequest } from './client';
import type { CreateUserRequest, UserResponse } from './types';

export function listUsers(): Promise<UserResponse[]> {
  return apiRequest<UserResponse[]>('/users');
}

export function createUser(payload: CreateUserRequest): Promise<UserResponse> {
  return apiRequest<UserResponse>('/users', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function setUserEnabled(
  id: number,
  enabled: boolean
): Promise<UserResponse> {
  return apiRequest<UserResponse>(`/users/${id}/enabled`, {
    method: 'PATCH',
    body: JSON.stringify({ enabled })
  });
}
