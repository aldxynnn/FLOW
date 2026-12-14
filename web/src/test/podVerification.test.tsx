import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { PodVerificationResponse } from '../api/types';
import { PodVerificationBreakdownCard } from '../features/trips/PodVerificationBreakdownCard';

const sampleVerification: PodVerificationResponse = {
  id: 101,
  tripId: 7,
  podId: 12,
  recipientName: 'Budi Santoso',
  driverUsername: 'demo_driver',
  captureSource: 'ANDROID_CAMERA',
  integrityPassed: true,
  integrityNotes: 'MIME (image/jpeg), magic-byte signature, and size (240 KB) verified.',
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
  it('renders verified integrity and vision audit details', () => {
    render(<PodVerificationBreakdownCard verification={sampleVerification} />);

    expect(screen.getByText(/POD Verification Audit/i)).toBeInTheDocument();
    expect(screen.getByText('VERIFIED')).toBeInTheDocument();
    expect(screen.getByText('PASS')).toBeInTheDocument();
    expect(screen.getByText('ANDROID_CAMERA')).toBeInTheDocument();
    expect(screen.getByText('FLW-WB-88291')).toBeInTheDocument();
    expect(screen.getByText('94%')).toBeInTheDocument();
    expect(screen.getByText(/Clear photo showing sealed parcel/i)).toBeInTheDocument();
  });

  it('flags integrity failures and REJECTED verdicts clearly', () => {
    render(
      <PodVerificationBreakdownCard
        verification={{
          ...sampleVerification,
          integrityPassed: false,
          integrityNotes: 'Image signature mismatch for image/jpeg',
          aiStatus: 'REJECTED',
          auditProvider: 'HEURISTIC',
          aiSummary: 'Rejected by quality check: photo is severely underexposed/dark.'
        }}
      />
    );

    expect(screen.getByText('FLAGGED')).toBeInTheDocument();
    expect(screen.getByText('REJECTED')).toBeInTheDocument();
    expect(screen.getByText('Heuristic Quality')).toBeInTheDocument();
    expect(screen.getByText(/signature mismatch/i)).toBeInTheDocument();
  });
});
