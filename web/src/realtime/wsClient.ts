import { API_BASE_URL } from '../api/client';
import { issueWsTicket } from '../api/auth';
import type { OpsWebSocketEvent } from '../api/types';
import type { WsConnectionStatus } from '../stores/opsStore';

export const WS_BASE_DELAY_MS = 1000;
export const WS_MAX_DELAY_MS = 30_000;

export function computeReconnectDelay(
  attempt: number,
  randomFn: () => number = Math.random
): number {
  const exp = Math.min(WS_BASE_DELAY_MS * Math.pow(2, Math.max(0, attempt)), WS_MAX_DELAY_MS);
  const jitterFactor = 0.8 + randomFn() * 0.4; // ±20%
  return Math.round(Math.min(exp * jitterFactor, WS_MAX_DELAY_MS));
}

export function resolveWsOrigin(apiBaseUrl: string = API_BASE_URL): string {
  try {
    const parsed = new URL(apiBaseUrl, window.location.origin);
    const protocol = parsed.protocol === 'https:' ? 'wss:' : 'ws:';
    return `${protocol}//${parsed.host}`;
  } catch {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    return `${protocol}//${window.location.host}`;
  }
}

export interface OpsWebSocketClientOptions {
  onStatusChange: (status: WsConnectionStatus, retryCount: number) => void;
  onEvent: (event: OpsWebSocketEvent) => void;
  fetchTicket?: () => Promise<string>;
  createSocket?: (url: string) => WebSocket;
  randomFn?: () => number;
}

export class OpsWebSocketClient {
  private socket: WebSocket | null = null;
  private retryTimer: ReturnType<typeof setTimeout> | null = null;
  private retryCount = 0;
  private manuallyClosed = false;
  private connecting = false;
  private readonly options: OpsWebSocketClientOptions;

  constructor(options: OpsWebSocketClientOptions) {
    this.options = options;
  }

  async connect(): Promise<void> {
    if (this.connecting || this.socket?.readyState === WebSocket.OPEN) {
      return;
    }

    this.manuallyClosed = false;
    this.clearRetryTimer();
    this.connecting = true;

    try {
      const ticket = this.options.fetchTicket
        ? await this.options.fetchTicket()
        : (await issueWsTicket()).ticket;

      if (this.manuallyClosed) {
        this.connecting = false;
        return;
      }

      const wsUrl = `${resolveWsOrigin()}/ws/ops?ticket=${encodeURIComponent(ticket)}`;
      const ws = this.options.createSocket
        ? this.options.createSocket(wsUrl)
        : new WebSocket(wsUrl);

      this.socket = ws;

      ws.onopen = () => {
        if (this.socket !== ws) return;
        this.connecting = false;
        this.retryCount = 0;
        this.options.onStatusChange('online', 0);
      };

      ws.onmessage = (messageEvent: MessageEvent) => {
        if (this.socket !== ws) return;
        try {
          const parsed = JSON.parse(String(messageEvent.data)) as OpsWebSocketEvent;
          if (parsed && typeof parsed.type === 'string') {
            this.options.onEvent(parsed);
          }
        } catch {
          // Ignore malformed frame
        }
      };

      ws.onerror = () => {
        // onclose will handle reconnect
      };

      ws.onclose = () => {
        if (this.socket !== ws) return;
        this.connecting = false;
        this.socket = null;
        if (this.manuallyClosed) {
          this.options.onStatusChange('offline', 0);
          return;
        }
        this.scheduleReconnect();
      };
    } catch {
      this.connecting = false;
      if (!this.manuallyClosed) {
        this.scheduleReconnect();
      }
    }
  }

  reconnectNow(): void {
    this.clearRetryTimer();
    this.closeCurrentSocketSilently();
    this.connecting = false;
    this.retryCount = 0;
    void this.connect();
  }

  disconnect(): void {
    this.manuallyClosed = true;
    this.clearRetryTimer();
    this.closeCurrentSocketSilently();
    this.connecting = false;
    this.retryCount = 0;
    this.options.onStatusChange('offline', 0);
  }

  private closeCurrentSocketSilently(): void {
    const ws = this.socket;
    if (!ws) return;
    this.socket = null;
    ws.onopen = null;
    ws.onmessage = null;
    ws.onerror = null;
    ws.onclose = null;
    try {
      ws.close();
    } catch {
      // Ignore already-closed socket errors
    }
  }

  private scheduleReconnect(): void {
    this.clearRetryTimer();
    const delay = computeReconnectDelay(this.retryCount, this.options.randomFn);
    this.retryCount += 1;
    this.options.onStatusChange('reconnecting', this.retryCount);
    this.retryTimer = setTimeout(() => {
      void this.connect();
    }, delay);
  }

  private clearRetryTimer(): void {
    if (this.retryTimer !== null) {
      clearTimeout(this.retryTimer);
      this.retryTimer = null;
    }
  }
}
