import { useEffect } from 'react';
import {
  AlertTriangle,
  History,
  Pause,
  Play,
  Radio,
  RefreshCw,
  SkipBack,
  SkipForward,
  Thermometer
} from 'lucide-react';
import type {
  FleetReplayResponse,
  ReplayAnomalyMarker,
  ReplayBucketSnapshot
} from '../../api/types';

export type ReplayMode = 'LIVE' | 'REPLAY';
export type ReplaySpeed = 1 | 4 | 16;
export type ReplayWindowMinutes = 5 | 15 | 60;

interface TimeMachineScrubberProps {
  mode: ReplayMode;
  onModeChange: (mode: ReplayMode) => void;
  windowMinutes: ReplayWindowMinutes;
  onWindowMinutesChange: (minutes: ReplayWindowMinutes) => void;
  replayData: FleetReplayResponse | null;
  loading: boolean;
  error: string | null;
  bucketIndex: number;
  onBucketIndexChange: (index: number) => void;
  playing: boolean;
  onPlayingChange: (playing: boolean) => void;
  speed: ReplaySpeed;
  onSpeedChange: (speed: ReplaySpeed) => void;
  onRefresh: () => void;
  onSelectAnomaly?: (marker: ReplayAnomalyMarker) => void;
}

function formatClockTime(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  return d.toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit'
  });
}

function anomalyTickColor(marker: ReplayAnomalyMarker): string {
  if (marker.severity === 'CRITICAL') return 'bg-red-600';
  if (marker.severity === 'WARNING') return 'bg-amber-500';
  return 'bg-sky-600';
}

