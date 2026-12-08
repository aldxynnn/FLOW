import { API_BASE_URL, ApiClientError, apiRequest } from './client';
import type {
  DriverBridgeSessionSnapshot,
  DriverBridgeTelemetryAck,
  DriverBridgeTelemetryRequest,
  PairPhoneRequest,
  PairPhoneResponse,
  PodVerificationResponse
} from './types';

// --- Operations Console Endpoints (JWT-authenticated, Admin/Dispatcher) ---

export function pairPhoneSession(
  payload: PairPhoneRequest = {}
): Promise<PairPhoneResponse> {
  return apiRequest<PairPhoneResponse>('/driver-bridge/pair', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function listDriverBridgeSessions(): Promise<DriverBridgeSessionSnapshot[]> {
  return apiRequest<DriverBridgeSessionSnapshot[]>('/driver-bridge/sessions');
}

export function listRecentPodVerifications(): Promise<PodVerificationResponse[]> {
  return apiRequest<PodVerificationResponse[]>('/driver-bridge/pod-verifications');
}

// --- Ephemeral Bridge-Token-Authorized Endpoints (No JWT; strictly signed 30m token) ---

async function parseBridgeResponse<T>(response: Response): Promise<T> {
  const text = await response.text();
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    let code = 'BRIDGE_ERROR';
    try {
      const parsed = JSON.parse(text) as { message?: string; code?: string };
      if (parsed.message) message = parsed.message;
      if (parsed.code) code = parsed.code;
    } catch {
      // keep default message
    }
    throw new ApiClientError(response.status, code, message);
  }
  return JSON.parse(text) as T;
}

export async function getLiveBridgeSession(
  token: string
): Promise<DriverBridgeSessionSnapshot> {
  const response = await fetch(
    `${API_BASE_URL}/driver-bridge/live/${encodeURIComponent(token)}`,
    { method: 'GET' }
  );
  return parseBridgeResponse<DriverBridgeSessionSnapshot>(response);
}

export async function sendBridgeTelemetry(
  token: string,
  ping: DriverBridgeTelemetryRequest
): Promise<DriverBridgeTelemetryAck> {
  const response = await fetch(
    `${API_BASE_URL}/driver-bridge/live/${encodeURIComponent(token)}/telemetry`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(ping)
    }
  );
  return parseBridgeResponse<DriverBridgeTelemetryAck>(response);
}

export async function sendBridgeTelemetryBatch(
  token: string,
  pings: DriverBridgeTelemetryRequest[]
): Promise<DriverBridgeTelemetryAck> {
  const response = await fetch(
    `${API_BASE_URL}/driver-bridge/live/${encodeURIComponent(token)}/telemetry/batch`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pings })
    }
  );
  return parseBridgeResponse<DriverBridgeTelemetryAck>(response);
}

export async function disconnectBridgeSession(
  token: string
): Promise<DriverBridgeSessionSnapshot> {
  const response = await fetch(
    `${API_BASE_URL}/driver-bridge/live/${encodeURIComponent(token)}/disconnect`,
    { method: 'POST' }
  );
  return parseBridgeResponse<DriverBridgeSessionSnapshot>(response);
}

export interface SubmitBridgePodInput {
  recipientName: string;
  notes?: string;
  latitude?: number | null;
  longitude?: number | null;
  captureSource?: string;
  cameraMetadata?: string;
  photo: File;
}

export async function submitBridgePod(
  token: string,
  input: SubmitBridgePodInput
): Promise<PodVerificationResponse> {
  const form = new FormData();
  form.append('recipientName', input.recipientName);
  if (input.notes) form.append('notes', input.notes);
  if (typeof input.latitude === 'number') form.append('latitude', String(input.latitude));
  if (typeof input.longitude === 'number') form.append('longitude', String(input.longitude));
  form.append('captureSource', input.captureSource ?? 'PWA_CAMERA_BRIDGE');
  if (input.cameraMetadata) form.append('cameraMetadata', input.cameraMetadata);
  form.append('photo', input.photo);

  const response = await fetch(
    `${API_BASE_URL}/driver-bridge/live/${encodeURIComponent(token)}/pod`,
    {
      method: 'POST',
      body: form
    }
  );
  return parseBridgeResponse<PodVerificationResponse>(response);
}

export function buildDriverBridgeWsUrl(token: string): string {
  const base = API_BASE_URL.replace(/\/api$/, '');
  const wsBase = base.replace(/^http/, 'ws');
  return `${wsBase}/ws/driver-bridge?token=${encodeURIComponent(token)}`;
}
