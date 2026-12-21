import { IsometricPortCrane, IsometricWarehouseHub } from './CargoIllustrations';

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
  return firstPart.length > 20 ? `${firstPart.slice(0, 19)}…` : firstPart;
}

/**
 * FLOW v3.0 Signature Element: Top Living 3D Corridor Diorama Ribbon.
 * Port Crane -> Persimmon Coral Progress Rail with Espresso Telemetry Capsule -> Warehouse Hub.
 * Uses proportional flex rails so the dark telemetry capsule never collides with origin or hub text.
 */
export function CorridorDioramaRibbon({
  origin,
  destination,
  departedLabel = 'Active trip',
  etaLabel,
  vehiclePlate,
  speedLabel,
  progressPercent,
  live = true,
  onClick,
  className = ''
}: CorridorDioramaRibbonProps) {
  const safeProgress = progressPercent === null ? 50 : progressPercent;
  const leftWeight = Math.max(15, Math.min(85, Math.round(safeProgress)));
  const rightWeight = Math.max(15, 100 - leftWeight);

  const content = (
    <div
      className={`diorama-pill flex w-full max-w-full items-center gap-2.5 overflow-hidden px-3.5 py-2 sm:gap-3.5 sm:px-4 ${className}`}
      data-testid="corridor-diorama-ribbon"
    >
      {/* Origin Port Diorama */}
      <div className="flex min-w-0 flex-1 items-center gap-2 sm:flex-none sm:shrink-0">
        <IsometricPortCrane className="h-8 w-8 shrink-0 sm:h-9 sm:w-9" />
        <div className="min-w-0 text-left">
          <div className="truncate text-xs font-bold text-diorama-ink">
            {compactLocation(origin)}
          </div>
          <div className="diorama-mono truncate text-xs text-diorama-muted">
            {departedLabel}
          </div>
        </div>
      </div>

      {/* Center Coral Progress Corridor + Inline Espresso Telemetry Capsule (zero overlap) */}
      <div className="hidden min-w-0 flex-1 items-center gap-1.5 sm:flex">
        <div
          className="h-1.5 min-w-[16px] rounded-full bg-diorama-coral"
          style={{ flexGrow: leftWeight, flexBasis: 0 }}
        />
        <div className="diorama-dark-pill inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap px-3 py-1 text-xs font-semibold">
          <span
            className={`h-2 w-2 rounded-full ${
              live ? 'bg-diorama-mint' : 'bg-diorama-amber'
            }`}
          />
          <span className="diorama-mono">
            {speedLabel ? `${vehiclePlate} · ${speedLabel}` : vehiclePlate}
          </span>
        </div>
        <div
          className="h-1.5 min-w-[16px] rounded-full bg-diorama-border"
          style={{ flexGrow: rightWeight, flexBasis: 0 }}
        />
      </div>

      {/* Destination Warehouse Hub Diorama */}
      <div className="ml-auto flex min-w-0 flex-1 items-center justify-end gap-2 sm:ml-0 sm:flex-none sm:shrink-0">
        <div className="min-w-0 text-right">
          <div className="truncate text-xs font-bold text-diorama-ink">
            {compactLocation(destination)}
          </div>
          <div className="diorama-mono truncate text-xs font-semibold text-diorama-coral-ink">
            {etaLabel}
          </div>
        </div>
        <IsometricWarehouseHub className="h-8 w-8 shrink-0 sm:h-9 sm:w-9" verified={live} />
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
      className="w-full cursor-pointer text-left focus-visible:rounded-full"
    >
      {content}
    </button>
  );
}
