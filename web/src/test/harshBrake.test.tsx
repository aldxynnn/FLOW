import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { detectHarshBrakeEvents } from '../lib/harshBrake';
import { RoutePlaybackMap } from '../components/map/RoutePlaybackMap';

describe('Harsh-brake detection & RoutePlaybackMap markers', () => {
  it('flags deceleration spikes between consecutive GPS pings', () => {
    const base = Date.parse('2026-12-21T10:00:00Z');
    const points = [
      { latitude: -6.112, longitude: 106.879, recordedAt: new Date(base).toISOString() },
      // Moving ~65 km/h (~1.08 km in 60s)
      { latitude: -6.1218, longitude: 106.879, recordedAt: new Date(base + 60_000).toISOString() },
      // Sudden stop (~20m in 10s -> ~7 km/h)
      { latitude: -6.122, longitude: 106.879, recordedAt: new Date(base + 70_000).toISOString() }
    ];

    const events = detectHarshBrakeEvents(points);
    expect(events).toHaveLength(1);
    expect(events[0]?.index).toBe(1);
    expect(events[0]?.speedBeforeKmh).toBeGreaterThan(50);
    expect(events[0]?.speedAfterKmh).toBeLessThan(15);
  });

  it('renders clickable harsh-brake marker button on RoutePlaybackMap', () => {
    const base = Date.parse('2026-12-21T10:00:00Z');
    const points = [
      { latitude: -6.112, longitude: 106.879, recordedAt: new Date(base).toISOString() },
      { latitude: -6.1218, longitude: 106.879, recordedAt: new Date(base + 60_000).toISOString() },
      { latitude: -6.122, longitude: 106.879, recordedAt: new Date(base + 70_000).toISOString() }
    ];

    render(
      <RoutePlaybackMap
        route={{
          tripId: 7,
          tripCode: 'TRP-CKR-001',
          status: 'IN_PROGRESS',
          pointCount: 3,
          totalDistanceMeters: 1120,
          startedAt: points[0]!.recordedAt,
          completedAt: null,
          coordinates: points.map((p) => [p.longitude, p.latitude]),
          points
        }}
      />
    );

    expect(screen.getByTestId('harsh-brake-marker-btn')).toBeInTheDocument();
  });
});
