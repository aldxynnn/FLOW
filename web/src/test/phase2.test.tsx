import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  DriverBridgeSessionSnapshot,
  PairPhoneResponse,
  PodVerificationResponse
} from '../api/types';
import { DriverLivePage } from '../features/bridge/DriverLivePage';
import { PairPhoneModal } from '../features/bridge/PairPhoneModal';
import { PodVerificationBreakdownCard } from '../features/trips/PodVerificationBreakdownCard';
import { useOpsStore } from '../stores/opsStore';

vi.mock('../api/driverBridge', () => ({
  pairPhoneSession: vi.fn(),
  getLiveBridgeSession: vi.fn(),
  sendBridgeTelemetry: vi.fn(),
  sendBridgeTelemetryBatch: vi.fn(),
  disconnectBridgeSession: vi.fn(),
  submitBridgePod: vi.fn(),
  buildDriverBridgeWsUrl: vi.fn(() => 'ws://localhost:8080/ws/driver-bridge?token=test')
}));

import {
  getLiveBridgeSession,
  pairPhoneSession,
  sendBridgeTelemetry
} from '../api/driverBridge';

const sampleVerification: PodVerificationResponse = {
  id: 101,
  tripId: 7,
  podId: 12,
  bridgeSessionId: 'BRG-01-ABCDEF',
  recipientName: 'Budi Santoso',
  driverUsername: 'Live Phone #01',
  geoDistanceMeters: 42.3,
  geoLockStatus: 'PASS',
  geoLockThresholdMeters: 150,
  captureSource: 'PWA_CAMERA_BRIDGE',
  integrityPassed: true,
  integrityNotes: 'MIME (image/jpeg), size (240 KB), and camera metadata verified.',
  aiConfidence: 0.94,
  aiStatus: 'VERIFIED',
  extractedWaybill: 'FLW-WB-88291',
  aiSummary: 'Clear photo showing sealed parcel with legible waybill label.',
  auditProvider: 'GEMINI',
  photoContentType: 'image/jpeg',
  photoSizeBytes: 245760,
  latitude: -6.2087,
  longitude: 106.8456,
  auditedAt: '2026-04-10T10:15:00Z'
};

const samplePairResponse: PairPhoneResponse = {
  sessionId: 'BRG-01-ABCDEF',
  token: 'signed-token-payload.signature',
  pairingPath: '/driver-live/signed-token-payload.signature',
  driverLabel: 'Live Phone #01',
  vehiclePlate: 'B 9901 PWA',
  tripId: null,
  tripCode: null,
  destinationName: 'Jakarta Logistics Hub',
  destinationLat: -6.2088,
  destinationLng: 106.8456,
  status: 'WAITING',
  createdAt: '2026-04-10T10:00:00Z',
  expiresAt: '2026-04-10T10:30:00Z'
};

const sampleSessionSnapshot: DriverBridgeSessionSnapshot = {
  sessionId: 'BRG-01-ABCDEF',
  driverLabel: 'Live Phone #01',
  vehiclePlate: 'B 9901 PWA',
  tripId: null,
  tripCode: null,
  destinationName: 'Jakarta Logistics Hub',
  destinationLat: -6.2088,
  destinationLng: 106.8456,
  status: 'CONNECTED',
  connectedAt: '2026-04-10T10:01:00Z',
  lastPingAt: null,
  latitude: null,
  longitude: null,
  heading: null,
  speedKmh: null,
  accuracyMeters: null,
  pingCount: 0,
  expiresAt: '2026-04-10T10:30:00Z',
  latestPodVerification: null
};

