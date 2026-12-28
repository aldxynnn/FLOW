import { describe, expect, it } from 'vitest';
import { reportSummary } from './summary';

describe('report summary', () => {
  it('keeps a missing duration separate from zero', () => {
    expect(reportSummary([]).avgMinutes).toBeNull();
  });
  it('uses only valid completed trips for travel time and counts every match', () => {
    const trip = {
      status: 'COMPLETED' as const,
      startedAt: '2026-09-01T00:00:00Z',
      completedAt: '2026-09-01T00:50:00Z'
    };
    expect(
      reportSummary([
        trip,
        { ...trip, completedAt: '2026-09-01T01:10:00Z' },
        { ...trip, startedAt: null },
        { ...trip, startedAt: 'bad' },
        { ...trip, startedAt: '2026-09-02T00:00:00Z' },
        { ...trip, status: 'CANCELLED' },
        { ...trip, status: 'IN_PROGRESS' }
      ])
    ).toEqual({
      counts: { COMPLETED: 5, ASSIGNED: 0, CANCELLED: 1, IN_PROGRESS: 1 },
      avgMinutes: 60
    });
  });
});
