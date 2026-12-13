import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuditLogsPage } from '../features/audit/AuditLogsPage';
import { useAuthStore } from '../stores/authStore';

vi.mock('../api/audit', () => ({
  listAuditLogs: vi.fn().mockResolvedValue({
    items: [
      {
        id: 11,
        actorUsername: 'admin',
        actorRole: 'ADMIN',
        action: 'TRIP_ASSIGNED',
        entityType: 'TRIP',
        entityId: '1',
        details: 'Assigned TRP-DEMO-001 to demo_driver',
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

describe('SHA-256 audit ledger verification', () => {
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
    expect(screen.getByTestId('audit-chain-verification-badge')).toHaveTextContent(
      '42 records checked'
    );
    expect(screen.getByTestId('audit-chain-verification-badge')).toHaveTextContent(
      'HEAD abcdef123456'
    );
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
});
