import { Compass, Info, MapPin, Navigation } from 'lucide-react';
import type { TripResponse } from '../../api/types';
import { getGpsSignalStatus } from '../../lib/gps';
import { formatTimestamp } from '../../lib/format';

interface MapFallback2DProps {
  trips: TripResponse[];
  selectedTripId?: number | null;
  onSelectTrip?: (tripId: number) => void;
  heightClassName?: string;
  reason?: string;
}

/**
 * Clean Ceramic Diorama 2D operations canvas & telemetry list used automatically when WebGL
 * is unavailable (headless browsers, restricted corporate laptops, or GPU context loss).
 */
export function MapFallback2D({
  trips,
  selectedTripId,
  onSelectTrip,
  heightClassName = 'h-[380px]',
  reason
}: MapFallback2DProps) {
  const safeTrips = Array.isArray(trips) ? trips : [];
  const activeWithCoords = safeTrips.filter(
    (t) =>
      t &&
      t.status === 'IN_PROGRESS' &&
      typeof t.latitude === 'number' &&
      typeof t.longitude === 'number' &&
      Number.isFinite(t.latitude) &&
      Number.isFinite(t.longitude)
  );

  const lats = activeWithCoords.map((t) => t.latitude as number);
  const lngs = activeWithCoords.map((t) => t.longitude as number);
  const minLat = lats.length > 0 ? Math.min(...lats) : -6.28;
  const maxLat = lats.length > 0 ? Math.max(...lats) : -6.1;
  const minLng = lngs.length > 0 ? Math.min(...lngs) : 106.78;
  const maxLng = lngs.length > 0 ? Math.max(...lngs) : 107.16;
  const latSpan = Math.max(0.02, maxLat - minLat);
  const lngSpan = Math.max(0.02, maxLng - minLng);

  const project = (lat: number, lng: number) => ({
    x: 14 + ((lng - minLng) / lngSpan) * 72,
    y: 84 - ((lat - minLat) / latSpan) * 68
  });

  const nowMs = Date.now();

  return (
    <div
      data-testid="map-fallback-2d"
      className={`diorama-card flex flex-col overflow-hidden ${heightClassName}`}
    >
      <div className="flex items-center justify-between gap-2 border-b border-diorama-border bg-diorama-canvas px-4 py-2 text-xs text-diorama-ink-soft">
        <div className="flex min-w-0 items-center gap-2">
          <Info className="h-3.5 w-3.5 shrink-0 text-diorama-coral-ink" />
          <span className="truncate font-semibold text-diorama-ink">
            2D Operations View — WebGL map renderer unavailable
          </span>
        </div>
        <span
          title={reason}
          className="shrink-0 rounded-full border border-diorama-border bg-diorama-surface px-2.5 py-0.5 text-xs font-semibold uppercase tracking-wide text-diorama-muted"
        >
          Fallback Mode
        </span>
      </div>

      <div className="grid min-h-0 flex-1 grid-cols-1 md:grid-cols-[minmax(0,1.15fr)_minmax(0,1fr)]">
        <div className="relative flex items-center justify-center border-b border-diorama-divider bg-diorama-canvas p-4 md:border-b-0 md:border-r">
          <svg
            viewBox="0 0 100 100"
            preserveAspectRatio="none"
            className="h-full max-h-[300px] w-full"
            aria-label="2D fleet coordinate plot"
          >
            <g stroke="var(--color-diorama-border)" strokeWidth="0.45" strokeDasharray="1.5 1.5">
              <line x1="25" y1="0" x2="25" y2="100" />
              <line x1="50" y1="0" x2="50" y2="100" />
              <line x1="75" y1="0" x2="75" y2="100" />
              <line x1="0" y1="25" x2="100" y2="25" />
              <line x1="0" y1="50" x2="100" y2="50" />
              <line x1="0" y1="75" x2="100" y2="75" />
            </g>
            {activeWithCoords.map((trip) => {
              const { x, y } = project(trip.latitude as number, trip.longitude as number);
              const signal = getGpsSignalStatus(trip, nowMs);
              const fill =
                signal.state === 'stale'
                  ? 'var(--color-diorama-amber)'
                  : signal.state === 'no-signal'
                    ? 'var(--color-diorama-danger)'
                    : 'var(--color-diorama-coral)';
              const isSelected = trip.id === selectedTripId;
              return (
                <g
                  key={trip.id}
                  onClick={() => onSelectTrip?.(trip.id)}
                  className="cursor-pointer"
                >
                  {isSelected && (
                    <circle cx={x} cy={y} r="6" fill={fill} fillOpacity="0.2" />
                  )}
                  <circle
                    cx={x}
                    cy={y}
                    r={isSelected ? '3.6' : '2.8'}
                    fill={fill}
                    stroke="var(--color-diorama-surface)"
                    strokeWidth="0.9"
                  />
                  <text
                    x={x}
                    y={y - 4.8}
                    textAnchor="middle"
                    fontSize="3.3"
                    fontWeight="700"
                    fill="var(--color-diorama-ink)"
                  >
                    {trip.code}
                  </text>
                </g>
              );
            })}
          </svg>
          {activeWithCoords.length === 0 && (
            <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center text-center text-xs text-diorama-muted">
              <Compass className="mb-1.5 h-5 w-5 text-diorama-muted" />
              <span>No active GPS beacons to plot</span>
            </div>
          )}
        </div>

        <div className="flex min-h-0 flex-col overflow-y-auto bg-diorama-surface p-3.5">
          <div className="mb-2 flex items-center justify-between text-xs font-bold uppercase tracking-wide text-diorama-muted">
            <span>Live Telemetry Units</span>
            <span className="diorama-mono">{activeWithCoords.length}</span>
          </div>
          {activeWithCoords.length === 0 ? (
            <div className="diorama-tile flex flex-1 items-center justify-center border border-dashed border-diorama-border p-4 text-center text-xs text-diorama-muted">
              Active trips with GPS coordinates will appear here in real time.
            </div>
          ) : (
            <div className="space-y-2">
              {activeWithCoords.map((trip) => {
                const signal = getGpsSignalStatus(trip, nowMs);
                const dotColor =
                  signal.state === 'stale'
                    ? 'bg-diorama-amber'
                    : signal.state === 'no-signal'
                      ? 'bg-diorama-danger'
                      : 'bg-diorama-coral';
                const isSelected = trip.id === selectedTripId;
                return (
                  <button
                    key={trip.id}
                    type="button"
                    onClick={() => onSelectTrip?.(trip.id)}
                    className={`diorama-tile w-full border p-3 text-left ${
                      isSelected
                        ? 'border-diorama-coral bg-diorama-apricot'
                        : 'border-diorama-border bg-diorama-surface hover:bg-diorama-canvas'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="inline-flex items-center gap-1.5 text-xs font-bold text-diorama-ink">
                        <span className={`h-2 w-2 rounded-full ${dotColor}`} />
                        {trip.code}
                      </span>
                      <span className="diorama-mono text-xs font-semibold text-diorama-coral-ink">
                        {trip.vehiclePlate}
                      </span>
                    </div>
                    <div className="mt-1 flex items-center gap-1 text-xs text-diorama-ink-soft">
                      <Navigation className="h-3 w-3 shrink-0 text-diorama-muted" />
                      <span className="truncate">
                        {trip.origin} → {trip.destination}
                      </span>
                    </div>
                    <div className="diorama-mono mt-1 flex items-center justify-between text-xs text-diorama-muted">
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="h-3 w-3 text-diorama-coral-ink" />
                        {(trip.latitude as number).toFixed(4)},{' '}
                        {(trip.longitude as number).toFixed(4)}
                      </span>
                      <span>{formatTimestamp(trip.lastLocationAt)}</span>
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
