import { useQuery } from '@tanstack/react-query';
import { ShieldCheck } from 'lucide-react';
import { listDriverSafetyScores } from '../../api/drivers';
import type { DriverSafetyScoreResponse } from '../../api/types';

function scoreBadgeTone(score: number): string {
  if (score >= 90) return 'border-diorama-mint/30 bg-diorama-mint-soft text-diorama-mint-ink';
  if (score >= 75) return 'border-diorama-border bg-diorama-canvas text-diorama-ink';
  if (score >= 60) return 'border-diorama-amber/30 bg-diorama-amber-soft text-diorama-amber';
  return 'border-diorama-danger/30 bg-diorama-danger-soft text-diorama-danger';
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
    <section className="diorama-card min-w-0 p-5">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <div className="diorama-control flex h-9 w-9 shrink-0 items-center justify-center bg-diorama-canvas text-diorama-ink">
            <ShieldCheck className="h-4 w-4 text-diorama-coral" />
          </div>
          <div>
            <h2 className="text-base font-extrabold tracking-tight text-diorama-ink">
              Driver Safety
            </h2>
            <p className="text-xs text-diorama-muted">
              Braking, acceleration, and speed alerts recorded during trips
            </p>
          </div>
        </div>
        <span className="diorama-mono whitespace-nowrap rounded-full border border-diorama-border bg-diorama-canvas px-3 py-1 text-xs font-bold text-diorama-ink-soft">
          {rows.length} driver{rows.length === 1 ? '' : 's'}
        </span>
      </div>

      {safetyQuery.isLoading ? (
        <div className="mt-4 space-y-2">
          {[1, 2].map((slot) => (
            <div key={slot} className="diorama-tile h-10 animate-pulse bg-diorama-canvas" />
          ))}
        </div>
      ) : rows.length === 0 ? (
        <div className="diorama-tile mt-4 border border-dashed border-diorama-border bg-diorama-canvas px-4 py-6 text-center text-xs text-diorama-muted">
          No driver safety events recorded yet. Scores update automatically as drivers complete trips.
        </div>
      ) : (
        <div className="mt-4 overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead>
              <tr className="border-b border-diorama-border font-bold uppercase tracking-wider text-diorama-muted">
                <th className="pb-2.5 pr-2">Driver</th>
                <th className="pb-2.5 pr-2">Score</th>
                <th className="whitespace-nowrap pb-2.5 pr-2 text-right" title="Harsh braking">Brake</th>
                <th className="whitespace-nowrap pb-2.5 pr-2 text-right" title="Rapid acceleration">Accel</th>
                <th className="whitespace-nowrap pb-2.5 pr-2 text-right" title="Overspeed alerts">Speed</th>
                <th className="pb-2.5 text-right">Pings</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-diorama-divider">
              {rows.map((driver) => (
                <tr key={driver.driverUsername} className="hover:bg-diorama-canvas/70">
                  <td className="whitespace-nowrap py-2.5 pr-2 font-bold text-diorama-ink">
                    {driver.driverUsername}
                  </td>
                  <td className="whitespace-nowrap py-2.5 pr-2">
                    <span
                      className={`diorama-mono inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-bold ${scoreBadgeTone(
                        driver.safetyScore
                      )}`}
                    >
                      <span>{driver.safetyScore}</span>
                      <span className="font-semibold opacity-80">{driver.rating}</span>
                    </span>
                  </td>
                  <td className="diorama-mono py-2.5 pr-2 text-right font-semibold text-diorama-ink-soft">
                    {driver.harshBrakingCount}
                  </td>
                  <td className="diorama-mono py-2.5 pr-2 text-right font-semibold text-diorama-ink-soft">
                    {driver.rapidAccelerationCount}
                  </td>
                  <td className="diorama-mono py-2.5 pr-2 text-right font-semibold text-diorama-ink-soft">
                    {driver.overspeedCount}
                  </td>
                  <td className="diorama-mono py-2.5 text-right text-diorama-muted">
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
