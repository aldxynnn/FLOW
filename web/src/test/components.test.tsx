import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { describe, expect, it, vi } from 'vitest';
import { ConnectionBadge } from '../components/common/ConnectionBadge';
import { GpsSignalBadge } from '../components/common/GpsSignalBadge';
import { IssueAlertBanner } from '../components/common/IssueAlertBanner';
import { LoginPage } from '../features/auth/LoginPage';
import { TripPodCard } from '../features/trips/TripPodCard';
import * as tripsApi from '../api/trips';

describe('Core UI components', () => {
  it('renders ConnectionBadge states and triggers reconnect', async () => {
    const onReconnect = vi.fn();
    render(
      <ConnectionBadge status="reconnecting" retryCount={2} onReconnect={onReconnect} />
    );

    expect(screen.getByText('Reconnecting (#2)')).toBeInTheDocument();
    await userEvent.click(screen.getByTitle('Reconnect to live updates'));
    expect(onReconnect).toHaveBeenCalledTimes(1);
  });

  it('renders stale GPS warning when lastLocationAt > 2 minutes', () => {
    const now = Date.parse('2026-12-02T10:05:00Z');
    render(
      <GpsSignalBadge
        trip={{
          status: 'IN_PROGRESS',
          latitude: -6.2,
          longitude: 106.8,
          lastLocationAt: '2026-12-02T10:01:00Z'
        }}
        nowMs={now}
      />
    );

    const badge = screen.getByTestId('gps-signal-badge');
    expect(badge).toHaveAttribute('data-signal-state', 'stale');
    expect(badge).toHaveTextContent('Stale GPS (4m ago)');
  });

  it('handles IssueAlertBanner inspect and dismiss actions', async () => {
    const onInspect = vi.fn();
    const onDismiss = vi.fn();
    render(
      <IssueAlertBanner
        alerts={[
          {
            id: 77,
            tripId: 12,
            tripCode: 'TRP-0012',
            driverUsername: 'driver1',
            category: 'VEHICLE_BREAKDOWN',
            severity: 'CRITICAL',
            status: 'OPEN',
            description: 'Flat tire on toll road',
            latitude: null,
            longitude: null,
            reportedBy: 'driver1',
            reportedAt: '2026-12-02T10:00:00Z',
            resolutionNote: null,
            resolvedBy: null,
            resolvedAt: null
          }
        ]}
        onInspect={onInspect}
        onDismiss={onDismiss}
      />
    );

    await userEvent.click(screen.getByText('Inspect Trip'));
    expect(onInspect).toHaveBeenCalledWith(12);

    await userEvent.click(screen.getByLabelText('Dismiss alert'));
    expect(onDismiss).toHaveBeenCalledWith(77);
  });

  it('revokes POD photo object URL on unmount to prevent memory leaks', async () => {
    const origCreate = URL.createObjectURL;
    const origRevoke = URL.revokeObjectURL;
    const createMock = vi.fn().mockReturnValue('blob:mock-pod-url');
    const revokeMock = vi.fn();
    URL.createObjectURL = createMock;
    URL.revokeObjectURL = revokeMock;

    try {
      vi.spyOn(tripsApi, 'getTripPod').mockResolvedValue({
        id: 1,
        tripId: 42,
        driverUsername: 'driver1',
        recipientName: 'Budi',
        notes: 'Left at gate',
        hasPhoto: true,
        photoUrl: '/api/trips/42/pod/photo',
        photoContentType: 'image/jpeg',
        photoSizeBytes: 1024,
        latitude: -6.2,
        longitude: 106.8,
        submittedBy: 'driver1',
        submittedAt: '2026-12-02T10:00:00Z'
      });
      vi.spyOn(tripsApi, 'getTripPodPhotoBlob').mockResolvedValue(
        new Blob(['img'], { type: 'image/jpeg' })
      );

      const queryClient = new QueryClient({
        defaultOptions: { queries: { retry: false } }
      });

      const { unmount } = render(
        <QueryClientProvider client={queryClient}>
          <TripPodCard tripId={42} />
        </QueryClientProvider>
      );

      await waitFor(() => {
        expect(createMock).toHaveBeenCalledTimes(1);
        expect(screen.getByAltText('Proof of delivery for trip #42')).toHaveAttribute(
          'src',
          'blob:mock-pod-url'
        );
      });

      unmount();
      expect(revokeMock).toHaveBeenCalledWith('blob:mock-pod-url');
    } finally {
      URL.createObjectURL = origCreate;
      URL.revokeObjectURL = origRevoke;
      vi.restoreAllMocks();
    }
  });

  it('hides Demo access buttons by default when VITE_DEMO_MODE is not enabled', () => {
    vi.stubEnv('VITE_DEMO_MODE', '');
    try {
      render(<LoginPage />);
      expect(screen.queryByRole('button', { name: /Dispatcher/i })).not.toBeInTheDocument();
      expect(screen.queryByRole('button', { name: /Admin/i })).not.toBeInTheDocument();
    } finally {
      vi.unstubAllEnvs();
    }
  });

  it('keeps the isolated demo available when hosted demo shortcuts lack a password', () => {
    vi.stubEnv('VITE_DEMO_MODE', 'true');
    vi.stubEnv('VITE_DEMO_PASSWORD', '');
    try {
      render(<LoginPage />);
      expect(screen.queryByText('Demo access')).not.toBeInTheDocument();
      expect(screen.getByRole('link', { name: /Try the demo/i })).toHaveAttribute('href', '/demo');
    } finally {
      vi.unstubAllEnvs();
    }
  });

  it('fills demo dispatcher and admin credentials via Demo access when VITE_DEMO_MODE=true', async () => {
    vi.stubEnv('VITE_DEMO_MODE', 'true');
    vi.stubEnv('VITE_DEMO_PASSWORD', 'test-fixture-only');
    try {
      render(<LoginPage />);

      const usernameInput = screen.getByLabelText('Username') as HTMLInputElement;
      const passwordInput = screen.getByLabelText('Password') as HTMLInputElement;

      await userEvent.click(screen.getByRole('button', { name: /Dispatcher/i }));
      expect(usernameInput.value).toBe('demo_dispatcher');
      expect(passwordInput.value).toBe('test-fixture-only');

      await userEvent.click(screen.getByRole('button', { name: /Admin/i }));
      expect(usernameInput.value).toBe('demo_admin');
      expect(passwordInput.value).toBe('test-fixture-only');

      expect(passwordInput.type).toBe('password');
      await userEvent.click(screen.getByRole('button', { name: 'Show password' }));
      expect(passwordInput.type).toBe('text');
      await userEvent.click(screen.getByRole('button', { name: 'Hide password' }));
      expect(passwordInput.type).toBe('password');

      expect(
        screen.getByText(/The first sign-in may take up to a minute/i)
      ).toBeInTheDocument();
    } finally {
      vi.unstubAllEnvs();
    }
  });
});
