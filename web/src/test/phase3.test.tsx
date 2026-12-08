import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ColdChainAlertEvent, GeofenceResponse } from '../api/types';
import { ColdChainAlertsPanel } from '../features/overview/ColdChainAlertsPanel';
import { GeofenceManagerDrawer } from '../features/overview/GeofenceManagerDrawer';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

vi.mock('../api/ops', async () => {
  const actual = await vi.importActual<typeof import('../api/ops')>('../api/ops');
  return {
    ...actual,
    triggerThermalSpike: vi.fn(),
    triggerDoorBreach: vi.fn(),
    acknowledgeColdChainAlert: vi.fn()
  };
});

vi.mock('../api/geofences', async () => {
  const actual = await vi.importActual<typeof import('../api/geofences')>('../api/geofences');
  return {
    ...actual,
    toggleGeofence: vi.fn(),
    deleteGeofence: vi.fn()
  };
});

import * as geofenceApi from '../api/geofences';
import * as opsApi from '../api/ops';

function renderWithQuery(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } }
  });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

describe('Phase 3 — PostGIS Geofencing & Cold-Chain Anti-Theft UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useOpsStore.getState().resetOpsState();
    useAuthStore.setState({
      accessToken: 'token',
      refreshToken: 'refresh',
      user: { username: 'demo_admin', role: 'ADMIN' }
    });
  });

  it('renders thermal excursion + theft risk alerts, focuses truck on click, and triggers chaos', async () => {
    const sampleThermal: ColdChainAlertEvent = {
      id: 'CC-1001',
      type: 'THERMAL_EXCURSION',
      severity: 'CRITICAL',
      subjectId: 'SIM-01',
      vehiclePlate: 'B 9200 FLW',
      tripCode: 'SIM-TRP-001',
      latitude: -6.34,
      longitude: 107.28,
      cargoTempCelsius: 11.4,
      doorOpen: false,
      fuelPercent: 78,
      timeToSpoilageMinutes: 35,
      recommendedColdStorage: {
        geofenceId: 2,
        name: 'Cikarang Cold Storage',
        zoneType: 'COLD_STORAGE',
        distanceKm: 14.2,
        centerLat: -6.315,
        centerLng: 107.16
      },
      message: 'B 9200 FLW cargo temperature exceeded 8.0°C threshold (11.4°C).',
      acknowledged: false,
      occurredAt: '2026-12-08T10:20:00Z'
    };

    const sampleTheft: ColdChainAlertEvent = {
      id: 'SEC-2002',
      type: 'CARGO_THEFT_RISK',
      severity: 'CRITICAL',
      subjectId: 'SIM-02',
      vehiclePlate: 'B 9201 FLW',
      tripCode: 'SIM-TRP-002',
      latitude: -6.51,
      longitude: 107.42,
      cargoTempCelsius: null,
      doorOpen: true,
      fuelPercent: 64,
      timeToSpoilageMinutes: null,
      recommendedColdStorage: null,
      message: 'CRITICAL: Cargo door opened on B 9201 FLW outside all authorized warehouse/hub geofences.',
      acknowledged: false,
      occurredAt: '2026-12-08T10:21:00Z'
    };

    useOpsStore.getState().setColdChainAlerts([sampleThermal]);
    vi.mocked(opsApi.triggerDoorBreach).mockResolvedValueOnce(sampleTheft);

    renderWithQuery(<ColdChainAlertsPanel />);

    expect(screen.getByText('THERMAL EXCURSION')).toBeInTheDocument();
    expect(screen.getByText(/Spoilage ETA: 35 min/i)).toBeInTheDocument();
    expect(screen.getByText('Cikarang Cold Storage')).toBeInTheDocument();

    // One-click Focus Truck pans map and selects SIM-01
    fireEvent.click(screen.getByRole('button', { name: /Focus Truck/i }));
    expect(useOpsStore.getState().selectedSimVehicleId).toBe('SIM-01');
    expect(useOpsStore.getState().mapFocusTarget?.latitude).toBe(-6.34);

    // Trigger Door Breach chaos button
    fireEvent.click(screen.getByRole('button', { name: /Simulate Door Breach/i }));
    await waitFor(() => {
      expect(opsApi.triggerDoorBreach).toHaveBeenCalledTimes(1);
      expect(screen.getByText('CARGO THEFT RISK')).toBeInTheDocument();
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
        subjectId: 'SIM-01',
        vehiclePlate: 'B 9200 FLW',
        tripCode: 'SIM-TRP-001',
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
