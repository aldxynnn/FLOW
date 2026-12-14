import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { useOpsWebSocket } from '../realtime/useOpsWebSocket';
import { useAuthStore } from '../stores/authStore';

vi.mock('../api/auth', () => ({
  issueWsTicket: vi.fn().mockResolvedValue({ ticket: 'mock-ticket-1', expiresIn: 30 })
}));

class FakeWebSocket {
  static instances: FakeWebSocket[] = [];
  static readonly OPEN = 1;
  static readonly CLOSED = 3;

  readonly url: string;
  readyState = FakeWebSocket.OPEN;
  onopen: (() => void) | null = null;
  onmessage: ((ev: MessageEvent) => void) | null = null;
  onerror: (() => void) | null = null;
  onclose: (() => void) | null = null;
  closeCalls = 0;

  constructor(url: string) {
    this.url = url;
    FakeWebSocket.instances.push(this);
  }

  close() {
    this.closeCalls += 1;
    this.readyState = FakeWebSocket.CLOSED;
    if (this.onclose) {
      this.onclose();
    }
  }
}

function Harness() {
  useOpsWebSocket();
  return null;
}

describe('useOpsWebSocket connection stability', () => {
  const originalWebSocket = globalThis.WebSocket;

  beforeEach(() => {
    FakeWebSocket.instances = [];
    vi.stubGlobal('WebSocket', FakeWebSocket);
    useAuthStore.getState().clearSession();
  });

  afterEach(() => {
    vi.stubGlobal('WebSocket', originalWebSocket);
    useAuthStore.getState().clearSession();
  });

  it('keeps a single WebSocket connection when setUser receives an identical user payload', async () => {
    const queryClient = new QueryClient();
    useAuthStore.getState().setSession('acc-1', 'ref-1', {
      username: 'demo_admin',
      role: 'ADMIN'
    });

    const view = render(
      <QueryClientProvider client={queryClient}>
        <Harness />
      </QueryClientProvider>
    );

    await act(async () => {
      await Promise.resolve();
    });
    expect(FakeWebSocket.instances).toHaveLength(1);

    // Simulate App.tsx getMe() resolving with a fresh object reference for the same user
    await act(async () => {
      useAuthStore.getState().setUser({ username: 'demo_admin', role: 'ADMIN' });
      await Promise.resolve();
    });

    expect(FakeWebSocket.instances).toHaveLength(1);
    expect(FakeWebSocket.instances[0]?.closeCalls).toBe(0);

    view.unmount();
    expect(FakeWebSocket.instances[0]?.closeCalls).toBe(1);
  });
});
