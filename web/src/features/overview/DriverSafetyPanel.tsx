import { useQuery } from '@tanstack/react-query';
import { ShieldCheck } from 'lucide-react';
import { listDriverSafetyScores } from '../../api/drivers';
import type { DriverSafetyScoreResponse } from '../../api/types';

function scoreBadgeTone(score: number): string {
  if (score >= 90) return 'border-sky-200 bg-sky-50 text-sky-800';
  if (score >= 75) return 'border-slate-200 bg-slate-50 text-slate-800';
  if (score >= 60) return 'border-amber-200 bg-amber-50 text-amber-800';
  return 'border-red-200 bg-red-50 text-red-800';
}

export function DriverSafetyPanel({ enabled = true }: { enabled?: boolean }) {
  const safetyQuery = useQuery<DriverSafetyScoreResponse[]>({
    queryKey: ['driver-safety-scores'],
    queryFn: listDriverSafetyScores,
    enabled,
    refetchInterval: 30_000
  });

  const rows = safetyQuery.data ?? [];

  return (
    <section className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <ShieldCheck className="h-4 w-4 text-flow-signal" />
          <div>
            <h2 className="text-sm font-bold text-flow-ink">Driver safety</h2>
            <p className="text-[11px] text-flow-muted">Based on recorded driving events.</p>
          </div>
        </div>
        <span className="shrink-0 rounded-full border border-flow-border bg-flow-surface px-2.5 py-0.5 text-[11px] font-semibold text-flow-ink-soft tabular-nums">
          {rows.length} driver{rows.length === 1 ? '' : 's'}
        </span>
      </div>

      {rows.length === 0 ? (
        <div className="mt-3 rounded-xl border border-dashed border-flow-border bg-flow-surface/50 px-3.5 py-4 text-center text-xs text-flow-muted">
          {safetyQuery.isLoading
            ? 'Loading scores…'
            : safetyQuery.isError
              ? 'Scores are unavailable. Refresh to try again.'
              : 'Scores will appear when drivers record their first trips.'}
        </div>
      ) : (
        <div className="mt-3 safety-table overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead>
              <tr className="border-b border-flow-border text-[10px] font-bold uppercase tracking-wider text-flow-muted">
                <th className="pb-2 pr-3">Driver</th>
                <th className="pb-2 pr-3">Score</th>
                <th className="pb-2 pr-3 text-right">Hard braking</th>
                <th className="pb-2 pr-3 text-right">Rapid Accel</th>
                <th className="pb-2 pr-3 text-right">Overspeed</th>
                <th className="pb-2 text-right">GPS updates</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {rows.map((driver) => (
                <tr key={driver.driverUsername} className="hover:bg-flow-surface/50">
                  <td data-label="Driver" className="py-2 pr-3 font-semibold text-flow-ink">
                    {driver.driverUsername}
                  </td>
                  <td data-label="Score" className="py-2 pr-3">
                    <span
                      className={`inline-flex items-center gap-1.5 rounded-full border px-2 py-0.5 text-[11px] font-bold tabular-nums ${scoreBadgeTone(
                        driver.safetyScore
                      )}`}
                    >
                      <span>{driver.safetyScore}</span>
                      <span className="text-[9px] font-semibold opacity-80">{driver.rating}</span>
                    </span>
                  </td>
                  <td
                    data-label="Hard braking"
                    className="py-2 pr-3 text-right font-medium text-flow-ink-soft tabular-nums"
                  >
                    {driver.harshBrakingCount}
                  </td>
                  <td
                    data-label="Rapid accel."
                    className="py-2 pr-3 text-right font-medium text-flow-ink-soft tabular-nums"
                  >
                    {driver.rapidAccelerationCount}
                  </td>
                  <td
                    data-label="Speeding"
                    className="py-2 pr-3 text-right font-medium text-flow-ink-soft tabular-nums"
                  >
                    {driver.overspeedCount}
                  </td>
                  <td
                    data-label="GPS updates"
                    className="py-2 text-right text-flow-muted tabular-nums"
                  >
                    {driver.totalTelemetryPings.toLocaleString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
