import { useEffect, useState } from 'react';
import {
  Activity,
  ArrowRight,
  Cpu,
  Database,
  Gauge,
  Layers,
  Radio,
  Server,
  X,
  Zap
} from 'lucide-react';
import {
  fetchXraySnapshot,
  runXrayBurstTest,
  streamXrayMetrics
} from '../../api/ops';
import type {
  BurstTestResponse,
  XrayMetricsSnapshot,
  XrayStageStatus
} from '../../api/types';
import { canViewXray } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

type StreamState = 'connecting' | 'streaming' | 'fallback';

function stageBadgeStyles(status: XrayStageStatus): {
  dot: string;
  border: string;
  bg: string;
  text: string;
} {
  switch (status) {
    case 'ACTIVE':
      return {
        dot: 'bg-emerald-500',
        border: 'border-emerald-200',
        bg: 'bg-emerald-50/60',
        text: 'text-emerald-800'
      };
    case 'PRESSURE':
      return {
        dot: 'bg-amber-500',
        border: 'border-amber-200',
        bg: 'bg-amber-50/70',
        text: 'text-amber-800'
      };
    default:
      return {
        dot: 'bg-slate-400',
        border: 'border-flow-border',
        bg: 'bg-flow-surface',
        text: 'text-flow-muted'
      };
  }
}

