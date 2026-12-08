import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Camera,
  CloudOff,
  Compass,
  Gauge,
  MapPin,
  Navigation,
  Play,
  RefreshCw,
  Square,
  Truck,
  Wifi
} from 'lucide-react';
import {
  buildDriverBridgeWsUrl,
  disconnectBridgeSession,
  getLiveBridgeSession,
  sendBridgeTelemetry,
  sendBridgeTelemetryBatch,
  submitBridgePod
} from '../../api/driverBridge';
import type {
  DriverBridgeSessionSnapshot,
  DriverBridgeTelemetryRequest,
  PodVerificationResponse
} from '../../api/types';
import { PodVerificationBreakdownCard } from '../trips/PodVerificationBreakdownCard';

interface DriverLivePageProps {
  token: string;
}

interface TelemetryReadout {
  latitude: number;
  longitude: number;
  heading: number | null;
  speedKmh: number | null;
  accuracyMeters: number | null;
  capturedAt: string;
}

function getQueueStorageKey(token: string): string {
  return `flow.bridge.queue.${token.slice(0, 16)}`;
}

function loadQueuedPings(token: string): DriverBridgeTelemetryRequest[] {
  try {
    const raw = window.localStorage.getItem(getQueueStorageKey(token));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? (parsed as DriverBridgeTelemetryRequest[]) : [];
  } catch {
    return [];
  }
}

function saveQueuedPings(token: string, queue: DriverBridgeTelemetryRequest[]): void {
  try {
    if (queue.length === 0) {
      window.localStorage.removeItem(getQueueStorageKey(token));
    } else {
      window.localStorage.setItem(getQueueStorageKey(token), JSON.stringify(queue.slice(-100)));
    }
  } catch {
    // Ignore storage quota errors
  }
}

