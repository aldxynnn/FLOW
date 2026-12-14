import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { GeofenceResponse } from '../api/types';
import { GeofenceManagerDrawer } from '../features/overview/GeofenceManagerDrawer';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

vi.mock('../api/geofences', async () => {
  const actual = await vi.importActual<typeof import('../api/geofences')>('../api/geofences');
  return {
    ...actual,
    toggleGeofence: vi.fn(),
    deleteGeofence: vi.fn()
  };
});

import * as geofenceApi from '../api/geofences';

function renderWithQuery(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } }
  });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

describe('PostGIS geofences management', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useOpsStore.getState().resetOpsState();
    useAuthStore.setState({
      accessToken: 'token',
      refreshToken: 'refresh',
      user: { username: 'demo_admin', role: 'ADMIN' }
    });
  });

  it('lists geofences, toggles active status, and enters map drawing mode', async () => {
    const hub: GeofenceResponse = {
      id: 1,
      name: 'Jakarta Logistics Hub',
      zoneType: 'HUB',
      active: true,
      polygon: [
        [106.855, -6.1],
        [106.95, -6.1],
        [106.95, -6.205],
        [106.855, -6.205],
        [106.855, -6.1]
      ],
      centerLat: -6.1525,
      centerLng: 106.9025,
      createdBy: 'demo_admin',
      createdAt: '2026-12-08T09:00:00Z',
      updatedAt: '2026-12-08T09:00:00Z'
    };

    useOpsStore.getState().setGeofences([hub]);
    useOpsStore.getState().setGeofenceEvents([
      {
        id: 10,
        geofenceId: 1,
        geofenceName: 'Jakarta Logistics Hub',
        zoneType: 'HUB',
        subjectId: 'TRIP-1',
        vehiclePlate: 'B 9200 FLW',
        tripCode: 'TRP-DEMO-001',
        eventType: 'EXIT',
        dwellSeconds: 185,
        latitude: -6.21,
        longitude: 106.96,
        occurredAt: '2026-12-08T10:03:05Z'
      }
    ]);
    useOpsStore.getState().setGeofenceDrawerOpen(true);

    vi.mocked(geofenceApi.toggleGeofence).mockResolvedValueOnce({ ...hub, active: false });

    renderWithQuery(<GeofenceManagerDrawer />);

    expect(screen.getAllByText('Jakarta Logistics Hub').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('Dwell: 185s')).toBeInTheDocument();

    fireEvent.click(screen.getByTitle('Disable geofence'));
    await waitFor(() => {
      expect(geofenceApi.toggleGeofence).toHaveBeenCalledWith(1, false);
      expect(useOpsStore.getState().geofences[0]?.active).toBe(false);
    });

    fireEvent.click(screen.getByRole('button', { name: /Draw New Polygon on Map/i }));
    expect(useOpsStore.getState().drawingGeofenceMode).toBe(true);
    expect(useOpsStore.getState().geofenceDrawerOpen).toBe(false);
  });
});
