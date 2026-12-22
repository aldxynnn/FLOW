import { useState } from 'react';
import { ArrowUpRight, FileCheck2, HelpCircle, MapPin, Route, Truck } from 'lucide-react';
import type { DriverSafetyScoreResponse, TripResponse } from '../../api/types';
import { formatRelativeAge } from '../../lib/format';
import { formatDistance, type TripGeoStats } from '../../lib/gps';
import { GpsSignalBadge } from '../common/GpsSignalBadge';

interface PopOutTruckCardProps {
  trip: TripResponse;
  vehicleModel?: string;
  safety?: DriverSafetyScoreResponse;
  geoStats?: TripGeoStats | null;
  distanceLabel?: string;
  distanceCaption?: string;
  nowMs: number;
  activeTrips?: TripResponse[];
  onSelectTrip?: (trip: TripResponse) => void;
  onInspectPod: () => void;
  onInspectRoute: () => void;
  onShareLive: () => void;
}

/**
 * Spatial Mission Inspector Rail docked beside the 3D/2D live fleet map.
 * Shows strictly real backend telemetry plus transparent Haversine progress calculation.
 */
export function PopOutTruckCard({
  trip,
  vehicleModel,
  safety,
  geoStats,
  distanceLabel = '—',
  distanceCaption = 'Tracked',
  nowMs,
  activeTrips = [],
  onSelectTrip,
  onInspectPod,
  onInspectRoute,
  onShareLive
}: PopOutTruckCardProps) {
  const [showFormula, setShowFormula] = useState(false);

  const safetyLabel =
    typeof safety?.safetyScore === 'number' ? `${safety.safetyScore}/100` : '—';
  const remainingLabel =
    trip.status === 'COMPLETED'
      ? 'Delivered'
      : trip.status === 'CANCELLED'
        ? 'Cancelled'
        : trip.etaMinutes > 0
          ? `${trip.etaMinutes} min`
          : '—';
  const displayTitle = vehicleModel || trip.vehiclePlate;

  const hasPinnedProgress =
    geoStats &&
    geoStats.progressPercent !== null &&
    geoStats.totalMeters !== null &&
    geoStats.remainingMeters !== null &&
    trip.status === 'IN_PROGRESS';

  const coveredMeters =
    hasPinnedProgress && geoStats.totalMeters !== null && geoStats.remainingMeters !== null
      ? Math.max(0, geoStats.totalMeters - geoStats.remainingMeters)
      : null;

  const statusPillClass =
    trip.status === 'IN_PROGRESS'
      ? 'bg-diorama-mint-soft text-diorama-mint-ink'
      : trip.status === 'ASSIGNED'
        ? 'bg-diorama-apricot text-diorama-coral-ink'
        : 'bg-diorama-canvas text-diorama-muted';

  return (
    <article
      data-testid="popout-truck-card"
      className="diorama-card flex h-full flex-col justify-between overflow-hidden"
    >
      {/* Calm Light Warm Ceramic Header */}
      <div className="border-b border-diorama-divider px-5 py-4">
        <div className="flex items-start justify-between gap-2">
          <div className="flex min-w-0 items-center gap-3">
            <div className="diorama-control flex h-9 w-9 shrink-0 items-center justify-center border border-diorama-border bg-diorama-canvas text-diorama-coral">
              <Truck className="h-[18px] w-[18px]" />
            </div>
            <div className="min-w-0">
              <h3 className="truncate text-base font-extrabold tracking-tight text-diorama-ink">
                {displayTitle}
              </h3>
              <p className="diorama-mono truncate text-xs text-diorama-muted">
                {trip.vehiclePlate} · {trip.driverUsername}
              </p>
            </div>
          </div>
          <span
            className={`diorama-mono shrink-0 rounded-full px-2.5 py-0.5 text-xs font-bold ${statusPillClass}`}
          >
            {trip.status === 'IN_PROGRESS' ? 'LIVE' : trip.status}
          </span>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
          <span className="diorama-mono truncate text-xs text-diorama-muted">
            {trip.code}
          </span>
          <GpsSignalBadge trip={trip} nowMs={nowMs} />
        </div>
      </div>

      {/* Flat Hairline-Divided Inspector Body (zero nested boxes) */}
      <div className="flex-1 divide-y divide-diorama-divider px-5">
        {/* Route Origin -> Destination Timeline */}
        <div className="space-y-2.5 py-4 text-xs">
          <div className="flex items-start gap-2.5">
            <span className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-diorama-mint text-xs font-extrabold text-diorama-surface">
              A
            </span>
            <div className="min-w-0">
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Origin
              </div>
              <div className="truncate font-semibold text-diorama-ink" title={trip.origin}>
                {trip.origin}
              </div>
            </div>
          </div>

          <div className="flex items-start gap-2.5 pt-1">
            <span className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-diorama-ink text-xs font-extrabold text-diorama-surface">
              B
            </span>
            <div className="min-w-0">
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Destination
              </div>
              <div
                className="truncate font-semibold text-diorama-ink"
                title={trip.destination}
              >
                {trip.destination}
              </div>
            </div>
          </div>
        </div>

        {/* Transparent Progress Breakdown (shows real Haversine math or honest unpinned explanation) */}
        <div className="py-4 text-xs">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 font-bold text-diorama-ink">
              <MapPin className="h-3.5 w-3.5 text-diorama-coral" />
              <span>Route Progress</span>
            </div>
            <button
              type="button"
              onClick={() => setShowFormula((v) => !v)}
              aria-expanded={showFormula}
              aria-label="How route progress is calculated"
              className="inline-flex items-center gap-1 text-xs font-semibold text-diorama-muted hover:text-diorama-ink"
            >
              <HelpCircle className="h-3.5 w-3.5" />
              <span>Formula</span>
            </button>
          </div>

          {hasPinnedProgress ? (
            <>
              <div className="mt-2 flex items-baseline justify-between gap-2">
                <span className="diorama-mono text-lg font-extrabold text-diorama-coral-ink">
                  {geoStats.progressPercent}%
                </span>
                <span className="diorama-mono text-xs text-diorama-muted">
                  {coveredMeters !== null ? formatDistance(coveredMeters) : '0 km'} /{' '}
                  {formatDistance(geoStats.totalMeters!)}
                </span>
              </div>
              <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-diorama-canvas">
                <div
                  className="h-full rounded-full bg-diorama-coral transition-[width] duration-300"
                  style={{ width: `${geoStats.progressPercent}%` }}
                />
              </div>
            </>
          ) : (
            <div className="mt-2 space-y-1">
              <div className="diorama-mono text-xs font-bold text-diorama-ink-soft">
                {trip.status === 'COMPLETED'
                  ? '100% · Delivered'
                  : trip.status === 'ASSIGNED'
                    ? '0% · Awaiting departure'
                    : 'GPS live · A/B pins not set'}
              </div>
              {trip.status === 'IN_PROGRESS' && (
                <p className="text-xs leading-relaxed text-diorama-muted">
                  Pin Origin &amp; Destination coordinates when creating a trip to measure exact %
                  distance covered.
                </p>
              )}
            </div>
          )}

          {showFormula && (
            <div className="diorama-control mt-2.5 border border-diorama-divider bg-diorama-canvas px-2.5 py-2 text-xs leading-relaxed text-diorama-ink-soft">
              <strong className="font-bold text-diorama-ink">How it works:</strong>{' '}
              <span className="diorama-mono">(A→B − GPS→B) ÷ A→B</span>. Compares straight-line
              distance remaining from the latest vehicle GPS ping against total pinned route
              distance.
            </div>
          )}
        </div>

        {/* Clean Hairline Telemetry Trio */}
        <div className="grid grid-cols-3 divide-x divide-diorama-divider py-3.5 text-center">
          <div className="px-2">
            <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
              ETA
            </div>
            <div className="diorama-mono mt-0.5 text-sm font-extrabold text-diorama-ink">
              {remainingLabel}
            </div>
          </div>

          <div className="px-2">
            <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
              {distanceCaption}
            </div>
            <div className="diorama-mono mt-0.5 text-sm font-extrabold text-diorama-ink">
              {distanceLabel}
            </div>
          </div>

          <div className="px-2">
            <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
              Safety
            </div>
            <div className="diorama-mono mt-0.5 text-sm font-extrabold text-diorama-ink">
              {safetyLabel}
            </div>
          </div>
        </div>

        {/* Quick Fleet Unit Switcher & Last Update */}
        <div className="space-y-2.5 py-3.5">
          {activeTrips.length > 1 && onSelectTrip && (
            <div className="space-y-1.5">
              <div className="text-xs font-semibold text-diorama-muted">
                Active units
              </div>
              <div className="flex flex-wrap gap-1.5">
                {activeTrips.slice(0, 4).map((candidate) => {
                  const selected = candidate.id === trip.id;
                  return (
                    <button
                      key={candidate.id}
                      type="button"
                      onClick={() => onSelectTrip(candidate)}
                      className={`diorama-mono rounded-full border px-2.5 py-1 text-xs font-bold ${
                        selected
                          ? 'border-diorama-coral bg-diorama-apricot text-diorama-coral-ink'
                          : 'border-diorama-border bg-diorama-canvas text-diorama-ink-soft hover:border-diorama-ink-soft'
                      }`}
                    >
                      {candidate.vehiclePlate}
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          <div className="diorama-mono text-xs text-diorama-muted">
            Last update: {formatRelativeAge(trip.lastLocationAt, nowMs)}
          </div>
        </div>
      </div>

      {/* Clear Action Footer */}
      <div className="space-y-2 border-t border-diorama-divider bg-diorama-canvas/40 px-5 py-4">
        <button
          type="button"
          onClick={onShareLive}
          className="diorama-dark-pill inline-flex w-full items-center justify-center gap-1.5 px-4 py-2.5 text-xs font-bold hover:bg-diorama-ink-soft"
        >
          <span>Open Customer Tracking</span>
          <ArrowUpRight className="h-3.5 w-3.5 text-diorama-coral" />
        </button>

        <div className="grid grid-cols-2 gap-2">
          <button
            type="button"
            onClick={onInspectRoute}
            className="diorama-control inline-flex items-center justify-center gap-1.5 border border-diorama-border bg-diorama-surface px-3 py-2 text-xs font-bold text-diorama-ink hover:bg-diorama-canvas"
          >
            <Route className="h-3.5 w-3.5 text-diorama-muted" />
            <span>Route</span>
          </button>

          <button
            type="button"
            onClick={onInspectPod}
            className="diorama-control inline-flex items-center justify-center gap-1.5 border border-diorama-border bg-diorama-surface px-3 py-2 text-xs font-bold text-diorama-ink hover:bg-diorama-canvas"
          >
            <FileCheck2 className="h-3.5 w-3.5 text-diorama-muted" />
            <span>Inspect POD</span>
          </button>
        </div>
      </div>
    </article>
  );
}