export function EngineeringXrayDrawer() {
  const user = useAuthStore((s) => s.user);
  const accessToken = useAuthStore((s) => s.accessToken);
  const isOpen = useOpsStore((s) => s.xrayDrawerOpen);
  const setOpen = useOpsStore((s) => s.setXrayDrawerOpen);
  const toggleOpen = useOpsStore((s) => s.toggleXrayDrawer);
  const addToast = useOpsStore((s) => s.addToast);

  const allowed = canViewXray(user?.role);

  const [metrics, setMetrics] = useState<XrayMetricsSnapshot | null>(null);
  const [streamState, setStreamState] = useState<StreamState>('connecting');
  const [streamError, setStreamError] = useState<string | null>(null);
  const [burstPending, setBurstPending] = useState(false);
  const [lastBurst, setLastBurst] = useState<BurstTestResponse | null>(null);

  // Global keyboard shortcut: Ctrl+Shift+X (Admin only)
  useEffect(() => {
    if (!allowed) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (
        (event.ctrlKey || event.metaKey) &&
        event.shiftKey &&
        event.key.toLowerCase() === 'x'
      ) {
        event.preventDefault();
        toggleOpen();
      } else if (event.key === 'Escape' && useOpsStore.getState().xrayDrawerOpen) {
        setOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [allowed, toggleOpen, setOpen]);

  // Open 1Hz SSE stream when drawer is visible
  useEffect(() => {
    if (!allowed || !isOpen || !accessToken) return;

    const controller = new AbortController();
    let cancelled = false;
    let pollTimer: number | null = null;

    setStreamState('connecting');
    setStreamError(null);

    // Immediate snapshot hydration so drawer renders data within milliseconds
    fetchXraySnapshot()
      .then((snap) => {
        if (!cancelled) setMetrics(snap);
      })
      .catch(() => {
        // SSE stream will report error if endpoint is unreachable
      });

    const startSse = async () => {
      try {
        await streamXrayMetrics(
          accessToken,
          (snap) => {
            if (!cancelled) {
              setMetrics(snap);
              setStreamState('streaming');
              setStreamError(null);
            }
          },
          controller.signal
        );
      } catch (err) {
        if (cancelled || controller.signal.aborted) return;
        setStreamState('fallback');
        setStreamError(
          err instanceof Error ? err.message : 'SSE stream interrupted; polling snapshot.'
        );
        pollTimer = window.setInterval(() => {
          fetchXraySnapshot()
            .then((snap) => {
              if (!cancelled) setMetrics(snap);
            })
            .catch(() => {
              // Ignore transient poll errors
            });
        }, 2_000);
      }
    };

    void startSse();

    return () => {
      cancelled = true;
      controller.abort();
      if (pollTimer !== null) {
        window.clearInterval(pollTimer);
      }
    };
  }, [allowed, isOpen, accessToken]);

  if (!allowed || !isOpen) {
    return null;
  }

  const handleRunBurstTest = async () => {
    setBurstPending(true);
    try {
      const result = await runXrayBurstTest(200);
      setLastBurst(result);
      addToast(
        `Burst test complete: ${result.pingsEnqueued} pings -> ${result.batchesFlushed} DB batch (${result.dbCompressionRatio}x)`,
        'success'
      );
      const refreshed = await fetchXraySnapshot().catch(() => null);
      if (refreshed) setMetrics(refreshed);
    } catch (err) {
      addToast(
        err instanceof Error ? err.message : 'Failed to run 200-vehicle burst test',
        'warning'
      );
    } finally {
      setBurstPending(false);
    }
  };

  const bufferPct =
    metrics && metrics.bufferCapacity > 0
      ? Math.min(100, Math.round((metrics.bufferDepth / metrics.bufferCapacity) * 100))
      : 0;

  return (
    <div
      className="fixed inset-0 z-50 flex justify-end bg-slate-900/25 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label="Engineering X-Ray Telemetry Overlay"
      onClick={(e) => {
        if (e.target === e.currentTarget) setOpen(false);
      }}
    >
      <div className="flex h-full w-full max-w-2xl flex-col border-l border-flow-border bg-white shadow-xl">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-flow-border px-5 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg border border-flow-border bg-flow-surface text-flow-green-dark">
              <Cpu className="h-4 w-4" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h2 className="text-sm font-bold text-flow-ink">
                  Engineering X-Ray
                </h2>
                <span
                  className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[10px] font-semibold ${
                    streamState === 'streaming'
                      ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                      : streamState === 'fallback'
                        ? 'border-amber-200 bg-amber-50 text-amber-800'
                        : 'border-flow-border bg-flow-surface text-flow-muted'
                  }`}
                >
                  <Radio className="h-2.5 w-2.5" />
                  {streamState === 'streaming'
                    ? 'SSE 1Hz Live'
                    : streamState === 'fallback'
                      ? 'Snapshot Poll'
                      : 'Connecting...'}
                </span>
              </div>
              <p className="text-[11px] text-flow-muted">
                Buffered Telemetry Pipeline &amp; JVM Runtime Observability (Admin)
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => setOpen(false)}
            aria-label="Close Engineering X-Ray"
            className="rounded-lg border border-flow-border bg-white p-1.5 text-flow-muted hover:bg-flow-surface hover:text-flow-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 space-y-5 overflow-y-auto p-5">
          {streamError && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2 text-xs text-amber-800">
              {streamError}
            </div>
          )}

          {/* Architecture Flow Pipeline */}
          <section className="rounded-xl border border-flow-border bg-flow-surface/60 p-4">
            <div className="mb-3 flex items-center justify-between">
              <div className="flex items-center gap-1.5 text-xs font-bold uppercase tracking-wider text-flow-ink-soft">
                <Layers className="h-3.5 w-3.5 text-flow-green" />
                Live Architecture Flow
              </div>
              <span className="text-[11px] font-medium text-flow-muted tabular-nums">
                Flush cadence: {metrics?.flushIntervalSeconds ?? 3}s
              </span>
            </div>

            <div className="grid grid-cols-2 gap-2 sm:grid-cols-5">
              {(
                metrics?.pipelineStages ?? [
                  { id: 'drivers', label: 'Drivers', status: 'IDLE' as XrayStageStatus, metric: '0 pings/s', detail: 'GPS ingestion' },
                  { id: 'ws-broker', label: 'WS Broker', status: 'IDLE' as XrayStageStatus, metric: '0 clients', detail: '/ws/ops' },
                  { id: 'batch-buffer', label: 'Batch Buffer', status: 'IDLE' as XrayStageStatus, metric: '0 / 10000', detail: 'Flush every 3s' },
                  { id: 'postgis', label: 'PostGIS', status: 'IDLE' as XrayStageStatus, metric: '1.0x ratio', detail: '0 batches' },
                  { id: 'canvas-3d', label: '3D Canvas', status: 'IDLE' as XrayStageStatus, metric: 'p95 0ms', detail: 'deck.gl' }
                ]
              ).map((stage, idx, arr) => {
                const styles = stageBadgeStyles(stage.status);
                return (
                  <div key={stage.id} className="relative flex min-w-0 items-center">
                    <div
                      className={`w-full min-w-0 rounded-lg border px-2.5 py-2 ${styles.border} ${styles.bg}`}
                    >
                      <div className="flex items-center gap-1.5">
                        <span className={`h-2 w-2 shrink-0 rounded-full ${styles.dot}`} />
                        <span className="truncate text-[11px] font-bold text-flow-ink">
                          {stage.label}
                        </span>
                      </div>
                      <div className={`mt-1 truncate text-xs font-bold tabular-nums ${styles.text}`}>
                        {stage.metric}
                      </div>
                      <div className="truncate text-[10px] text-flow-muted">{stage.detail}</div>
                    </div>
                    {idx < arr.length - 1 && (
                      <ArrowRight
                        aria-hidden="true"
                        className="pointer-events-none -mr-1.5 ml-0.5 hidden h-3 w-3 shrink-0 text-flow-muted sm:block"
                      />
                    )}
                  </div>
                );
              })}
            </div>
          </section>

          {/* Core Real-Time Telemetry Stats */}
          <section className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <div className="rounded-xl border border-flow-border bg-white p-3.5">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold text-flow-muted">
                <Activity className="h-3.5 w-3.5 text-flow-green" />
                Throughput
              </div>
              <div className="mt-1 text-xl font-bold text-flow-ink tabular-nums">
                {metrics ? `${metrics.pingsPerSecond.toFixed(1)}` : '—'}
                <span className="ml-1 text-xs font-medium text-flow-muted">pings/s</span>
              </div>
              <div className="mt-0.5 text-[11px] text-flow-muted tabular-nums">
                {metrics ? metrics.pingsReceivedTotal.toLocaleString() : '0'} total pings
              </div>
            </div>

            <div className="rounded-xl border border-flow-border bg-white p-3.5">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold text-flow-muted">
                <Database className="h-3.5 w-3.5 text-emerald-600" />
                DB Compression
              </div>
              <div className="mt-1 text-xl font-bold text-emerald-700 tabular-nums">
                {metrics ? `${metrics.dbCompressionRatio.toFixed(1)}x` : '—'}
              </div>
              <div className="mt-0.5 text-[11px] text-flow-muted tabular-nums">
                {metrics ? `${metrics.dbBatchesWrittenTotal.toLocaleString()} DB batches` : '0 batches'}
              </div>
            </div>

            <div className="rounded-xl border border-flow-border bg-white p-3.5">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold text-flow-muted">
                <Gauge className="h-3.5 w-3.5 text-slate-600" />
                API Latency (p95)
              </div>
              <div
                className={`mt-1 text-xl font-bold tabular-nums ${
                  (metrics?.apiLatencyP95Ms ?? 0) > 150
                    ? 'text-red-700'
                    : (metrics?.apiLatencyP95Ms ?? 0) > 80
                      ? 'text-amber-700'
                      : 'text-flow-ink'
                }`}
              >
                {metrics ? `${metrics.apiLatencyP95Ms.toFixed(1)} ms` : '—'}
              </div>
              <div className="mt-0.5 text-[11px] text-flow-muted tabular-nums">
                p50: {metrics ? `${metrics.apiLatencyP50Ms.toFixed(1)} ms` : '—'}
              </div>
            </div>

            <div className="rounded-xl border border-flow-border bg-white p-3.5">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold text-flow-muted">
                <Radio className="h-3.5 w-3.5 text-cyan-700" />
                Active WS Clients
              </div>
              <div className="mt-1 text-xl font-bold text-flow-ink tabular-nums">
                {metrics ? metrics.activeWsSessions : '—'}
              </div>
              <div className="mt-0.5 text-[11px] text-flow-muted tabular-nums">
                {metrics?.simulatorRunning
                  ? `${metrics.activeSimVehicles} sim trucks live`
                  : 'Simulator idle'}
              </div>
            </div>

            <div className="rounded-xl border border-flow-border bg-white p-3.5">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold text-flow-muted">
                <Layers className="h-3.5 w-3.5 text-slate-600" />
                Batch Buffer
              </div>
              <div className="mt-1 text-xl font-bold text-flow-ink tabular-nums">
                {metrics ? metrics.bufferDepth : '0'}
                <span className="ml-1 text-xs font-medium text-flow-muted">
                  / {metrics ? metrics.bufferCapacity.toLocaleString() : '10,000'}
                </span>
              </div>
              <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
                <div
                  className={`h-full transition-all ${
                    bufferPct > 75 ? 'bg-amber-500' : 'bg-flow-green'
                  }`}
                  style={{ width: `${Math.max(bufferPct, metrics?.bufferDepth ? 4 : 0)}%` }}
                />
              </div>
            </div>

            <div className="rounded-xl border border-flow-border bg-white p-3.5">
              <div className="flex items-center gap-1.5 text-[11px] font-semibold text-flow-muted">
                <Server className="h-3.5 w-3.5 text-slate-600" />
                JVM Heap
              </div>
              <div className="mt-1 text-xl font-bold text-flow-ink tabular-nums">
                {metrics ? `${metrics.jvmHeapUsedMb.toFixed(0)}` : '—'}
                <span className="ml-1 text-xs font-medium text-flow-muted">
                  / {metrics ? `${metrics.jvmHeapMaxMb.toFixed(0)} MB` : '—'}
                </span>
              </div>
              <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-slate-100">
                <div
                  className={`h-full transition-all ${
                    (metrics?.jvmHeapUsagePercent ?? 0) > 85
                      ? 'bg-red-500'
                      : (metrics?.jvmHeapUsagePercent ?? 0) > 70
                        ? 'bg-amber-500'
                        : 'bg-emerald-600'
                  }`}
                  style={{ width: `${metrics?.jvmHeapUsagePercent ?? 0}%` }}
                />
              </div>
            </div>
          </section>

          {/* Bounded Burst Test Trigger */}
          <section className="rounded-xl border border-flow-border bg-white p-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <div className="flex items-center gap-1.5 text-xs font-bold text-flow-ink">
                  <Zap className="h-3.5 w-3.5 text-amber-600" />
                  Bounded Ingestion Stress Proof
                </div>
                <p className="mt-0.5 text-[11px] text-flow-muted">
                  Enqueues 600 synthetic GPS pings (200 vehicles × 3 ticks) into{' '}
                  <code className="rounded bg-flow-surface px-1 py-0.5 text-[10px]">
                    TelemetryBatchWriter
                  </code>{' '}
                  and flushes as 1 compressed batch (safe for Railway free tier).
                </p>
              </div>
              <button
                type="button"
                disabled={burstPending}
                onClick={handleRunBurstTest}
                className="inline-flex items-center gap-1.5 rounded-lg bg-flow-ink px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 disabled:opacity-50"
              >
                <Zap className="h-3.5 w-3.5 text-amber-300" />
                {burstPending ? 'Running Burst...' : 'Run 200-Vehicle Burst Test'}
              </button>
            </div>

            {lastBurst && (
              <div className="mt-3 rounded-lg border border-emerald-200 bg-emerald-50/70 px-3.5 py-2.5 text-xs text-emerald-900">
                <div className="font-semibold">{lastBurst.summary}</div>
                <div className="mt-1 flex flex-wrap gap-3 text-[11px] text-emerald-800 tabular-nums">
                  <span>Vehicles: {lastBurst.vehicleCount}</span>
                  <span>Pings: {lastBurst.pingsEnqueued}</span>
                  <span>DB Batches: {lastBurst.batchesFlushed}</span>
                  <span>Elapsed: {lastBurst.elapsedMs}ms</span>
                </div>
              </div>
            )}
          </section>

          {/* Micrometer Counter Reference */}
          <section className="rounded-xl border border-flow-border-soft bg-flow-surface/50 px-4 py-3 text-[11px] text-flow-muted">
            <div className="font-semibold text-flow-ink-soft">
              Exposed Micrometer / Prometheus Metrics
            </div>
            <div className="mt-1.5 flex flex-wrap gap-1.5 font-mono text-[10px]">
              <span className="rounded border border-flow-border bg-white px-2 py-0.5">
                flow.telemetry.pings.received
              </span>
              <span className="rounded border border-flow-border bg-white px-2 py-0.5">
                flow.telemetry.db.batches.written
              </span>
              <span className="rounded border border-flow-border bg-white px-2 py-0.5">
                flow.ws.sessions.active
              </span>
              <span className="rounded border border-flow-border bg-white px-2 py-0.5">
                flow.api.latency.p95
              </span>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
