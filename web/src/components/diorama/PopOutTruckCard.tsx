import { ArrowUpRight, FileCheck2, MapPin, Route, Truck } from 'lucide-react';
import type { DriverSafetyScoreResponse, TripResponse } from '../../api/types';
import { formatRelativeAge } from '../../lib/format';
import { GpsSignalBadge } from '../common/GpsSignalBadge';

interface PopOutTruckCardProps {
  trip: TripResponse;
  vehicleModel?: string;
  safety?: DriverSafetyScoreResponse;
  distanceLabel?: string;
  distanceCaption?: string;
  nowMs: number;
  onInspectPod: () => void;
  onInspectRoute: () => void;
  onShareLive: () => void;
}

/**
 * Clean docked delivery inspector panel sitting alongside the live fleet map.
 * Displays strictly real backend telemetry with disciplined warm-neutral styling.
 */
export function PopOutTruckCard({
  trip,
  vehicleModel,
  safety,
  distanceLabel = '—',
  distanceCaption = 'Tracked',
  nowMs,
  onInspectPod,
  onInspectRoute,
  onShareLive
}: PopOutTruckCardProps) {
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

  return (
    <article
      data-testid="popout-truck-card"
      className="diorama-card flex h-full flex-col justify-between p-5"
    >
      <div className="space-y-4">
        {/* Header: Vehicle icon, plate, live signal */}
        <div className="flex items-start justify-between gap-2">
          <div className="flex min-w-0 items-center gap-3">
            <div className="diorama-tile flex h-10 w-10 shrink-0 items-center justify-center bg-diorama-canvas text-diorama-ink">
              <Truck className="h-5 w-5 text-diorama-coral" />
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
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <span className="diorama-mono rounded-full border border-diorama-border bg-diorama-canvas px-2.5 py-0.5 text-xs font-semibold text-diorama-ink-soft">
            {trip.code}
          </span>
          <GpsSignalBadge trip={trip} nowMs={nowMs} />
        </div>

        {/* Route Origin -> Destination */}
        <div className="diorama-tile space-y-2 border border-diorama-divider bg-diorama-canvas p-3 text-xs">
          <div className="flex items-start gap-2">
            <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-diorama-coral" />
            <div className="min-w-0">
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Origin
              </div>
              <div className="truncate font-semibold text-diorama-ink" title={trip.origin}>
                {trip.origin}
              </div>
            </div>
          </div>
          <div className="border-t border-diorama-divider pt-2">
            <div className="flex items-start gap-2">
              <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-diorama-ink" />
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
        </div>

        {/* Clean Monochrome Telemetry Row (no pastel rainbow tiles) */}
        <div className="diorama-tile grid grid-cols-3 divide-x divide-diorama-divider border border-diorama-border bg-diorama-surface py-2.5 text-center">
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

        <div className="diorama-mono text-xs text-diorama-muted">
          Last update: {formatRelativeAge(trip.lastLocationAt, nowMs)}
        </div>
      </div>

      {/* Clear Action Footer */}
      <div className="mt-4 space-y-2 border-t border-diorama-divider pt-3.5">
        <button
          type="button"
          onClick={onShareLive}
          className="diorama-dark-pill inline-flex w-full items-center justify-center gap-1.5 px-4 py-2 text-xs font-bold hover:bg-diorama-ink-soft"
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
