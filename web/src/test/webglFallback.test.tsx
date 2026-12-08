import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ErrorBoundary } from '../components/common/ErrorBoundary';
import { LiveTrackingMap } from '../components/map/LiveTrackingMap';
import { RoutePlaybackMap } from '../components/map/RoutePlaybackMap';
import { resetWebGLCapabilityCacheForTests } from '../lib/webgl';
import type { TripResponse } from '../api/types';

const SAMPLE_TRIP: TripResponse = {
  id: 101,
  code: 'TRP-DEMO-001',
  origin: 'Tanjung Priok Hub',
  destination: 'Cikarang Industrial Park',
  vehiclePlate: 'B 9101 FLW',
  driverUsername: 'demo_driver',
  status: 'IN_PROGRESS',
  etaMinutes: 35,
  startedAt: '2026-12-08T10:15:00Z',
  completedAt: null,
  latitude: -6.2475,
  longitude: 106.8768,
  lastLocationAt: new Date().toISOString()
};

function BrokenChild({ shouldThrow }: { shouldThrow: boolean }) {
  if (shouldThrow) {
    throw new Error('Simulated render crash');
  }
  return <div>Recovered content</div>;
}

describe('WebGL fallback and ErrorBoundary crash protection', () => {
  beforeEach(() => {
    resetWebGLCapabilityCacheForTests();
  });

  it('renders 2D fallback map instead of crashing when WebGL is unavailable', async () => {
    const onSelectTrip = vi.fn();
    render(
      <LiveTrackingMap
        trips={[SAMPLE_TRIP]}
        selectedTripId={101}
        onSelectTrip={onSelectTrip}
      />
    );

    expect(screen.getByTestId('map-fallback-2d')).toBeInTheDocument();
    expect(screen.getByText(/2D Operations View/i)).toBeInTheDocument();

    const tripButton = screen.getByRole('button', { name: /TRP-DEMO-001/i });
    await userEvent.click(tripButton);
    expect(onSelectTrip).toHaveBeenCalledWith(101);
  });

  it('renders 2D route fallback cleanly when WebGL is unavailable', () => {
    render(
      <RoutePlaybackMap
        route={{
          tripId: 101,
          tripCode: 'TRP-DEMO-001',
          status: 'IN_PROGRESS',
          pointCount: 2,
          totalDistanceMeters: 12500,
          startedAt: '2026-12-08T10:00:00Z',
          completedAt: null,
          coordinates: [
            [106.86, -6.18],
            [106.88, -6.25]
          ],
          points: [
            { latitude: -6.18, longitude: 106.86, recordedAt: '2026-12-08T10:00:00Z' },
            { latitude: -6.25, longitude: 106.88, recordedAt: '2026-12-08T10:20:00Z' }
          ]
        }}
      />
    );

    expect(screen.getByTestId('route-fallback-2d')).toBeInTheDocument();
    expect(screen.getByText(/2D Route Trajectory/i)).toBeInTheDocument();
  });

  it('catches rendering errors in ErrorBoundary and supports retry', async () => {
    const consoleSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    const onReset = vi.fn();
    try {
      const { rerender } = render(
        <ErrorBoundary onReset={onReset} fallbackTitle="Module crashed">
          <BrokenChild shouldThrow={true} />
        </ErrorBoundary>
      );

      expect(screen.getByRole('alert')).toHaveTextContent('Module crashed');

      rerender(
        <ErrorBoundary onReset={onReset} fallbackTitle="Module crashed">
          <BrokenChild shouldThrow={false} />
        </ErrorBoundary>
      );

      await userEvent.click(screen.getByRole('button', { name: /Retry view/i }));
      expect(onReset).toHaveBeenCalledTimes(1);
      expect(screen.getByText('Recovered content')).toBeInTheDocument();
    } finally {
      consoleSpy.mockRestore();
    }
  });
});