describe('Phase 2 — Phone-as-a-Truck QR Bridge & 3-Layer Vision AI POD', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    window.localStorage.clear();
    useOpsStore.getState().resetOpsState();
  });

  it('renders 3-layer POD verification breakdown card with Geo-Lock, Integrity, and Vision AI', () => {
    render(<PodVerificationBreakdownCard verification={sampleVerification} />);

    expect(screen.getByText(/3-Layer Anti-Fraud POD Audit/i)).toBeInTheDocument();
    expect(screen.getByText('VERIFIED')).toBeInTheDocument();
    expect(screen.getByText('42.3 m')).toBeInTheDocument();
    expect(screen.getByText('PWA_CAMERA_BRIDGE')).toBeInTheDocument();
    expect(screen.getByText('FLW-WB-88291')).toBeInTheDocument();
    expect(screen.getByText('94%')).toBeInTheDocument();
    expect(screen.getByText(/Clear photo showing sealed parcel/i)).toBeInTheDocument();
  });

  it('flags OUT_OF_GEOFENCE and REJECTED status clearly in breakdown card', () => {
    render(
      <PodVerificationBreakdownCard
        verification={{
          ...sampleVerification,
          geoDistanceMeters: 312.5,
          geoLockStatus: 'OUT_OF_GEOFENCE',
          aiStatus: 'REJECTED',
          auditProvider: 'HEURISTIC',
          aiSummary: 'Rejected by quality check: photo is severely underexposed/dark.'
        }}
      />
    );

    expect(screen.getByText('OUT OF GEOFENCE')).toBeInTheDocument();
    expect(screen.getByText('REJECTED')).toBeInTheDocument();
    expect(screen.getByText('312.5 m')).toBeInTheDocument();
    expect(screen.getByText('Heuristic Vision')).toBeInTheDocument();
  });

  it('renders PairPhoneModal QR code and transitions status from Waiting to Streaming GPS', async () => {
    vi.mocked(pairPhoneSession).mockResolvedValue(samplePairResponse);

    render(<PairPhoneModal open={true} onClose={vi.fn()} />);

    await waitFor(() => {
      expect(screen.getByTestId('bridge-connection-status')).toHaveTextContent(
        'Waiting for phone...'
      );
    });

    // QR code SVG is rendered
    const dialog = screen.getByRole('dialog', { name: /Pair Your Phone Live/i });
    expect(dialog.querySelector('svg')).toBeTruthy();

    // Simulate incoming DRIVER_BRIDGE_TELEMETRY WebSocket update in opsStore
    act(() => {
      useOpsStore.getState().upsertBridgeSession({
        ...sampleSessionSnapshot,
        status: 'STREAMING',
        latitude: -6.2087,
        longitude: 106.8456,
        speedKmh: 38.4,
        heading: 145,
        pingCount: 5
      });
    });

    await waitFor(() => {
      expect(screen.getByTestId('bridge-connection-status')).toHaveTextContent(
        'Connected — Streaming GPS'
      );
    });
    expect(screen.getByText('38.4 km/h')).toBeInTheDocument();
  });

  it('renders DriverLivePage PWA with camera-only capture="environment" and offline retry queue', async () => {
    const user = userEvent.setup();
    vi.mocked(getLiveBridgeSession).mockResolvedValue(sampleSessionSnapshot);
    vi.mocked(sendBridgeTelemetry).mockRejectedValue(new Error('Network offline'));

    render(<DriverLivePage token="signed-token-payload.signature" />);

    await waitFor(() => {
      expect(screen.getByText('FLOW Driver Live')).toBeInTheDocument();
    });

    // Camera-only input must enforce capture="environment"
    const cameraInput = screen.getByTestId('pod-camera-input') as HTMLInputElement;
    expect(cameraInput.getAttribute('capture')).toBe('environment');
    expect(cameraInput.getAttribute('accept')).toBe('image/*');

    // Trigger a test ping that fails network -> queued in offline retry queue
    await user.click(screen.getByRole('button', { name: /Test Ping/i }));

    await waitFor(() => {
      expect(screen.getByTestId('offline-queue-banner')).toHaveTextContent(
        '1 GPS ping queued offline'
      );
    });
  });
});
