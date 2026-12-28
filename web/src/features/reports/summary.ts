import type { TripResponse } from '../../api/types';

type ReportTrip = Pick<TripResponse, 'status' | 'startedAt' | 'completedAt'>;

export function reportSummary(trips: ReportTrip[]) {
  let duration = 0;
  let timed = 0;
  const counts = { IN_PROGRESS: 0, ASSIGNED: 0, COMPLETED: 0, CANCELLED: 0 };
  for (const t of trips) {
    counts[t.status]++;
    if (t.status !== 'COMPLETED' || !t.startedAt || !t.completedAt) continue;
    const elapsed = Date.parse(t.completedAt) - Date.parse(t.startedAt);
    if (!Number.isFinite(elapsed) || elapsed < 0) continue;
    duration += elapsed;
    timed++;
  }
  return { counts, avgMinutes: timed ? Math.round(duration / timed / 60000) : null };
}
