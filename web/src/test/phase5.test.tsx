import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuditLogsPage } from '../features/audit/AuditLogsPage';
import { TimeMachineScrubber } from '../features/overview/TimeMachineScrubber';
import { useAuthStore } from '../stores/authStore';
import type { FleetReplayResponse } from '../api/types';

vi.mock('../api/audit', () => ({
  listAuditLogs: vi.fn().mockResolvedValue({
    items: [
      {
        id: 11,
        actorUsername: 'admin',
        actorRole: 'ADMIN',
        action: 'HAZARD_REROUTE',
        entityType: 'SIMULATOR',
        entityId: 'HZ-9001',
        details: 'Rerouted 4 trips around Cikampek flood',
        ipAddress: '127.0.0.1',
        createdAt: '2026-12-08T10:00:00Z',
        prevHash: '0'.repeat(64),
        entryHash: 'a1b2c3d4e5f6'.padEnd(64, '0'),
        criticalEvent: true
      }
    ],
    page: 0,
    size: 25,
    totalElements: 1,
    totalPages: 1
  }),
  verifyAuditChain: vi.fn()
}));

import { verifyAuditChain } from '../api/audit';

function renderWithQuery(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } }
  });
  return render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
}

const sampleReplay: FleetReplayResponse = {
  from: '2026-12-08T10:00:00Z',
  to: '2026-12-08T10:15:00Z',
  bucketIntervalSeconds: 300,
  totalBuckets: 3,
  totalVehiclesTracked: 24,
  totalAnomalies: 1,
  anomalies: [
    {
      id: 'HZ-1',
      bucketIndex: 1,
      timestamp: '2026-12-08T10:05:00Z',
      type: 'HAZARD_REROUTE',
      severity: 'CRITICAL',
      label: 'FLOOD: Cikampek KM 48 (4 rerouted)',
      vehicleId: 'SIM-01',
      latitude: -6.318,
      longitude: 107.145
    }
  ],
  buckets: [
    {
      bucketIndex: 0,
      timestamp: '2026-12-08T10:00:00Z',
      vehicles: [],
      hazards: [],
      anomalies: [],
      metrics: {
        activeVehicles: 24,
        averageSpeedKmh: 62.5,
        coldChainCount: 8,
        averageCargoTempCelsius: 4.2,
        anomalyCount: 0
      }
    },
    {
      bucketIndex: 1,
      timestamp: '2026-12-08T10:05:00Z',
      vehicles: [],
      hazards: [],
      anomalies: [
        {
          id: 'HZ-1',
          bucketIndex: 1,
          timestamp: '2026-12-08T10:05:00Z',
          type: 'HAZARD_REROUTE',
          severity: 'CRITICAL',
          label: 'FLOOD: Cikampek KM 48 (4 rerouted)',
          vehicleId: 'SIM-01',
          latitude: -6.318,
          longitude: 107.145
        }
      ],
      metrics: {
        activeVehicles: 24,
        averageSpeedKmh: 58.1,
        coldChainCount: 8,
        averageCargoTempCelsius: 4.5,
        anomalyCount: 1
      }
    },
    {
      bucketIndex: 2,
      timestamp: '2026-12-08T10:10:00Z',
      vehicles: [],
      hazards: [],
      anomalies: [],
      metrics: {
        activeVehicles: 24,
        averageSpeedKmh: 65.0,
        coldChainCount: 8,
        averageCargoTempCelsius: 4.3,
        anomalyCount: 0
      }
    }
  ]
};

describe('Phase 5 — SHA-256 Audit Ledger & Global Fleet Time Machine', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.setState({
      user: { username: 'admin', role: 'ADMIN' },
      accessToken: 'token',
      refreshToken: 'refresh'
    });
  });

  it('verifies SHA-256 audit chain and renders verified badge', async () => {
    vi.mocked(verifyAuditChain).mockResolvedValueOnce({
      valid: true,
      totalRecordsChecked: 42,
      verifiedAt: '2026-12-08T10:12:00Z',
      firstBrokenRecordId: null,
      latestEntryHash: 'abcdef1234567890'.padEnd(64, '9'),
      failureReason: null
    });

    renderWithQuery(<AuditLogsPage />);

    const verifyButton = await screen.findByRole('button', {
      name: /verify ledger integrity/i
    });
    fireEvent.click(verifyButton);

    await waitFor(() => {
      expect(screen.getByTestId('audit-chain-verification-badge')).toHaveTextContent(
        /Cryptographic Chain Verified/i
      );
    });
    expect(screen.getByTestId('audit-chain-verification-badge')).toHaveTextContent('42 records checked');
    expect(screen.getByTestId('audit-chain-verification-badge')).toHaveTextContent('HEAD abcdef123456');
  });

  it('renders integrity breach alert when tampering is detected', async () => {
    vi.mocked(verifyAuditChain).mockResolvedValueOnce({
      valid: false,
      totalRecordsChecked: 15,
      verifiedAt: '2026-12-08T10:15:00Z',
      firstBrokenRecordId: 11,
      latestEntryHash: null,
      failureReason: 'Payload digest mismatch at audit record #11'
    });

    renderWithQuery(<AuditLogsPage />);

    fireEvent.click(
      await screen.findByRole('button', { name: /verify ledger integrity/i })
    );

    await waitFor(() => {
      expect(screen.getByTestId('audit-chain-verification-badge')).toHaveTextContent(
        /Integrity Breach Detected at Record #11/i
      );
    });
  });

  it('scrubs timeline, toggles playback speed, and jumps to anomaly ticks', () => {
    const onModeChange = vi.fn();
    const onBucketIndexChange = vi.fn();
    const onPlayingChange = vi.fn();
    const onSpeedChange = vi.fn();
    const onSelectAnomaly = vi.fn();

    render(
      <TimeMachineScrubber
        mode="REPLAY"
        onModeChange={onModeChange}
        windowMinutes={15}
        onWindowMinutesChange={vi.fn()}
        replayData={sampleReplay}
        loading={false}
        error={null}
        bucketIndex={0}
        onBucketIndexChange={onBucketIndexChange}
        playing={false}
        onPlayingChange={onPlayingChange}
        speed={1}
        onSpeedChange={onSpeedChange}
        onRefresh={vi.fn()}
        onSelectAnomaly={onSelectAnomaly}
      />
    );

    // Speed control 16x
    fireEvent.click(screen.getByRole('button', { name: '16x' }));
    expect(onSpeedChange).toHaveBeenCalledWith(16);

    // Scrub slider to frame 2
    const slider = screen.getByLabelText(/Time-Machine timeline scrubber/i);
    fireEvent.change(slider, { target: { value: '2' } });
    expect(onBucketIndexChange).toHaveBeenCalledWith(2);

    // Click anomaly tick jumps to bucket 1 and focuses map
    const tick = screen.getByTitle(/HAZARD_REROUTE: FLOOD: Cikampek KM 48/i);
    fireEvent.click(tick);
    expect(onBucketIndexChange).toHaveBeenCalledWith(1);
    expect(onSelectAnomaly).toHaveBeenCalledWith(sampleReplay.anomalies[0]);

    // Switch back to LIVE
    fireEvent.click(screen.getByRole('button', { name: /LIVE/i }));
    expect(onModeChange).toHaveBeenCalledWith('LIVE');
  });
});
