import { describe, expect, it } from 'vitest';
import {
  formatDistance,
  formatDuration,
  getGpsSignalStatus,
  STALE_GPS_THRESHOLD_MS
} from '../lib/gps';

describe('GPS signal detection', () => {
  const now = Date.parse('2026-12-02T10:00:00.000Z');

  it('returns inactive for non-IN_PROGRESS trips', () => {
    const res = getGpsSignalStatus(
      {
        status: 'COMPLETED',
        latitude: -6.2,
        longitude: 106.8,
        lastLocationAt: '2026-12-02T09:50:00.000Z'
      },
      now
    );
    expect(res.state).toBe('inactive');
  });

  it('returns no-signal when IN_PROGRESS trip lacks coordinates or timestamp', () => {
    expect(
      getGpsSignalStatus(
        {
          status: 'IN_PROGRESS',
          latitude: null,
          longitude: null,
          lastLocationAt: null
        },
        now
      ).state
    ).toBe('no-signal');
  });

  it('returns fresh when lastLocationAt is within 2 minutes', () => {
    const within2m = new Date(now - STALE_GPS_THRESHOLD_MS).toISOString();
    const res = getGpsSignalStatus(
      {
        status: 'IN_PROGRESS',
        latitude: -6.2,
        longitude: 106.8,
        lastLocationAt: within2m
      },
      now
    );
    expect(res.state).toBe('fresh');
  });

  it('returns stale when lastLocationAt exceeds 2 minutes', () => {
    const over2m = new Date(now - STALE_GPS_THRESHOLD_MS - 5000).toISOString();
    const res = getGpsSignalStatus(
      {
        status: 'IN_PROGRESS',
        latitude: -6.2,
        longitude: 106.8,
        lastLocationAt: over2m
      },
      now
    );
    expect(res.state).toBe('stale');
    expect(res.label).toContain('Stale GPS');
  });

  it('formats distance and duration cleanly', () => {
    expect(formatDistance(450)).toBe('450 m');
    expect(formatDistance(2450)).toBe('2.45 km');
    expect(
      formatDuration('2026-12-02T08:00:00Z', '2026-12-02T09:30:00Z')
    ).toBe('1h 30m');
  });
});
