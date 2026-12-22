import { Radio } from 'lucide-react';
import type { TripResponse } from '../../api/types';
import { getGpsSignalStatus } from '../../lib/gps';

interface GpsSignalBadgeProps {
  trip: Pick<TripResponse, 'status' | 'latitude' | 'longitude' | 'lastLocationAt'>;
  nowMs?: number;
}

export function GpsSignalBadge({ trip, nowMs }: GpsSignalBadgeProps) {
  const signal = getGpsSignalStatus(trip, nowMs);

  if (signal.state === 'inactive') {
    return null;
  }

  const badgeStyle =
    signal.state === 'fresh'
      ? 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30'
      : signal.state === 'stale'
        ? 'bg-diorama-amber-soft text-diorama-amber border-diorama-amber/30'
        : 'bg-diorama-danger-soft text-diorama-danger border-diorama-danger/30';

  return (
    <span
      className={`diorama-mono inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${badgeStyle}`}
      data-testid="gps-signal-badge"
      data-signal-state={signal.state}
    >
      <Radio className="h-3 w-3 shrink-0" />
      <span>{signal.label}</span>
    </span>
  );
}