export function DriverLivePage({ token }: DriverLivePageProps) {
  const [session, setSession] = useState<DriverBridgeSessionSnapshot | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const [streaming, setStreaming] = useState(false);
  const [wsConnected, setWsConnected] = useState(false);
  const [isOnline, setIsOnline] = useState(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  const [telemetry, setTelemetry] = useState<TelemetryReadout | null>(null);
  const [sentCount, setSentCount] = useState(0);
  const [gpsError, setGpsError] = useState<string | null>(null);
  const [offlineQueue, setOfflineQueue] = useState<DriverBridgeTelemetryRequest[]>(() =>
    loadQueuedPings(token)
  );
  const [flushingQueue, setFlushingQueue] = useState(false);

  // Camera POD state
  const [recipientName, setRecipientName] = useState('');
  const [podNotes, setPodNotes] = useState('');
  const [podFile, setPodFile] = useState<File | null>(null);
  const [podSubmitting, setPodSubmitting] = useState(false);
  const [podError, setPodError] = useState<string | null>(null);
  const [podVerification, setPodVerification] = useState<PodVerificationResponse | null>(null);

  const wsRef = useRef<WebSocket | null>(null);
  const watchIdRef = useRef<number | null>(null);
  const cameraInputRef = useRef<HTMLInputElement | null>(null);
  const queueRef = useRef<DriverBridgeTelemetryRequest[]>(offlineQueue);
  const flushingRef = useRef(false);

  useEffect(() => {
    queueRef.current = offlineQueue;
    saveQueuedPings(token, offlineQueue);
  }, [offlineQueue, token]);

  // Hydrate paired session from signed token
  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setLoadError(null);
    getLiveBridgeSession(token)
      .then((snap) => {
        if (!cancelled) {
          setSession(snap);
          if (snap.latestPodVerification) {
            setPodVerification(snap.latestPodVerification);
          }
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setLoadError(
            err instanceof Error
              ? err.message
              : 'Pairing link is invalid or has expired.'
          );
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [token]);

  const flushOfflineQueue = useCallback(async () => {
    const pending = queueRef.current;
    if (pending.length === 0 || flushingRef.current) return;
    if (typeof navigator !== 'undefined' && !navigator.onLine) return;

    flushingRef.current = true;
    setFlushingQueue(true);
    try {
      const ack = await sendBridgeTelemetryBatch(token, pending);
      setOfflineQueue([]);
      setSentCount((prev) => prev + ack.acceptedCount);
    } catch {
      // Keep items in queue for next retry
    } finally {
      flushingRef.current = false;
      setFlushingQueue(false);
    }
  }, [token]);

  // Listen to browser online/offline transitions and flush queue on reconnect
  useEffect(() => {
    const handleOnline = () => {
      setIsOnline(true);
      void flushOfflineQueue();
    };
    const handleOffline = () => {
      setIsOnline(false);
    };
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, [flushOfflineQueue]);

  // Open dedicated low-latency WebSocket when session is valid
  useEffect(() => {
    if (!session) return;
    let closedByCleanup = false;

    const connectWs = () => {
      try {
        const ws = new WebSocket(buildDriverBridgeWsUrl(token));
        ws.onopen = () => {
          if (!closedByCleanup) {
            setWsConnected(true);
            void flushOfflineQueue();
          }
        };
        ws.onclose = () => {
          if (!closedByCleanup) setWsConnected(false);
        };
        ws.onerror = () => {
          if (!closedByCleanup) setWsConnected(false);
        };
        wsRef.current = ws;
      } catch {
        setWsConnected(false);
      }
    };

    connectWs();
    return () => {
      closedByCleanup = true;
      wsRef.current?.close();
      wsRef.current = null;
    };
  }, [session, token, flushOfflineQueue]);

  const pushTelemetryPing = useCallback(
    async (ping: DriverBridgeTelemetryRequest) => {
      const enriched: DriverBridgeTelemetryRequest = {
        ...ping,
        idempotencyKey:
          ping.idempotencyKey ??
          `pwa-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
        capturedAt: ping.capturedAt ?? new Date().toISOString()
      };

      setTelemetry({
        latitude: enriched.latitude,
        longitude: enriched.longitude,
        heading: enriched.heading ?? null,
        speedKmh: enriched.speedKmh ?? null,
        accuracyMeters: enriched.accuracyMeters ?? null,
        capturedAt: enriched.capturedAt!
      });

      if (typeof navigator !== 'undefined' && !navigator.onLine) {
        setOfflineQueue((prev) => [...prev, enriched]);
        return;
      }

      const ws = wsRef.current;
      if (ws && ws.readyState === WebSocket.OPEN) {
        try {
          ws.send(JSON.stringify(enriched));
          setSentCount((prev) => prev + 1);
          return;
        } catch {
          // Fall through to REST
        }
      }

      try {
        await sendBridgeTelemetry(token, enriched);
        setSentCount((prev) => prev + 1);
      } catch {
        setOfflineQueue((prev) => [...prev, enriched]);
      }
    },
    [token]
  );

  const stopStreaming = useCallback(() => {
    if (watchIdRef.current !== null && navigator.geolocation) {
      navigator.geolocation.clearWatch(watchIdRef.current);
      watchIdRef.current = null;
    }
    setStreaming(false);
    void disconnectBridgeSession(token).catch(() => {
      // ignore disconnect errors when offline
    });
  }, [token]);

  const startStreaming = useCallback(() => {
    setGpsError(null);
    if (!navigator.geolocation) {
      setGpsError('Geolocation is not supported by this browser. Use "Send Test GPS Ping" below.');
      return;
    }

    setStreaming(true);
    watchIdRef.current = navigator.geolocation.watchPosition(
      (position) => {
        setGpsError(null);
        const speedMs = position.coords.speed;
        const speedKmh =
          typeof speedMs === 'number' && Number.isFinite(speedMs) && speedMs >= 0
            ? Number((speedMs * 3.6).toFixed(1))
            : 0;
        const heading =
          typeof position.coords.heading === 'number' && Number.isFinite(position.coords.heading)
            ? position.coords.heading
            : 0;
        void pushTelemetryPing({
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          heading,
          speedKmh,
          accuracyMeters: position.coords.accuracy
        });
      },
      (err) => {
        setGpsError(err.message || 'Unable to acquire GPS fix. Check location permissions.');
      },
      {
        enableHighAccuracy: true,
        maximumAge: 1000,
        timeout: 10000
      }
    );
  }, [pushTelemetryPing]);

  useEffect(() => {
    return () => {
      if (watchIdRef.current !== null && navigator.geolocation) {
        navigator.geolocation.clearWatch(watchIdRef.current);
      }
    };
  }, []);

  const handleSimulatedPing = () => {
    const baseLat = session?.destinationLat ?? -6.2088;
    const baseLng = session?.destinationLng ?? 106.8456;
    const jitterLat = (Math.random() - 0.5) * 0.0008;
    const jitterLng = (Math.random() - 0.5) * 0.0008;
    void pushTelemetryPing({
      latitude: Number((baseLat + jitterLat).toFixed(6)),
      longitude: Number((baseLng + jitterLng).toFixed(6)),
      heading: Math.round(Math.random() * 359),
      speedKmh: Number((28 + Math.random() * 24).toFixed(1)),
      accuracyMeters: 6.5
    });
  };

  const handlePodSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setPodError(null);
    if (!podFile) {
      setPodError('Tap "Capture POD Photo" to take a live delivery photo first.');
      return;
    }
    const cleanRecipient = recipientName.trim();
    if (!cleanRecipient) {
      setPodError('Enter recipient name before submitting POD.');
      return;
    }

    setPodSubmitting(true);
    try {
      const cameraMetadata = `facing=environment;file=${podFile.name};type=${podFile.type};size=${podFile.size};ts=${Date.now()}`;
      const result = await submitBridgePod(token, {
        recipientName: cleanRecipient,
        notes: podNotes.trim() || undefined,
        latitude: telemetry?.latitude ?? session?.destinationLat ?? null,
        longitude: telemetry?.longitude ?? session?.destinationLng ?? null,
        captureSource: 'PWA_CAMERA_BRIDGE',
        cameraMetadata,
        photo: podFile
      });
      setPodVerification(result);
      setPodFile(null);
    } catch (err) {
      setPodError(
        err instanceof Error ? err.message : 'Unable to upload POD photo. Retry when online.'
      );
    } finally {
      setPodSubmitting(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-flow-surface p-6">
        <div className="w-full max-w-md rounded-2xl border border-flow-border bg-white p-6 text-center shadow-xs">
          <div className="text-sm font-bold text-flow-ink">Connecting Phone-as-a-Truck...</div>
          <p className="mt-1 text-xs text-flow-muted">Verifying signed pairing token.</p>
        </div>
      </div>
    );
  }

  if (loadError || !session) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-flow-surface p-6">
        <div className="w-full max-w-md rounded-2xl border border-red-200 bg-white p-6 text-center shadow-xs">
          <AlertTriangle className="mx-auto h-8 w-8 text-red-600" />
          <h1 className="mt-3 text-base font-bold text-flow-ink">Pairing Link Unavailable</h1>
          <p className="mt-1 text-xs text-flow-muted">
            {loadError ?? 'This pairing session has expired. Ask Dispatch for a fresh QR code.'}
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-flow-surface px-4 pb-8 pt-5 text-flow-ink">
      <div className="mx-auto max-w-md space-y-4">
        {/* Header */}
        <header className="rounded-2xl border border-flow-border bg-white p-4 shadow-2xs">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-2.5">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-flow-green text-white">
                <Truck className="h-5 w-5" />
              </div>
              <div>
                <div className="text-sm font-bold text-flow-ink">FLOW Driver Live</div>
                <div className="text-[11px] text-flow-muted">
                  {session.vehiclePlate} • {session.driverLabel}
                </div>
              </div>
            </div>
            <span
              className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[10px] font-bold ${
                !isOnline
                  ? 'border-amber-200 bg-amber-50 text-amber-800'
                  : wsConnected || streaming
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                    : 'border-slate-200 bg-slate-100 text-slate-700'
              }`}
            >
              {!isOnline ? <CloudOff className="h-3 w-3" /> : <Wifi className="h-3 w-3" />}
              {!isOnline ? 'Offline' : wsConnected ? 'Live Link' : 'REST Link'}
            </span>
          </div>
          <div className="mt-2.5 flex items-center justify-between gap-2 border-t border-flow-border-soft pt-2 text-[11px] text-flow-muted">
            <span className="min-w-0 truncate">Target: {session.destinationName}</span>
            <span className="shrink-0 font-mono tabular-nums">{session.sessionId}</span>
          </div>
        </header>

        {/* Offline Retry Queue Banner */}
        {offlineQueue.length > 0 && (
          <div
            data-testid="offline-queue-banner"
            className="flex items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-900"
          >
            <div className="flex items-center gap-2">
              <CloudOff className="h-4 w-4 shrink-0 text-amber-700" />
              <span className="tabular-nums">
                <strong>{offlineQueue.length}</strong> GPS ping{offlineQueue.length === 1 ? '' : 's'} queued offline
              </span>
            </div>
            <button
              type="button"
              disabled={!isOnline || flushingQueue}
              onClick={() => void flushOfflineQueue()}
              className="inline-flex items-center gap-1 rounded-lg border border-amber-300 bg-white px-2.5 py-1 text-[11px] font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50"
            >
              <RefreshCw className={`h-3 w-3 ${flushingQueue ? 'animate-spin' : ''}`} />
              Retry
            </button>
          </div>
        )}

        {/* GPS Streaming Control & Telemetry Readout */}
        <section className="rounded-2xl border border-flow-border bg-white p-4 shadow-2xs">
          <div className="flex items-center justify-between">
            <h2 className="text-xs font-bold uppercase tracking-wide text-flow-ink">
              Live GPS Telemetry
            </h2>
            <span className="text-[11px] font-semibold text-flow-muted tabular-nums">
              {sentCount} ping{sentCount === 1 ? '' : 's'} sent
            </span>
          </div>

          <div className="mt-3 flex gap-2">
            {!streaming ? (
              <button
                type="button"
                onClick={startStreaming}
                className="flex flex-1 items-center justify-center gap-2 rounded-xl bg-flow-green px-4 py-3 text-sm font-bold text-white transition hover:bg-flow-green-dark"
              >
                <Play className="h-4 w-4" />
                Start Live GPS
              </button>
            ) : (
              <button
                type="button"
                onClick={stopStreaming}
                className="flex flex-1 items-center justify-center gap-2 rounded-xl bg-red-600 px-4 py-3 text-sm font-bold text-white transition hover:bg-red-700"
              >
                <Square className="h-4 w-4" />
                Stop Streaming
              </button>
            )}
            <button
              type="button"
              onClick={handleSimulatedPing}
              title="Send a single GPS ping near destination for desktop/indoor testing"
              className="inline-flex items-center justify-center gap-1 rounded-xl border border-flow-border bg-flow-surface px-3 py-3 text-xs font-semibold text-flow-ink transition hover:border-flow-green"
            >
              <Navigation className="h-3.5 w-3.5 text-flow-green" />
              Test Ping
            </button>
          </div>

          {gpsError && (
            <div className="mt-2.5 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-[11px] text-amber-800">
              {gpsError}
            </div>
          )}

          <div className="mt-3 grid grid-cols-3 gap-2">
            <div className="rounded-xl border border-flow-border-soft bg-flow-surface p-2.5">
              <div className="flex items-center gap-1 text-[10px] font-medium text-flow-muted">
                <MapPin className="h-3 w-3 text-flow-green" />
                Coords
              </div>
              <div className="mt-1 font-mono text-[11px] font-bold leading-tight text-flow-ink tabular-nums">
                {telemetry ? (
                  <>
                    <span className="block">{telemetry.latitude.toFixed(4)}</span>
                    <span className="block text-flow-ink-soft">
                      {telemetry.longitude.toFixed(4)}
                    </span>
                  </>
                ) : (
                  '—'
                )}
              </div>
            </div>
            <div className="rounded-xl border border-flow-border-soft bg-flow-surface p-2.5">
              <div className="flex items-center gap-1 text-[10px] font-medium text-flow-muted">
                <Gauge className="h-3 w-3 text-flow-green" />
                Speed
              </div>
              <div className="mt-1 text-sm font-bold text-flow-ink tabular-nums">
                {telemetry?.speedKmh !== null && telemetry?.speedKmh !== undefined
                  ? `${telemetry.speedKmh.toFixed(1)} km/h`
                  : '0.0 km/h'}
              </div>
            </div>
            <div className="rounded-xl border border-flow-border-soft bg-flow-surface p-2.5">
              <div className="flex items-center gap-1 text-[10px] font-medium text-flow-muted">
                <Compass className="h-3 w-3 text-flow-green" />
                Heading
              </div>
              <div className="mt-1 text-sm font-bold text-flow-ink tabular-nums">
                {telemetry?.heading !== null && telemetry?.heading !== undefined
                  ? `${Math.round(telemetry.heading)}°`
                  : '—'}
              </div>
            </div>
          </div>
        </section>

        {/* Camera-Only Anti-Fraud POD Capture */}
        <section className="rounded-2xl border border-flow-border bg-white p-4 shadow-2xs">
          <h2 className="text-xs font-bold uppercase tracking-wide text-flow-ink">
            Anti-Fraud Camera POD
          </h2>
          <p className="mt-0.5 text-[11px] text-flow-muted">
            Verified via Geo-Lock (≤150m), MIME/EXIF Integrity, and Gemini Vision AI.
          </p>

          <form onSubmit={handlePodSubmit} className="mt-3 space-y-3">
            <div>
              <label
                htmlFor="pod-recipient"
                className="block text-[11px] font-semibold text-flow-ink-soft"
              >
                Recipient Name
              </label>
              <input
                id="pod-recipient"
                type="text"
                required
                value={recipientName}
                onChange={(e) => setRecipientName(e.target.value)}
                placeholder="e.g., Budi Santoso (Warehouse Lead)"
                className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
              />
            </div>

            <div>
              <label
                htmlFor="pod-notes"
                className="block text-[11px] font-semibold text-flow-ink-soft"
              >
                Delivery Notes (Optional)
              </label>
              <input
                id="pod-notes"
                type="text"
                value={podNotes}
                onChange={(e) => setPodNotes(e.target.value)}
                placeholder="e.g., 12 sealed cartons received at Bay 3"
                className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
              />
            </div>

            <input
              ref={cameraInputRef}
              data-testid="pod-camera-input"
              type="file"
              accept="image/*"
              capture="environment"
              onChange={(e) => {
                const file = e.target.files?.[0] ?? null;
                setPodFile(file);
                setPodError(null);
              }}
              className="hidden"
            />

            <button
              type="button"
              onClick={() => cameraInputRef.current?.click()}
              className="flex w-full items-center justify-center gap-2 rounded-xl border-2 border-dashed border-flow-green/60 bg-flow-green-soft/40 px-4 py-3 text-xs font-bold text-flow-green-dark transition hover:bg-flow-green-soft"
            >
              <Camera className="h-4 w-4 shrink-0" />
              <span className="truncate">
                {podFile ? `Captured: ${podFile.name}` : 'Capture POD Photo (Camera Only)'}
              </span>
            </button>

            {podError && (
              <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-[11px] text-red-700">
                {podError}
              </div>
            )}

            <button
              type="submit"
              disabled={podSubmitting || !podFile}
              className="w-full rounded-xl bg-slate-900 px-4 py-3 text-xs font-bold text-white transition hover:bg-slate-800 disabled:opacity-50"
            >
              {podSubmitting ? 'Running 3-Layer Vision Audit...' : 'Submit & Audit POD'}
            </button>
          </form>
        </section>

        {podVerification && (
          <PodVerificationBreakdownCard verification={podVerification} compact />
        )}
      </div>
    </div>
  );
}
