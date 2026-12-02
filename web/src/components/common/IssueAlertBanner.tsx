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
      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-950 shadow-sm"
    >
      <div className="flex items-start gap-3">
        <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
        <div>
          <div className="flex flex-wrap items-center gap-2 font-semibold">
            <span>Driver Issue Alert — {latest.tripCode}</span>
            <IssueSeverityBadge severity={latest.severity} />
            {alerts.length > 1 && (
              <span className="text-xs font-medium text-red-700">
                (+{alerts.length - 1} more)
              </span>
            )}
          </div>
          <p className="mt-0.5 text-xs text-red-800">
            {latest.driverUsername}: {latest.category.replace(/_/g, ' ')} —{' '}
            {latest.description}
          </p>
        </div>
      </div>

      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={() => onInspect(latest.tripId)}
          className="rounded-lg bg-red-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
        >
          Inspect Trip
        </button>
        <button
          type="button"
          onClick={() => onDismiss(latest.id)}
          aria-label="Dismiss alert"
          className="rounded-lg p-1 text-red-700 hover:bg-red-100"
        >
          <X className="h-4 w-4" />
        </button>
      </div>
    </div>
  );
}
