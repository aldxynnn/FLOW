import { API_BASE_URL, ApiClientError, apiRequest } from './client';
import type {
  AiDispatchCommandRequest,
  AiDispatchCommandResponse,
  BreakdownRequest,
  BurstTestResponse,
  ColdChainAlertEvent,
  DeadzoneRequest,
  DeadzoneStartedResponse,
  DoorBreachRequest,
  FleetReplayResponse,
  HazardRequest,
  HazardRerouteEvent,
  PublicTrackingResponse,
  RescueDispatchedEvent,
  SimulatorStateResponse,
  ThermalSpikeRequest,
  TripResponse,
  XrayMetricsSnapshot
} from './types';

export function getSimulatorState(): Promise<SimulatorStateResponse> {
  return apiRequest<SimulatorStateResponse>('/ops/simulator/state');
}

export function startSimulator(vehicleCount = 30): Promise<SimulatorStateResponse> {
  return apiRequest<SimulatorStateResponse>('/ops/simulator/start', {
    method: 'POST',
    body: JSON.stringify({ vehicleCount })
  });
}

export function stopSimulator(): Promise<SimulatorStateResponse> {
  return apiRequest<SimulatorStateResponse>('/ops/simulator/stop', {
    method: 'POST'
  });
}

export function injectHazard(payload: HazardRequest): Promise<HazardRerouteEvent> {
  return apiRequest<HazardRerouteEvent>('/ops/chaos/hazard', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function clearHazards(): Promise<SimulatorStateResponse> {
  return apiRequest<SimulatorStateResponse>('/ops/chaos/hazards', {
    method: 'DELETE'
  });
}

export function triggerBreakdown(
  payload: BreakdownRequest = {}
): Promise<RescueDispatchedEvent> {
  return apiRequest<RescueDispatchedEvent>('/ops/chaos/breakdown', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function triggerDeadzone(
  payload: DeadzoneRequest = {}
): Promise<DeadzoneStartedResponse> {
  return apiRequest<DeadzoneStartedResponse>('/ops/chaos/deadzone', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function triggerThermalSpike(
  payload: ThermalSpikeRequest = {}
): Promise<ColdChainAlertEvent> {
  return apiRequest<ColdChainAlertEvent>('/ops/chaos/thermal-spike', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function triggerDoorBreach(
  payload: DoorBreachRequest = {}
): Promise<ColdChainAlertEvent> {
  return apiRequest<ColdChainAlertEvent>('/ops/chaos/door-breach', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function listColdChainAlerts(limit = 30): Promise<ColdChainAlertEvent[]> {
  return apiRequest<ColdChainAlertEvent[]>(`/ops/cold-chain/alerts?limit=${limit}`);
}

export function acknowledgeColdChainAlert(alertId: string): Promise<ColdChainAlertEvent> {
  return apiRequest<ColdChainAlertEvent>(
    `/ops/cold-chain/alerts/${encodeURIComponent(alertId)}/ack`,
    { method: 'POST' }
  );
}

export function executeAiDispatchCommand(
  payload: AiDispatchCommandRequest
): Promise<AiDispatchCommandResponse> {
  return apiRequest<AiDispatchCommandResponse>('/ops/ai-dispatch/command', {
    method: 'POST',
    body: JSON.stringify(payload)
  });
}

export function fetchFleetReplay(
  params: { from?: string; to?: string; maxBuckets?: number } = {}
): Promise<FleetReplayResponse> {
  const query = new URLSearchParams();
  if (params.from) query.set('from', params.from);
  if (params.to) query.set('to', params.to);
  if (params.maxBuckets !== undefined) query.set('maxBuckets', String(params.maxBuckets));
  const suffix = query.toString() ? `?${query.toString()}` : '';
  return apiRequest<FleetReplayResponse>(`/ops/replay${suffix}`);
}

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

export function fetchXraySnapshot(): Promise<XrayMetricsSnapshot> {
  return apiRequest<XrayMetricsSnapshot>('/ops/xray/snapshot');
}

export function runXrayBurstTest(vehicleCount = 200): Promise<BurstTestResponse> {
  return apiRequest<BurstTestResponse>('/ops/xray/burst-test', {
    method: 'POST',
    body: JSON.stringify({ vehicleCount })
  });
}

/**
 * Streams Admin-only Engineering X-Ray metrics from `/api/ops/xray/metrics` (SSE)
 * using Bearer auth headers so JWTs never leak into query strings.
 */
export async function streamXrayMetrics(
  accessToken: string,
  onSnapshot: (snapshot: XrayMetricsSnapshot) => void,
  signal: AbortSignal
): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/ops/xray/metrics`, {
    method: 'GET',
    headers: {
      Accept: 'text/event-stream',
      Authorization: `Bearer ${accessToken}`
    },
    signal
  });

  if (!response.ok || !response.body) {
    throw new ApiClientError(
      response.status,
      `HTTP_${response.status}`,
      `Unable to open X-Ray metrics stream (${response.status})`
    );
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  try {
    while (!signal.aborted) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const chunks = buffer.split(/\r?\n\r?\n/);
      buffer = chunks.pop() ?? '';

      for (const chunk of chunks) {
        const dataLines = chunk
          .split(/\r?\n/)
          .filter((line) => line.startsWith('data:'))
          .map((line) => line.slice(5).trim());
        if (dataLines.length === 0) continue;
        try {
          const parsed = JSON.parse(dataLines.join('\n')) as XrayMetricsSnapshot;
          onSnapshot(parsed);
        } catch {
          // Ignore malformed keepalive chunks
        }
      }
    }
  } finally {
    reader.releaseLock();
  }
}
