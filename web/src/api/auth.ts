import { apiRequest } from './client';
import type {
  LoginRequest,
  LoginResponse,
  LogoutRequest,
  MeResponse,
  WsTicketResponse
} from './types';

export function login(payload: LoginRequest): Promise<LoginResponse> {
  return apiRequest<LoginResponse>('/auth/login', {
    method: 'POST',
    body: JSON.stringify(payload),
    skipAuthRefresh: true
  });
}

export function logout(payload?: LogoutRequest): Promise<void> {
  return apiRequest<void>('/auth/logout', {
    method: 'POST',
    body: JSON.stringify(payload ?? {}),
    skipAuthRefresh: true
  });
}

export function getMe(): Promise<MeResponse> {
  return apiRequest<MeResponse>('/auth/me');
}

export function issueWsTicket(): Promise<WsTicketResponse> {
  return apiRequest<WsTicketResponse>('/auth/ws-ticket', {
    method: 'POST'
  });
}
