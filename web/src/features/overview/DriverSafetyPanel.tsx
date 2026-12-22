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

function scoreBarTone(score: number): string {
  if (score >= 90) return 'bg-diorama-mint';
  if (score >= 75) return 'bg-diorama-ink';
  if (score >= 60) return 'bg-diorama-amber';
  return 'bg-diorama-danger';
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
          <div className="diorama-control flex h-9 w-9 shrink-0 items-center justify-center bg-diorama-ink text-diorama-surface">
            <ShieldCheck className="h-4 w-4 text-diorama-coral" />
          </div>
          <div>
            <h2 className="text-base font-extrabold tracking-tight text-diorama-ink">
              Driver Safety
            </h2>
            <p className="text-xs text-diorama-muted">
              Telemetry score bars for braking, acceleration, and overspeed events
            </p>
          </div>
        </div>
        <span className="diorama-mono whitespace-nowrap rounded-full border border-diorama-border bg-diorama-canvas px-3 py-1 text-xs font-bold text-diorama-ink-soft">
          {rows.length} driver{rows.length === 1 ? '' : 's'}
        </span>
      </div>

      {safetyQuery.isLoading ? (
        <div className="mt-4 space-y-2.5">
          {[1, 2].map((slot) => (
            <div key={slot} className="diorama-tile h-16 animate-pulse bg-diorama-canvas" />
          ))}
        </div>
      ) : rows.length === 0 ? (
        <div className="diorama-tile mt-4 border border-dashed border-diorama-border bg-diorama-canvas px-4 py-6 text-center text-xs text-diorama-muted">
          No driver safety events recorded yet. Scores update automatically as drivers complete trips.
        </div>
      ) : (
        <div className="mt-4 space-y-2.5">
          {rows.map((driver) => {
            const clampedScore = Math.max(0, Math.min(100, driver.safetyScore));
            return (
              <div
                key={driver.driverUsername}
                className="diorama-tile border border-diorama-border bg-diorama-canvas/60 p-3.5"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5">
                    <span className="diorama-mono flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-diorama-ink text-xs font-extrabold uppercase tracking-wide text-diorama-surface">
                      {driver.driverUsername.slice(0, 2)}
                    </span>
                    <span className="text-sm font-extrabold text-diorama-ink">
                      {driver.driverUsername}
                    </span>
                  </div>

                  <span
                    className={`diorama-mono inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-bold ${scoreBadgeTone(
                      driver.safetyScore
                    )}`}
                  >
                    <span>{driver.safetyScore}</span>
                    <span className="font-semibold opacity-80">{driver.rating}</span>
                  </span>
                </div>

                {/* Visual Safety Score Progress Bar */}
                <div className="mt-2.5 h-1.5 w-full overflow-hidden rounded-full bg-diorama-border/70">
                  <div
                    className={`h-full rounded-full transition-[width] duration-300 ${scoreBarTone(
                      driver.safetyScore
                    )}`}
                    style={{ width: `${clampedScore}%` }}
                  />
                </div>

                <div className="diorama-mono mt-2 flex flex-wrap items-center justify-between gap-2 text-xs text-diorama-muted">
                  <div className="flex flex-wrap items-center gap-3">
                    <span>Brake: {driver.harshBrakingCount}</span>
                    <span>Accel: {driver.rapidAccelerationCount}</span>
                    <span>Speed: {driver.overspeedCount}</span>
                  </div>
                  <span>{driver.totalTelemetryPings.toLocaleString()} pings</span>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
