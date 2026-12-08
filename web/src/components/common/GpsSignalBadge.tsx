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
      ? 'bg-emerald-50 text-emerald-800 border-emerald-200'
      : signal.state === 'stale'
        ? 'bg-amber-50 text-amber-800 border-amber-200'
        : 'bg-red-50 text-red-800 border-red-200';

  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-semibold tabular-nums ${badgeStyle}`}
      data-testid="gps-signal-badge"
      data-signal-state={signal.state}
    >
      <Radio className="h-3 w-3" />
      {signal.label}
    </span>
  );
}
