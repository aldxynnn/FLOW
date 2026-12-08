import { useEffect, useMemo, useState } from 'react';
import {
  Check,
  Compass,
  Copy,
  ExternalLink,
  Gauge,
  MapPin,
  RefreshCw,
  Smartphone,
  Wifi,
  X
} from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { pairPhoneSession } from '../../api/driverBridge';
import type { PairPhoneResponse, TripResponse } from '../../api/types';
import { useOpsStore } from '../../stores/opsStore';
import { PodVerificationBreakdownCard } from '../trips/PodVerificationBreakdownCard';

interface PairPhoneModalProps {
  open: boolean;
  onClose: () => void;
  activeTrips?: TripResponse[];
}

export function PairPhoneModal({ open, onClose, activeTrips = [] }: PairPhoneModalProps) {
  const bridgeSessions = useOpsStore((s) => s.bridgeSessions);
  const upsertBridgeSession = useOpsStore((s) => s.upsertBridgeSession);
  const addToast = useOpsStore((s) => s.addToast);

  const [paired, setPaired] = useState<PairPhoneResponse | null>(null);
  const [selectedTripId, setSelectedTripId] = useState<string>('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const liveSession = useMemo(() => {
    if (!paired) return null;
    return bridgeSessions.find((s) => s.sessionId === paired.sessionId) ?? null;
  }, [bridgeSessions, paired]);

  const generateSession = async (tripIdOverride?: number | null) => {
    setLoading(true);
    setError(null);
    setCopied(false);
    try {
      const result = await pairPhoneSession(
        tripIdOverride ? { tripId: tripIdOverride } : {}
      );
      setPaired(result);
      upsertBridgeSession({
        sessionId: result.sessionId,
        driverLabel: result.driverLabel,
        vehiclePlate: result.vehiclePlate,
        tripId: result.tripId,
        tripCode: result.tripCode,
        destinationName: result.destinationName,
        destinationLat: result.destinationLat,
        destinationLng: result.destinationLng,
        status: result.status,
        connectedAt: null,
        lastPingAt: null,
        latitude: null,
        longitude: null,
        heading: null,
        speedKmh: null,
        accuracyMeters: null,
        pingCount: 0,
        expiresAt: result.expiresAt,
        latestPodVerification: null
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to generate phone pairing token');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (open && !paired && !loading) {
      void generateSession(selectedTripId ? Number(selectedTripId) : null);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  const shareableUrl = paired
    ? `${window.location.origin}${paired.pairingPath}`
    : '';

  const status = liveSession?.status ?? paired?.status ?? 'WAITING';
  const statusLabel =
    status === 'STREAMING'
      ? 'Connected — Streaming GPS'
      : status === 'CONNECTED'
        ? 'Connected — Waiting for GPS'
        : status === 'DISCONNECTED'
          ? 'Disconnected'
          : 'Waiting for phone...';

  const statusTone =
    status === 'STREAMING' || status === 'CONNECTED'
      ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
      : status === 'DISCONNECTED'
        ? 'border-slate-200 bg-slate-100 text-slate-700'
        : 'border-amber-200 bg-amber-50 text-amber-800';

  const handleCopy = async () => {
    if (!shareableUrl) return;
    try {
      await navigator.clipboard.writeText(shareableUrl);
      setCopied(true);
      addToast('Driver bridge link copied to clipboard', 'success');
      setTimeout(() => setCopied(false), 2000);
    } catch {
      addToast('Copy failed — select the link manually', 'warning');
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Pair Your Phone Live"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4 backdrop-blur-[1px]"
    >
      <div className="max-h-[92vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-flow-border bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-flow-border px-5 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-flow-green-soft text-flow-green">
              <Smartphone className="h-5 w-5" />
            </div>
            <div>
              <h3 className="text-sm font-bold text-flow-ink">Pair Your Phone Live</h3>
              <p className="text-xs text-flow-muted">
                Instant Phone-as-a-Truck GPS &amp; Camera POD Bridge (30-min signed token)
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1.5 text-flow-muted transition hover:bg-flow-surface hover:text-flow-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="space-y-4 p-5">
          {activeTrips.length > 0 && (
            <div className="flex items-end gap-2">
              <div className="flex-1">
                <label
                  htmlFor="bridge-trip-select"
                  className="block text-[11px] font-semibold text-flow-muted"
                >
                  Optional: Link to Active Trip
                </label>
                <select
                  id="bridge-trip-select"
                  value={selectedTripId}
                  onChange={(e) => setSelectedTripId(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs text-flow-ink"
                >
                  <option value="">Standalone Demo Truck (Jakarta Logistics Hub)</option>
                  {activeTrips.map((t) => (
                    <option key={t.id} value={String(t.id)}>
                      {t.code} • {t.vehiclePlate} ({t.destination})
                    </option>
                  ))}
                </select>
              </div>
              <button
                type="button"
                disabled={loading}
                onClick={() => void generateSession(selectedTripId ? Number(selectedTripId) : null)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-3 py-1.5 text-xs font-semibold text-flow-ink transition hover:border-flow-green hover:bg-flow-surface disabled:opacity-50"
              >
                <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
                New QR
              </button>
            </div>
          )}

          {error && (
            <div className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-700">
              {error}
            </div>
          )}

          {loading && !paired ? (
            <div className="rounded-xl border border-flow-border-soft bg-flow-surface p-10 text-center text-xs text-flow-muted">
              Generating signed pairing token...
            </div>
          ) : paired ? (
            <>
              <div className="flex flex-col items-center rounded-xl border border-flow-border-soft bg-flow-surface p-5">
                <div className={`mb-3 inline-flex items-center gap-2 rounded-full border px-3 py-1 text-xs font-bold ${statusTone}`}>
                  <Wifi className="h-3.5 w-3.5" />
                  <span data-testid="bridge-connection-status">{statusLabel}</span>
                </div>

                <div className="rounded-xl border border-flow-border bg-white p-3.5 shadow-2xs">
                  <QRCodeSVG
                    value={shareableUrl}
                    size={184}
                    level="M"
                    bgColor="#ffffff"
                    fgColor="#0f172a"
                  />
                </div>

                <div className="mt-3 text-center">
                  <div className="text-xs font-bold text-flow-ink">
                    {paired.vehiclePlate} • {paired.driverLabel}
                  </div>
                  <div className="mt-0.5 text-[11px] text-flow-muted">
                    Destination: {paired.destinationName}
                  </div>
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <input
                  type="text"
                  readOnly
                  value={shareableUrl}
                  aria-label="Shareable driver bridge URL"
                  className="min-w-0 flex-1 rounded-lg border border-flow-border bg-flow-surface px-3 py-2 font-mono text-[11px] text-flow-ink"
                />
                <button
                  type="button"
                  onClick={() => void handleCopy()}
                  className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-3 py-2 text-xs font-semibold text-flow-ink transition hover:border-flow-green"
                >
                  {copied ? <Check className="h-3.5 w-3.5 text-flow-green" /> : <Copy className="h-3.5 w-3.5" />}
                  {copied ? 'Copied' : 'Copy'}
                </button>
                <a
                  href={paired.pairingPath}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1 rounded-lg bg-flow-green px-3 py-2 text-xs font-semibold text-white transition hover:bg-flow-green-dark"
                >
                  <ExternalLink className="h-3.5 w-3.5" />
                  Open
                </a>
              </div>

              {liveSession && liveSession.latitude !== null && liveSession.longitude !== null && (
                <div className="grid grid-cols-3 gap-2 rounded-xl border border-emerald-200 bg-emerald-50/50 p-3 text-xs">
                  <div>
                    <div className="flex items-center gap-1 text-[10px] font-medium text-flow-muted">
                      <MapPin className="h-3 w-3 text-flow-green" />
                      GPS Lock
                    </div>
                    <div className="mt-0.5 font-mono text-[11px] font-bold text-flow-ink tabular-nums">
                      {liveSession.latitude.toFixed(4)}, {liveSession.longitude.toFixed(4)}
                    </div>
                  </div>
                  <div>
                    <div className="flex items-center gap-1 text-[10px] font-medium text-flow-muted">
                      <Gauge className="h-3 w-3 text-flow-green" />
                      Speed
                    </div>
                    <div className="mt-0.5 font-bold text-flow-ink tabular-nums">
                      {(liveSession.speedKmh ?? 0).toFixed(1)} km/h
                    </div>
                  </div>
                  <div>
                    <div className="flex items-center gap-1 text-[10px] font-medium text-flow-muted">
                      <Compass className="h-3 w-3 text-flow-green" />
                      Heading / Pings
                    </div>
                    <div className="mt-0.5 font-bold text-flow-ink tabular-nums">
                      {Math.round(liveSession.heading ?? 0)}° • {liveSession.pingCount}
                    </div>
                  </div>
                </div>
              )}

              {liveSession?.latestPodVerification && (
                <PodVerificationBreakdownCard
                  verification={liveSession.latestPodVerification}
                  compact
                />
              )}
            </>
          ) : null}
        </div>
      </div>
    </div>
  );
}
