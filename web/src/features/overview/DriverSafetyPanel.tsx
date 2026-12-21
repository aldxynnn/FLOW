import { useQuery } from '@tanstack/react-query';
import { ShieldCheck } from 'lucide-react';
import { listDriverSafetyScores } from '../../api/drivers';
import type { DriverSafetyScoreResponse } from '../../api/types';

function scoreBadgeTone(score: number): string {
  if (score >= 90) return 'border-diorama-mint/30 bg-diorama-mint-soft text-diorama-mint-ink';
  if (score >= 75) return 'border-diorama-apricot-deep bg-diorama-apricot text-diorama-coral-ink';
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
          <div className="flex h-9 w-9 items-center justify-center rounded-full bg-diorama-mint-soft text-diorama-mint-ink">
            <ShieldCheck className="h-4 w-4" />
          </div>
          <div>
            <h2 className="text-base font-extrabold tracking-tight text-diorama-ink">
              Driver Safety Score (Edge Telematics)
            </h2>
            <p className="text-xs text-diorama-muted">
              On-device accelerometer + GPS speed delta events synced idempotently
            </p>
          </div>
        </div>
        <span className="diorama-mono rounded-full border border-diorama-border bg-diorama-canvas px-3 py-1 text-xs font-bold text-diorama-ink-soft">
          {rows.length} driver{rows.length === 1 ? '' : 's'}
        </span>
      </div>

      {rows.length === 0 ? (
        <div className="diorama-tile mt-4 border border-dashed border-diorama-border bg-diorama-canvas px-4 py-6 text-center text-xs text-diorama-muted">
          No driver safety telemetry recorded yet. Scores update automatically as mobile drivers stream trips.
        </div>
      ) : (
        <div className="mt-4 overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead>
              <tr className="border-b border-diorama-border font-bold uppercase tracking-wider text-diorama-muted">
                <th className="pb-2.5 pr-3">Driver</th>
                <th className="pb-2.5 pr-3">Score</th>
                <th className="pb-2.5 pr-3 text-right">Harsh Brake</th>
                <th className="pb-2.5 pr-3 text-right">Rapid Accel</th>
                <th className="pb-2.5 pr-3 text-right">Overspeed</th>
                <th className="pb-2.5 text-right">Pings</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-diorama-divider">
              {rows.map((driver) => (
                <tr key={driver.driverUsername} className="hover:bg-diorama-canvas">
                  <td className="py-2.5 pr-3 font-bold text-diorama-ink">
                    {driver.driverUsername}
                  </td>
                  <td className="py-2.5 pr-3">
                    <span
                      className={`diorama-mono inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-bold ${scoreBadgeTone(
                        driver.safetyScore
                      )}`}
                    >
                      <span>{driver.safetyScore}</span>
                      <span className="font-semibold opacity-85">{driver.rating}</span>
                    </span>
                  </td>
                  <td className="diorama-mono py-2.5 pr-3 text-right font-semibold text-diorama-ink-soft">
                    {driver.harshBrakingCount}
                  </td>
                  <td className="diorama-mono py-2.5 pr-3 text-right font-semibold text-diorama-ink-soft">
                    {driver.rapidAccelerationCount}
                  </td>
                  <td className="diorama-mono py-2.5 pr-3 text-right font-semibold text-diorama-ink-soft">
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
