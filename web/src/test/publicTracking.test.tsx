import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiClientError } from '../api/client';
import * as opsApi from '../api/ops';
import { PublicTrackingPage } from '../features/tracking/PublicTrackingPage';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

function renderWithQuery(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } }
  });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

afterEach(() => {
  vi.restoreAllMocks();
  useOpsStore.getState().resetOpsState();
  useAuthStore.getState().clearSession();
});

describe('Public shipment tracking', () => {
  it('renders sanitized public shipment tracking without login', async () => {
    vi.spyOn(opsApi, 'fetchPublicTracking').mockResolvedValue({
      tripCode: 'TRP-DEMO-001',
      origin: 'Tanjung Priok Hub',
      destination: 'Cikarang Industrial Park',
      status: 'IN_PROGRESS',
      etaMinutes: 35,
      progressPercent: 62,
      startedAt: '2026-12-08T08:00:00Z',
      completedAt: null,
      latitude: -6.2475,
      longitude: 106.8768,
      lastLocationAt: '2026-12-08T08:30:00Z',
      routeCoordinates: [
        [106.8805, -6.1045],
        [106.8768, -6.2475]
      ],
      timeline: [
        {
          step: 'DISPATCHED',
          label: 'Shipment Dispatched',
          status: 'COMPLETED',
          timestamp: '2026-12-08T08:00:00Z'
        },
        {
          step: 'IN_TRANSIT',
          label: 'In Transit to Cikarang Industrial Park',
          status: 'CURRENT',
          timestamp: '2026-12-08T08:30:00Z'
        }
      ],
      pod: null,
      expiresAt: '2026-12-15T08:00:00Z'
    });

    renderWithQuery(<PublicTrackingPage token="valid.signedtoken" />);

    await waitFor(() => {
      expect(screen.getByText('TRP-DEMO-001')).toBeInTheDocument();
    });
    expect(screen.getByText(/35 min/i)).toBeInTheDocument();
    expect(screen.getByText('62%')).toBeInTheDocument();
    expect(screen.getByText('Verified Read-Only Link')).toBeInTheDocument();
  });

  it('displays clear expired message on 410 Gone public tracking link', async () => {
    vi.spyOn(opsApi, 'fetchPublicTracking').mockRejectedValue(
      new ApiClientError(410, 'TRACKING_LINK_EXPIRED', 'This tracking link has expired')
    );

    renderWithQuery(<PublicTrackingPage token="expired.token" />);

    await waitFor(() => {
      expect(screen.getByText('Tracking Link Expired')).toBeInTheDocument();
    });
  });
});
