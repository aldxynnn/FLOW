import { Flag, MapPin } from 'lucide-react';

export interface CorridorDioramaRibbonProps {
  origin: string;
  destination: string;
  departedLabel?: string;
  etaLabel: string;
  vehiclePlate: string;
  speedLabel?: string;
  progressPercent: number | null;
  live?: boolean;
  onClick?: () => void;
  className?: string;
}

function compactLocation(name: string): string {
  const firstPart = name.split(',')[0]?.trim() || name;
  return firstPart.length > 26 ? `${firstPart.slice(0, 25)}…` : firstPart;
}

/**
 * Clean, responsive active route summary strip rendered in normal document flow
 * above the live fleet map and customer tracking map — zero floating collisions.
 */
export function CorridorDioramaRibbon({
  origin,
  destination,
  departedLabel = 'Active',
  etaLabel,
  vehiclePlate,
  speedLabel,
  progressPercent,
  live = true,
  onClick,
  className = ''
}: CorridorDioramaRibbonProps) {
  const clampedProgress =
    progressPercent === null ? null : Math.max(4, Math.min(100, Math.round(progressPercent)));

  const content = (
    <div
      className={`diorama-card flex flex-col gap-3 px-4 py-3 sm:flex-row sm:items-center sm:gap-4 ${className}`}
      data-testid="corridor-diorama-ribbon"
    >
      {/* Origin (A) */}
      <div className="flex min-w-0 items-center gap-2.5 sm:max-w-[260px]">
        <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-diorama-canvas text-diorama-ink">
          <MapPin className="h-3.5 w-3.5 text-diorama-coral" />
        </span>
        <div className="min-w-0 text-left">
          <div className="truncate text-xs font-bold text-diorama-ink">
            {compactLocation(origin)}
          </div>
          <div className="diorama-mono truncate text-xs text-diorama-muted">
            {departedLabel}
          </div>
        </div>
      </div>

      {/* Center Route Track + Plate & Telemetry Pill */}
      <div className="flex min-w-0 flex-1 flex-col gap-1.5">
        <div className="flex items-center justify-between gap-2 text-xs">
          <span className="diorama-mono truncate font-bold text-diorama-ink">
            {speedLabel ? `${vehiclePlate} · ${speedLabel}` : vehiclePlate}
          </span>
        </div>
        <div className="h-1.5 w-full overflow-hidden rounded-full bg-diorama-canvas">
          <div
            className={`h-full rounded-full transition-[width] duration-300 ${
              live ? 'bg-diorama-coral' : 'bg-diorama-ink-soft'
            }`}
            style={{ width: `${clampedProgress ?? (live ? 100 : 100)}%`, opacity: clampedProgress === null ? 0.35 : 1 }}
          />
        </div>
      </div>

      {/* Destination (B) */}
      <div className="flex min-w-0 items-center justify-between gap-2.5 sm:max-w-[260px] sm:justify-end">
        <div className="min-w-0 text-left sm:text-right">
          <div className="truncate text-xs font-bold text-diorama-ink">
            {compactLocation(destination)}
          </div>
          <div className="diorama-mono truncate text-xs font-semibold text-diorama-coral-ink">
            {etaLabel}
          </div>
        </div>
        <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-diorama-ink text-diorama-surface">
          <Flag className="h-3.5 w-3.5" />
        </span>
      </div>
    </div>
  );

  if (!onClick) {
    return content;
  }

  return (
    <button
      type="button"
      onClick={onClick}
      className="diorama-card w-full cursor-pointer border-0 bg-transparent p-0 text-left shadow-none"
    >
      {content}
    </button>
  );
}
