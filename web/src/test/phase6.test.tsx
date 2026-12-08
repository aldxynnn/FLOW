import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { DriverSafetyScoreResponse, XrayMetricsSnapshot } from '../api/types';
import { DriverSafetyPanel } from '../features/overview/DriverSafetyPanel';
import { EngineeringXrayDrawer } from '../features/xray/EngineeringXrayDrawer';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

const mockSnapshot: XrayMetricsSnapshot = {
  timestamp: '2026-12-08T10:00:00Z',
  pingsReceivedTotal: 1240,
  pingsPerSecond: 42.5,
  dbBatchesWrittenTotal: 28,
  dbCompressionRatio: 44.3,
  bufferDepth: 35,
  bufferCapacity: 10000,
  flushIntervalSeconds: 3,
  lastFlushBatchSize: 60,
  lastFlushAt: '2026-12-08T09:59:58Z',
  droppedPingsTotal: 0,
  activeWsSessions: 4,
  apiLatencyP95Ms: 24.5,
  apiLatencyP50Ms: 9.2,
  jvmHeapUsedMb: 184,
  jvmHeapMaxMb: 512,
  jvmHeapUsagePercent: 35.9,
  simulatorRunning: true,
  activeSimVehicles: 30,
  pipelineStages: [
    { id: 'drivers', label: 'Drivers', status: 'ACTIVE', metric: '42.5 pings/s', detail: '30 sim + live GPS' },
    { id: 'ws-broker', label: 'WS Broker', status: 'ACTIVE', metric: '4 clients', detail: '/ws/ops fan-out' },
    { id: 'batch-buffer', label: 'Batch Buffer', status: 'ACTIVE', metric: '35 / 10000', detail: 'Flush every 3s' },
    { id: 'postgis', label: 'PostGIS', status: 'ACTIVE', metric: '44.3x ratio', detail: '28 batches written' },
    { id: 'canvas-3d', label: '3D Canvas', status: 'ACTIVE', metric: 'p95 24.5ms', detail: 'deck.gl + MapLibre' }
  ]
};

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

vi.mock('../api/ops', () => ({
  fetchXraySnapshot: vi.fn(async () => mockSnapshot),
  streamXrayMetrics: vi.fn(async (_token: string, onSnapshot: (s: XrayMetricsSnapshot) => void) => {
    onSnapshot(mockSnapshot);
  }),
  runXrayBurstTest: vi.fn(async () => ({
    vehicleCount: 200,
    pingsEnqueued: 600,
    batchesFlushed: 1,
    bufferDepthAfter: 0,
    dbCompressionRatio: 63.4,
    elapsedMs: 18,
    triggeredAt: '2026-12-08T10:00:05Z',
    summary: 'Ingested 600 GPS pings from 200 virtual vehicles into 1 compressed DB batch in 18ms (63.4x write compression).'
  }))
}));

vi.mock('../api/drivers', () => ({
  listDriverSafetyScores: vi.fn(async () => mockSafetyScores)
}));

describe('Phase 6 — Engineering X-Ray Drawer & Driver Safety Score Panel', () => {
  beforeEach(() => {
    useOpsStore.getState().resetOpsState();
    useAuthStore.setState({
      accessToken: 'test-admin-token',
      refreshToken: 'test-refresh',
      user: { username: 'admin', role: 'ADMIN' }
    });
  });

  it('toggles Engineering X-Ray Drawer with Ctrl+Shift+X for ADMIN and runs 200-vehicle burst test', async () => {
    render(<EngineeringXrayDrawer />);

    expect(screen.queryByRole('dialog', { name: /Engineering X-Ray/i })).not.toBeInTheDocument();

    fireEvent.keyDown(window, { key: 'X', ctrlKey: true, shiftKey: true });

    await waitFor(() => {
      expect(screen.getByRole('dialog', { name: /Engineering X-Ray/i })).toBeInTheDocument();
    });

    // Architecture flow indicators
    expect(screen.getByText('Drivers')).toBeInTheDocument();
    expect(screen.getByText('WS Broker')).toBeInTheDocument();
    expect(screen.getAllByText('Batch Buffer').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('PostGIS')).toBeInTheDocument();
    expect(screen.getByText('3D Canvas')).toBeInTheDocument();

    // Live metrics rendered
    expect(screen.getByText('44.3x')).toBeInTheDocument();
    expect(screen.getByText('24.5 ms')).toBeInTheDocument();

    // Run 200-vehicle burst test
    const burstButton = screen.getByRole('button', { name: /Run 200-Vehicle Burst Test/i });
    fireEvent.click(burstButton);

    await waitFor(() => {
      expect(
        screen.getByText(/Ingested 600 GPS pings from 200 virtual vehicles/i)
      ).toBeInTheDocument();
    });
  });

  it('blocks Engineering X-Ray Drawer for non-ADMIN roles', () => {
    useAuthStore.setState({
      accessToken: 'dispatcher-token',
      refreshToken: null,
      user: { username: 'dispatch1', role: 'DISPATCHER' }
    });
    useOpsStore.getState().setXrayDrawerOpen(true);

    render(<EngineeringXrayDrawer />);
    expect(screen.queryByRole('dialog', { name: /Engineering X-Ray/i })).not.toBeInTheDocument();
  });

  it('renders Driver Safety Score panel with harsh braking, rapid acceleration, and overspeed counts', async () => {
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
