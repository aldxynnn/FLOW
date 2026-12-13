import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { PodVerificationResponse } from '../api/types';
import { PodVerificationBreakdownCard } from '../features/trips/PodVerificationBreakdownCard';

const sampleVerification: PodVerificationResponse = {
  id: 101,
  tripId: 7,
  podId: 12,
  bridgeSessionId: null,
  recipientName: 'Budi Santoso',
  driverUsername: 'demo_driver',
  geoDistanceMeters: 42.3,
  geoLockStatus: 'PASS',
  geoLockThresholdMeters: 150,
  captureSource: 'ANDROID_CAMERA',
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
  auditedAt: '2026-12-08T10:15:00Z'
};

describe('POD verification breakdown', () => {
  it('renders verified geo-lock, integrity, and quality audit details', () => {
    render(<PodVerificationBreakdownCard verification={sampleVerification} />);

    expect(screen.getByText(/3-Layer Anti-Fraud POD Audit/i)).toBeInTheDocument();
    expect(screen.getByText('VERIFIED')).toBeInTheDocument();
    expect(screen.getByText('42.3 m')).toBeInTheDocument();
    expect(screen.getByText('ANDROID_CAMERA')).toBeInTheDocument();
    expect(screen.getByText('FLW-WB-88291')).toBeInTheDocument();
    expect(screen.getByText('94%')).toBeInTheDocument();
    expect(screen.getByText(/Clear photo showing sealed parcel/i)).toBeInTheDocument();
  });

  it('flags OUT_OF_GEOFENCE and REJECTED verdicts clearly', () => {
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
});
