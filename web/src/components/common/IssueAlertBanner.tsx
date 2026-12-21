import { AlertTriangle, X } from 'lucide-react';
import type { TripIssueResponse } from '../../api/types';
import { IssueSeverityBadge } from './StatusBadge';

interface IssueAlertBannerProps {
  alerts: TripIssueResponse[];
  onInspect: (tripId: number) => void;
  onDismiss: (issueId: number) => void;
}

export function IssueAlertBanner({
  alerts,
  onInspect,
  onDismiss
}: IssueAlertBannerProps) {
  const latest = alerts[0];
  if (!latest) return null;

  return (
    <div
      role="alert"
      className="diorama-tile flex flex-wrap items-center justify-between gap-3 border border-diorama-danger/30 bg-diorama-danger-soft px-4 py-3 text-sm text-diorama-ink"
    >
      <div className="flex items-start gap-3">
        <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-diorama-danger" />
        <div>
          <div className="flex flex-wrap items-center gap-2 font-bold">
            <span>Driver Issue Alert — {latest.tripCode}</span>
            <IssueSeverityBadge severity={latest.severity} />
            {alerts.length > 1 && (
              <span className="text-xs font-semibold text-diorama-danger">
                (+{alerts.length - 1} more)
              </span>
            )}
          </div>
          <p className="mt-0.5 text-xs text-diorama-ink-soft">
            {latest.driverUsername}: {latest.category.replace(/_/g, ' ')} —{' '}
            {latest.description}
          </p>
        </div>
      </div>

      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={() => onInspect(latest.tripId)}
          className="rounded-full bg-diorama-danger px-3.5 py-1.5 text-xs font-bold text-diorama-surface hover:opacity-90"
        >
          Inspect Trip
        </button>
        <button
          type="button"
          onClick={() => onDismiss(latest.id)}
          aria-label="Dismiss alert"
          className="rounded-full p-1.5 text-diorama-danger hover:bg-diorama-danger/10"
        >
          <X className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
