import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  computeReconnectDelay,
  OpsWebSocketClient,
  WS_MAX_DELAY_MS
} from '../realtime/wsClient';

describe('OpsWebSocketClient & backoff', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('computes exponential backoff capped at 30s', () => {
    const noJitter = () => 0.5; // factor = 1.0
    expect(computeReconnectDelay(0, noJitter)).toBe(1000);
    expect(computeReconnectDelay(1, noJitter)).toBe(2000);
    expect(computeReconnectDelay(2, noJitter)).toBe(4000);
    expect(computeReconnectDelay(10, noJitter)).toBe(WS_MAX_DELAY_MS);
  });

  it('requests a fresh single-use ticket on initial connect and reconnect', async () => {
    vi.useFakeTimers();

    const sockets: Array<{
      url: string;
      onopen?: () => void;
      onclose?: () => void;
      close: () => void;
    }> = [];

    let ticketCounter = 0;
    const fetchTicket = vi.fn(async () => `ticket-${++ticketCounter}`);
    const onStatusChange = vi.fn();

    const client = new OpsWebSocketClient({
      onStatusChange,
      onEvent: vi.fn(),
      fetchTicket,
      randomFn: () => 0.5,
      createSocket: (url) => {
        const fakeWs = {
          url,
          readyState: 1,
          close: vi.fn()
        };
        sockets.push(fakeWs);
        return fakeWs as unknown as WebSocket;
      }
    });

    await client.connect();
    expect(fetchTicket).toHaveBeenCalledTimes(1);
    expect(sockets[0]?.url).toContain('ticket=ticket-1');

    sockets[0]?.onopen?.();
    expect(onStatusChange).toHaveBeenCalledWith('online', 0);

    // Simulate unexpected drop
    sockets[0]?.onclose?.();
    expect(onStatusChange).toHaveBeenCalledWith('reconnecting', 1);

    await vi.advanceTimersByTimeAsync(1000);
    expect(fetchTicket).toHaveBeenCalledTimes(2);
    expect(sockets[1]?.url).toContain('ticket=ticket-2');

    client.disconnect();
  });
});
