import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { DriverSafetyScoreResponse } from '../api/types';
import { DriverSafetyPanel } from '../features/overview/DriverSafetyPanel';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

const mockSafetyScores: DriverSafetyScoreResponse[] = [
  {
    driverUsername: 'driver1',
    safetyScore: 92,
    rating: 'EXCELLENT',
    harshBrakingCount: 1,
    rapidAccelerationCount: 1,
    overspeedCount: 0,
    totalTelemetryPings: 140,
    lastEventAt: '2026-12-08T09:55:00Z',
    updatedAt: '2026-12-08T09:59:00Z'
  },
  {
    driverUsername: 'driver2',
    safetyScore: 68,
    rating: 'CAUTION',
    harshBrakingCount: 4,
    rapidAccelerationCount: 2,
    overspeedCount: 2,
    totalTelemetryPings: 95,
    lastEventAt: '2026-12-08T09:50:00Z',
    updatedAt: '2026-12-08T09:58:00Z'
  }
];

vi.mock('../api/drivers', () => ({
  listDriverSafetyScores: vi.fn(async () => mockSafetyScores)
}));

describe('Driver safety telemetry panel', () => {
  beforeEach(() => {
    useOpsStore.getState().resetOpsState();
    useAuthStore.setState({
      accessToken: 'test-admin-token',
      refreshToken: 'test-refresh',
      user: { username: 'admin', role: 'ADMIN' }
    });
  });

  it('renders safety scores with harsh braking, rapid acceleration, and overspeed counts', async () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } }
    });

    render(
      <QueryClientProvider client={queryClient}>
        <DriverSafetyPanel />
      </QueryClientProvider>
    );

    await waitFor(() => {
      expect(screen.getByText('driver1')).toBeInTheDocument();
      expect(screen.getByText('driver2')).toBeInTheDocument();
    });

    expect(screen.getByText('92')).toBeInTheDocument();
    expect(screen.getByText('68')).toBeInTheDocument();
    expect(screen.getByText('EXCELLENT')).toBeInTheDocument();
    expect(screen.getByText('CAUTION')).toBeInTheDocument();
  });
});
