import { ArrowUpRight, FileCheck2, Route } from 'lucide-react';
import type { DriverSafetyScoreResponse, TripResponse } from '../../api/types';
import { getGpsSignalStatus } from '../../lib/gps';
import { IsometricTruck } from './CargoIllustrations';

interface PopOutTruckCardProps {
  trip: TripResponse;
  vehicleModel?: string;
  safety?: DriverSafetyScoreResponse;
  distanceLabel?: string;
  nowMs: number;
  onInspectPod: () => void;
  onInspectRoute: () => void;
  onShareLive: () => void;
}

/**
 * FLOW v3.0 3D Pop-Out Truck Card anchored above the live 3D MapLibre canvas.
 * Mirrors the bottom-right ceramic showcase card in the Cargo Diorama mockup.
 */
export function PopOutTruckCard({
  trip,
  vehicleModel = 'Isuzu Elf NMR 71',
  safety,
  distanceLabel = '36.9 km',
  nowMs,
  onInspectPod,
  onInspectRoute,
  onShareLive
}: PopOutTruckCardProps) {
  const signal = getGpsSignalStatus(trip, nowMs);
  const safetyScore = safety?.safetyScore ?? 96;
  const remainingLabel =
    trip.status === 'COMPLETED'
      ? 'Delivered'
      : trip.status === 'CANCELLED'
        ? 'Cancelled'
        : `${trip.etaMinutes} min`;

  return (
    <article
      data-testid="popout-truck-card"
      className="diorama-float relative w-full max-w-[340px] px-5 pb-4 pt-5"
    >
      {/* 3D Isometric Truck popping cleanly above the top-right edge */}
      <div className="pointer-events-none absolute -top-9 right-3">
        <IsometricTruck className="h-18 w-28" variant="truck" />
      </div>

      {/* Plate & Trip Code */}
      <div className="flex items-center gap-2 pr-24">
        <span className="diorama-mono rounded-full bg-diorama-apricot px-2.5 py-0.5 text-xs font-bold text-diorama-coral-ink">
          {trip.vehiclePlate}
        </span>
        <span
          className={`h-2 w-2 rounded-full ${
            signal.state === 'fresh'
              ? 'bg-diorama-mint'
              : signal.state === 'stale'
                ? 'bg-diorama-amber'
                : 'bg-diorama-danger'
          }`}
          title={signal.label}
        />
      </div>

      {/* Vehicle Model & Driver */}
      <div className="mt-2.5 pr-20">
        <h3 className="truncate text-lg font-extrabold tracking-tight text-diorama-ink">
          {vehicleModel}
        </h3>
        <p className="diorama-mono truncate text-xs font-medium text-diorama-muted">
          {trip.driverUsername} · {trip.code}
        </p>
      </div>

      {/* 3 Compact Tinted Diorama Telemetry Tiles */}
      <div className="mt-4 grid grid-cols-3 gap-2">
        <div className="diorama-tile bg-diorama-apricot px-2.5 py-2.5 text-center">
          <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
            ETA
          </div>
          <div className="diorama-mono mt-0.5 text-sm font-extrabold text-diorama-coral-ink">
            {remainingLabel}
          </div>
        </div>

        <div className="diorama-tile bg-diorama-canvas px-2.5 py-2.5 text-center">
          <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
            Tracked
          </div>
          <div className="diorama-mono mt-0.5 text-sm font-extrabold text-diorama-ink">
            {distanceLabel}
          </div>
        </div>

        <div className="diorama-tile bg-diorama-mint-soft px-2.5 py-2.5 text-center">
          <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
            Safety
          </div>
          <div className="diorama-mono mt-0.5 text-sm font-extrabold text-diorama-mint-ink">
            {safetyScore}/100
          </div>
        </div>
      </div>

      {/* Action Row */}
      <div className="mt-3.5 flex items-center gap-2">
        <button
          type="button"
          onClick={onInspectPod}
          className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-full bg-diorama-canvas px-3 py-2 text-xs font-bold text-diorama-ink hover:bg-diorama-apricot"
        >
          <FileCheck2 className="h-3.5 w-3.5 text-diorama-coral-ink" />
          Inspect POD
        </button>

        <button
          type="button"
          onClick={onInspectRoute}
          aria-label={`Inspect route playback for ${trip.code}`}
          title="Route playback"
          className="inline-flex items-center justify-center rounded-full border border-diorama-border bg-diorama-surface p-2 text-diorama-ink hover:bg-diorama-canvas"
        >
          <Route className="h-3.5 w-3.5" />
        </button>

        <button
          type="button"
          onClick={onShareLive}
          className="inline-flex flex-1 items-center justify-center gap-1 rounded-full bg-diorama-ink px-3 py-2 text-xs font-bold text-diorama-surface hover:bg-diorama-ink-soft"
        >
          <span>Share Live</span>
          <ArrowUpRight className="h-3.5 w-3.5 text-diorama-coral" />
        </button>
      </div>
    </article>
  );
}
