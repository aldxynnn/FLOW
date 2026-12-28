import { demoMode } from '../demo/mode';
import type { ApiError, FieldValidationError, LoginResponse } from './types';
import { useAuthStore } from '../stores/authStore';

function defaultApiBaseUrl() {
  if (import.meta.env.DEV) return 'http://localhost:8080/api';
  if (window.location.hostname === 'flow-fleet-operations.vercel.app') {
    return 'https://flow-production-6d55181e.up.railway.app/api';
  }
  return '/api';
}

export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || defaultApiBaseUrl()).replace(
  /\/+$/,
  ''
);

export class ApiClientError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: FieldValidationError[] | null;

  constructor(
    status: number,
    code: string,
    message: string,
    fieldErrors: FieldValidationError[] | null = null
  ) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }
}

let inFlightRefresh: Promise<boolean> | null = null;

export function resetRefreshFlightForTests(): void {
  inFlightRefresh = null;
}

export async function refreshAccessToken(): Promise<boolean> {
  if (inFlightRefresh) {
    return inFlightRefresh;
  }

  inFlightRefresh = (async () => {
    const { refreshToken, updateTokens, clearSession } = useAuthStore.getState();
    if (!refreshToken) {
      clearSession();
      return false;
    }

    try {
      const response = await fetch(`${API_BASE_URL}/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken })
      });

      if (!response.ok) {
        if (response.status === 400 || response.status === 401 || response.status === 403) {
          clearSession();
        }
        return false;
      }

      const data = (await response.json()) as LoginResponse;
      if (!data.accessToken || !data.refreshToken) {
        return false;
      }

      updateTokens(data.accessToken, data.refreshToken, {
        username: data.username,
        role: data.role
      });
      return true;
    } catch {
      // Transient network error (offline / server waking): preserve stored session tokens.
      return false;
    } finally {
      inFlightRefresh = null;
    }
  })();

  return inFlightRefresh;
}

interface RequestOptions extends RequestInit {
  skipAuthRefresh?: boolean;
}

async function performAuthorizedFetch(
  path: string,
  options: RequestOptions = {}
): Promise<Response> {
  const { skipAuthRefresh = false, headers: customHeaders, ...fetchOptions } = options;
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;

  if (demoMode) {
    const { demoRequest } = await import('../demo/fixture');
    return demoRequest(normalizedPath, options);
  }

  const execute = async (): Promise<Response> => {
    const token = useAuthStore.getState().accessToken;
    const headers = new Headers(customHeaders);
    if (!headers.has('Content-Type') && !(fetchOptions.body instanceof FormData)) {
      headers.set('Content-Type', 'application/json');
    }
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
    }
    try {
      return await fetch(`${API_BASE_URL}${normalizedPath}`, { ...fetchOptions, headers });
    } catch (error) {
      if (!(error instanceof TypeError) || fetchOptions.signal?.aborted) throw error;
      throw new ApiClientError(
        0,
        'NETWORK',
        'Couldn’t connect to Flow. Check your connection and try again.'
      );
    }
  };

  let response = await execute();

  const isAuthEndpoint =
    normalizedPath.startsWith('/auth/login') || normalizedPath.startsWith('/auth/refresh');

  if (response.status === 401 && !skipAuthRefresh && !isAuthEndpoint) {
    const refreshed = await refreshAccessToken();
    if (refreshed) {
      response = await execute();
    }
  }

  return response;
}

async function parseErrorResponse(response: Response): Promise<ApiClientError> {
  let parsed: Partial<ApiError> | null = null;
  try {
    parsed = (await response.json()) as Partial<ApiError>;
  } catch {
    parsed = null;
  }

  const message =
    response.status >= 500
      ? 'Flow is temporarily unavailable. Please try again in a moment.'
      : response.status === 429
        ? 'Too many requests. Please wait a moment and try again.'
        : parsed?.message || 'Couldn’t complete this request. Check your details and try again.';

  return new ApiClientError(
    response.status,
    parsed?.code || `HTTP_${response.status}`,
    message,
    parsed?.fieldErrors ?? null
  );
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const response = await performAuthorizedFetch(path, options);

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }
  try {
    return JSON.parse(text) as T;
  } catch {
    throw new ApiClientError(
      502,
      'INVALID_RESPONSE',
      'Flow is temporarily unavailable. Please try again in a moment.'
    );
  }
}

export async function apiFetchBlob(path: string, options: RequestOptions = {}): Promise<Blob> {
  const response = await performAuthorizedFetch(path, {
    ...options,
    headers: {
      ...(options.headers || {})
    }
  });

  if (!response.ok) {
    throw await parseErrorResponse(response);
  }

  return response.blob();
}