export function TimeMachineScrubber({
  mode,
  onModeChange,
  windowMinutes,
  onWindowMinutesChange,
  replayData,
  loading,
  error,
  bucketIndex,
  onBucketIndexChange,
  playing,
  onPlayingChange,
  speed,
  onSpeedChange,
  onRefresh,
  onSelectAnomaly
}: TimeMachineScrubberProps) {
  const buckets = replayData?.buckets ?? [];
  const anomalies = replayData?.anomalies ?? [];
  const maxIndex = Math.max(0, buckets.length - 1);
  const clampedIndex = Math.min(bucketIndex, maxIndex);
  const activeBucket: ReplayBucketSnapshot | null = buckets[clampedIndex] ?? null;

  // Advance playback interval while playing in REPLAY mode
  useEffect(() => {
    if (mode !== 'REPLAY' || !playing || buckets.length <= 1) return;
    const intervalMs = Math.max(80, Math.round(1000 / speed));
    const timer = window.setInterval(() => {
      onBucketIndexChange(clampedIndex >= maxIndex ? 0 : clampedIndex + 1);
    }, intervalMs);
    return () => window.clearInterval(timer);
  }, [mode, playing, speed, buckets.length, clampedIndex, maxIndex, onBucketIndexChange]);

  return (
    <div
      data-testid="time-machine-scrubber"
      className="rounded-2xl border border-flow-border bg-white px-4 py-3 shadow-xs"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <div
            role="group"
            aria-label="Telemetry playback mode"
            className="inline-flex rounded-lg border border-flow-border bg-flow-surface p-0.5 text-[11px] font-semibold"
          >
            <button
              type="button"
              onClick={() => {
                onPlayingChange(false);
                onModeChange('LIVE');
              }}
              className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 transition ${
                mode === 'LIVE'
                  ? 'bg-flow-green text-white shadow-2xs'
                  : 'text-flow-ink-soft hover:text-flow-ink'
              }`}
            >
              <Radio className="h-3 w-3" />
              LIVE
            </button>
            <button
              type="button"
              onClick={() => onModeChange('REPLAY')}
              className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 transition ${
                mode === 'REPLAY'
                  ? 'bg-slate-900 text-white shadow-2xs'
                  : 'text-flow-ink-soft hover:text-flow-ink'
              }`}
            >
              <History className="h-3 w-3" />
              REPLAY
            </button>
          </div>

          <span className="text-xs font-semibold text-flow-ink">
            Global Fleet Time Machine
          </span>
          {mode === 'LIVE' && (
            <span className="text-[11px] text-flow-muted">
              Switch to REPLAY to scrub synchronized fleet history &amp; anomaly ticks.
            </span>
          )}
        </div>

        {mode === 'REPLAY' && (
          <div className="flex flex-wrap items-center gap-2">
            <div className="inline-flex rounded-lg border border-flow-border bg-flow-surface p-0.5 text-[11px] font-semibold">
              {([5, 15, 60] as ReplayWindowMinutes[]).map((mins) => (
                <button
                  key={mins}
                  type="button"
                  onClick={() => onWindowMinutesChange(mins)}
                  className={`rounded-md px-2 py-0.5 transition tabular-nums ${
                    windowMinutes === mins
                      ? 'bg-white text-flow-ink shadow-2xs'
                      : 'text-flow-muted hover:text-flow-ink'
                  }`}
                >
                  {mins === 60 ? '1h' : `${mins}m`}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={onRefresh}
              disabled={loading}
              title="Refresh replay window"
              className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2 py-1 text-[11px] font-semibold text-flow-ink hover:bg-flow-surface disabled:opacity-50"
            >
              <RefreshCw className={`h-3 w-3 ${loading ? 'animate-spin' : ''}`} />
              Sync
            </button>
          </div>
        )}
      </div>

      {mode === 'REPLAY' && (
        <div className="mt-3 space-y-2.5 border-t border-flow-border-soft pt-3">
          {error && (
            <div
              role="alert"
              className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-800"
            >
              {error}
            </div>
          )}

          {!loading && buckets.length === 0 ? (
            <div className="rounded-xl border border-dashed border-flow-border bg-flow-surface/60 px-4 py-4 text-center text-xs text-flow-muted">
              No fleet telemetry snapshots recorded in the last {windowMinutes} minutes. Start the
              Digital Twin simulator or record active trips, then click Sync.
            </div>
          ) : (
            <>
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    aria-label="Previous snapshot"
                    disabled={buckets.length === 0}
                    onClick={() => {
                      onPlayingChange(false);
                      onBucketIndexChange(Math.max(0, clampedIndex - 1));
                    }}
                    className="rounded-lg border border-flow-border bg-white p-1.5 text-flow-ink hover:bg-flow-surface disabled:opacity-40"
                  >
                    <SkipBack className="h-3.5 w-3.5" />
                  </button>
                  <button
                    type="button"
                    aria-label={playing ? 'Pause replay' : 'Play replay'}
                    disabled={buckets.length <= 1}
                    onClick={() => onPlayingChange(!playing)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-900 bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white hover:bg-slate-800 disabled:opacity-40"
                  >
                    {playing ? (
                      <>
                        <Pause className="h-3.5 w-3.5" />
                        Pause
                      </>
                    ) : (
                      <>
                        <Play className="h-3.5 w-3.5" />
                        Play
                      </>
                    )}
                  </button>
                  <button
                    type="button"
                    aria-label="Next snapshot"
                    disabled={buckets.length === 0}
                    onClick={() => {
                      onPlayingChange(false);
                      onBucketIndexChange(Math.min(maxIndex, clampedIndex + 1));
                    }}
                    className="rounded-lg border border-flow-border bg-white p-1.5 text-flow-ink hover:bg-flow-surface disabled:opacity-40"
                  >
                    <SkipForward className="h-3.5 w-3.5" />
                  </button>

                  <div
                    role="group"
                    aria-label="Playback speed"
                    className="ml-1 inline-flex rounded-lg border border-flow-border bg-flow-surface p-0.5 text-[11px] font-bold tabular-nums"
                  >
                    {([1, 4, 16] as ReplaySpeed[]).map((spd) => (
                      <button
                        key={spd}
                        type="button"
                        onClick={() => onSpeedChange(spd)}
                        className={`rounded-md px-2 py-0.5 transition ${
                          speed === spd
                            ? 'bg-white text-flow-ink shadow-2xs'
                            : 'text-flow-muted hover:text-flow-ink'
                        }`}
                      >
                        {spd}x
                      </button>
                    ))}
                  </div>
                </div>

                {activeBucket && (
                  <div className="flex flex-wrap items-center gap-3 text-[11px] text-flow-ink-soft tabular-nums">
                    <span className="font-mono font-bold text-flow-ink">
                      {formatClockTime(activeBucket.timestamp)}
                    </span>
                    <span>
                      Fleet:{' '}
                      <strong className="text-flow-ink">
                        {activeBucket.metrics.activeVehicles}
                      </strong>
                    </span>
                    <span>
                      Avg Speed:{' '}
                      <strong className="text-flow-ink">
                        {activeBucket.metrics.averageSpeedKmh.toFixed(1)} km/h
                      </strong>
                    </span>
                    {activeBucket.metrics.averageCargoTempCelsius !== null && (
                      <span className="inline-flex items-center gap-1 text-sky-700">
                        <Thermometer className="h-3 w-3" />
                        <strong>{activeBucket.metrics.averageCargoTempCelsius.toFixed(1)}°C</strong>
                      </span>
                    )}
                    <span className="text-flow-muted">
                      Frame {clampedIndex + 1}/{buckets.length}
                    </span>
                  </div>
                )}
              </div>

              {/* Timeline Scrubber Track + Anomaly Event Ticks */}
              <div className="relative pt-2 pb-1">
                {anomalies.length > 0 && maxIndex > 0 && (
                  <div
                    aria-label="Anomaly timeline markers"
                    className="pointer-events-none relative mb-1 h-3 w-full"
                  >
                    {anomalies.map((marker) => {
                      const pct = Math.min(100, Math.max(0, (marker.bucketIndex / maxIndex) * 100));
                      return (
                        <button
                          key={marker.id}
                          type="button"
                          title={`${marker.type}: ${marker.label}`}
                          onClick={() => {
                            onPlayingChange(false);
                            onBucketIndexChange(marker.bucketIndex);
                            onSelectAnomaly?.(marker);
                          }}
                          style={{ left: `${pct}%` }}
                          className={`pointer-events-auto absolute top-0 h-3 w-1.5 -translate-x-1/2 rounded-full transition hover:scale-125 ${anomalyTickColor(marker)}`}
                        />
                      );
                    })}
                  </div>
                )}

                <input
                  type="range"
                  aria-label="Time-Machine timeline scrubber"
                  min={0}
                  max={maxIndex}
                  value={clampedIndex}
                  disabled={buckets.length <= 1}
                  onChange={(e) => {
                    onPlayingChange(false);
                    onBucketIndexChange(Number(e.target.value));
                  }}
                  className="h-1.5 w-full cursor-pointer accent-slate-900"
                />

                <div className="mt-1 flex items-center justify-between text-[10px] text-flow-muted tabular-nums">
                  <span>{replayData ? formatClockTime(replayData.from) : '—'}</span>
                  <span>
                    {anomalies.length} anomaly tick{anomalies.length === 1 ? '' : 's'} •{' '}
                    {replayData?.totalVehiclesTracked ?? 0} vehicles tracked
                  </span>
                  <span>{replayData ? formatClockTime(replayData.to) : '—'}</span>
                </div>
              </div>

              {activeBucket && activeBucket.anomalies.length > 0 && (
                <div className="flex flex-wrap items-center gap-2 rounded-xl border border-amber-200 bg-amber-50/70 px-3 py-1.5 text-[11px] text-amber-950">
                  <AlertTriangle className="h-3.5 w-3.5 shrink-0 text-amber-600" />
                  <div className="flex flex-wrap items-center gap-2">
                    {activeBucket.anomalies.slice(0, 3).map((a) => (
                      <button
                        key={a.id}
                        type="button"
                        onClick={() => onSelectAnomaly?.(a)}
                        className="rounded border border-amber-300 bg-white px-2 py-0.5 font-medium text-amber-950 hover:bg-amber-100"
                      >
                        <span className="font-mono font-bold">{a.type}</span>: {a.label}
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </>
          )}
        </div>
      )}
    </div>
  );
}
