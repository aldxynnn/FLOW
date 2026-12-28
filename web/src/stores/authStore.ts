import { demoMode } from '../demo/mode';
import { create } from 'zustand';
import type { MeResponse } from '../api/types';

const ACCESS_TOKEN_KEY = 'flow_access_token';
const REFRESH_TOKEN_KEY = 'flow_refresh_token';
const USER_KEY = 'flow_user';

function readStoredUser(): MeResponse | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<MeResponse>;
    if (parsed.username && parsed.role) {
      return { username: parsed.username, role: parsed.role };
    }
    return null;
  } catch {
    return null;
  }
}

export interface AuthState {
  accessToken: string | null;
  refreshToken: string | null;
  user: MeResponse | null;
  setSession: (accessToken: string, refreshToken: string, user: MeResponse) => void;
  updateTokens: (accessToken: string, refreshToken: string, user?: MeResponse) => void;
  setUser: (user: MeResponse) => void;
  clearSession: () => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: demoMode ? null : localStorage.getItem(ACCESS_TOKEN_KEY),
  refreshToken: demoMode ? null : localStorage.getItem(REFRESH_TOKEN_KEY),
  user: demoMode ? { username: 'Demo dispatcher', role: 'DISPATCHER' } : readStoredUser(),

  setSession: (accessToken, refreshToken, user) => {
    localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
    localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
    localStorage.setItem(USER_KEY, JSON.stringify(user));
    set({ accessToken, refreshToken, user });
  },

  updateTokens: (accessToken, refreshToken, user) => {
    localStorage.setItem(ACCESS_TOKEN_KEY, accessToken);
    localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);
    if (user) {
      localStorage.setItem(USER_KEY, JSON.stringify(user));
    }
    set((state) => ({
      accessToken,
      refreshToken,
      user:
        user &&
        (state.user?.username !== user.username || state.user?.role !== user.role)
          ? user
          : state.user ?? user ?? null
    }));
  },

  setUser: (user) => {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
    set((state) => {
      if (state.user?.username === user.username && state.user?.role === user.role) {
        return state;
      }
      return { user };
    });
  },

  clearSession: () => {
    if (demoMode) { window.location.assign('/'); return; }
    localStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(REFRESH_TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    set({ accessToken: null, refreshToken: null, user: null });
  }
}));
