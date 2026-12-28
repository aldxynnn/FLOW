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
 * Clean 2D operations canvas & telemetry list used automatically when WebGL
 * is unavailable (headless browsers, restricted corporate laptops, or GPU context loss).
 */
export function MapFallback2D({
  trips,
  selectedTripId,
  onSelectTrip,
  heightClassName = 'h-[380px]',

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

  // Project active coordinates into a normalized 2D SVG radar grid (0..100).
  const lats = activeWithCoords.map((t) => t.latitude as number);
  const lngs = activeWithCoords.map((t) => t.longitude as number);
  const minLat = lats.length > 0 ? Math.min(...lats) : -6.25;
  const maxLat = lats.length > 0 ? Math.max(...lats) : -6.1;
  const minLng = lngs.length > 0 ? Math.min(...lngs) : 106.75;
  const maxLng = lngs.length > 0 ? Math.max(...lngs) : 106.95;
  const latSpan = Math.max(0.02, maxLat - minLat);
  const lngSpan = Math.max(0.02, maxLng - minLng);

  const project = (lat: number, lng: number) => {
    const x = 14 + ((lng - minLng) / lngSpan) * 72;
    const y = 84 - ((lat - minLat) / latSpan) * 68;
    return { x, y };
  };

  const nowMs = Date.now();

  return (
    <div
      data-testid="map-fallback-2d"
      className={`flex flex-col overflow-hidden rounded-xl border border-flow-border bg-white ${heightClassName}`}
    >
      <div className="flex items-center justify-between gap-2 border-b border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
        <div className="flex items-center gap-2 min-w-0">
          <Info className="h-3.5 w-3.5 shrink-0 text-slate-500" />
          <span className="truncate font-medium text-slate-700">
            Fleet positions
          </span>
        </div>
        <span
          title="Showing the latest coordinates instead of a street map"
          className="shrink-0 rounded border border-slate-200 bg-white px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-slate-500"
        >
          Map unavailable
        </span>
      </div>

      <div className="grid min-h-0 flex-1 grid-cols-1 md:grid-cols-[minmax(0,1.15fr)_minmax(0,1fr)]">
        {/* 2D coordinate grid */}
        <div className="relative flex items-center justify-center border-b border-slate-100 bg-flow-bg p-3 md:border-b-0 md:border-r">
          <svg
            viewBox="0 0 100 100"
            preserveAspectRatio="none"
            className="h-full w-full max-h-[260px]"
            aria-label="2D fleet coordinate plot"
          >
            <g stroke="#CBD5E1" strokeWidth="0.35" strokeDasharray="1.5 1.5">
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
                  ? '#9a5800'
                  : signal.state === 'no-signal'
                    ? '#b42318'
                    : '#026aa2';
              const isSelected = trip.id === selectedTripId;
              return (
                <g
                  key={trip.id}
                  onClick={() => onSelectTrip?.(trip.id)}
                  className="cursor-pointer"
                >
                  {isSelected && (
                    <circle cx={x} cy={y} r="5.5" fill={fill} fillOpacity="0.18" />
                  )}
                  <circle
                    cx={x}
                    cy={y}
                    r={isSelected ? '3.4' : '2.6'}
                    fill={fill}
                    stroke="#ffffff"
                    strokeWidth="0.8"
                  />
                  <text
                    x={x}
                    y={y - 4.2}
                    textAnchor="middle"
                    fontSize="3.2"
                    fontWeight="600"
                    fill="#0F172A"
                  >
                    {trip.code}
                  </text>
                </g>
              );
            })}
          </svg>
          {activeWithCoords.length === 0 && (
            <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center text-center text-xs text-slate-500">
              <Compass className="mb-1.5 h-5 w-5 text-slate-400" />
              <span>No active GPS beacons to plot</span>
            </div>
          )}
        </div>

        {/* Interactive 2D telemetry list */}
        <div className="flex min-h-0 flex-col overflow-y-auto p-3">
          <div className="mb-2 flex items-center justify-between text-[11px] font-semibold uppercase tracking-wide text-slate-500">
            <span>Vehicles with GPS</span>
            <span className="tabular-nums">{activeWithCoords.length}</span>
          </div>
          {activeWithCoords.length === 0 ? (
            <div className="flex flex-1 items-center justify-center rounded-lg border border-dashed border-slate-200 p-4 text-center text-xs text-slate-500">
              Active trips with GPS coordinates will appear here in real time.
            </div>
          ) : (
            <div className="space-y-2">
              {activeWithCoords.map((trip) => {
                const signal = getGpsSignalStatus(trip, nowMs);
                const dotColor =
                  signal.state === 'stale'
                    ? 'bg-amber-500'
                    : signal.state === 'no-signal'
                      ? 'bg-red-600'
                      : 'bg-sky-700';
                const isSelected = trip.id === selectedTripId;
                return (
                  <button
                    key={trip.id}
                    type="button"
                    onClick={() => onSelectTrip?.(trip.id)}
                    className={`w-full rounded-lg border p-2.5 text-left transition-colors ${
                      isSelected
                        ? 'border-flow-signal bg-flow-signal-pale/50'
                        : 'border-slate-200 bg-white hover:border-slate-300 hover:bg-slate-50'
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-900">
                        <span className={`h-2 w-2 rounded-full ${dotColor}`} />
                        {trip.code}
                      </span>
                      <span className="text-[11px] font-medium text-slate-500">
                        {trip.vehiclePlate}
                      </span>
                    </div>
                    <div className="mt-1 flex items-center gap-1 text-[11px] text-slate-600">
                      <Navigation className="h-3 w-3 shrink-0 text-slate-400" />
                      <span className="truncate">
                        {trip.origin} → {trip.destination}
                      </span>
                    </div>
                    <div className="mt-1 flex items-center justify-between text-[11px] text-slate-500 tabular-nums">
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="h-3 w-3 text-slate-400" />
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
