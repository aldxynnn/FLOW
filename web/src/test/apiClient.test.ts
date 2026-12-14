import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest, resetRefreshFlightForTests } from '../api/client';
import { useAuthStore } from '../stores/authStore';

describe('API client single-flight JWT refresh', () => {
  beforeEach(() => {
    localStorage.clear();
    resetRefreshFlightForTests();
    useAuthStore.getState().setSession('expired-access', 'valid-refresh', {
      username: 'ops',
      role: 'FLEET_MANAGER'
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('deduplicates concurrent 401 refreshes into one /auth/refresh call', async () => {
    let refreshCalls = 0;

    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      const authHeader = new Headers(init?.headers).get('Authorization');

      if (url.endsWith('/auth/refresh')) {
        refreshCalls += 1;
        return new Response(
          JSON.stringify({
            accessToken: 'new-access',
            refreshToken: 'new-refresh',
            tokenType: 'Bearer',
            expiresIn: 900,
            role: 'FLEET_MANAGER',
            username: 'ops'
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      if (authHeader === 'Bearer expired-access') {
        return new Response(JSON.stringify({ message: 'Unauthorized' }), {
          status: 401,
          headers: { 'Content-Type': 'application/json' }
        });
      }

      return new Response(JSON.stringify({ ok: true, path: url }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' }
      });
    });

    vi.stubGlobal('fetch', fetchMock);

    const [r1, r2] = await Promise.all([
      apiRequest<{ ok: boolean }>('/trips'),
      apiRequest<{ ok: boolean }>('/vehicles')
    ]);

    expect(r1.ok).toBe(true);
    expect(r2.ok).toBe(true);
    expect(refreshCalls).toBe(1);
    expect(useAuthStore.getState().accessToken).toBe('new-access');
    expect(useAuthStore.getState().refreshToken).toBe('new-refresh');
  });

  it('clears session if refresh returns 401', async () => {
    const fetchMock = vi.fn(async () => {
      return new Response(JSON.stringify({ message: 'Unauthorized' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' }
      });
    });

    vi.stubGlobal('fetch', fetchMock);

    await expect(apiRequest('/trips')).rejects.toThrow();
    expect(useAuthStore.getState().accessToken).toBeNull();
    expect(useAuthStore.getState().user).toBeNull();
  });

  it('preserves session when refresh fails due to a transient network error', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      if (String(input).endsWith('/auth/refresh')) {
        throw new TypeError('Failed to fetch');
      }
      return new Response(JSON.stringify({ message: 'Unauthorized' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' }
      });
    });

    vi.stubGlobal('fetch', fetchMock);

    await expect(apiRequest('/trips')).rejects.toThrow();
    expect(useAuthStore.getState().accessToken).toBe('expired-access');
    expect(useAuthStore.getState().refreshToken).toBe('valid-refresh');
  });
});
