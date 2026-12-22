import type {
  MaintenanceStatus,
  TripIssueSeverity,
  TripIssueStatus,
  TripStatus,
  VehicleStatus
} from '../../api/types';
import { VEHICLE_STATUS_LABELS } from '../../lib/rbac';

const TRIP_BADGES: Record<TripStatus, string> = {
  ASSIGNED: 'bg-diorama-apricot text-diorama-coral-ink border-diorama-apricot-deep',
  IN_PROGRESS: 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30',
  COMPLETED: 'bg-diorama-canvas text-diorama-ink-soft border-diorama-border',
  CANCELLED: 'bg-diorama-danger-soft text-diorama-danger border-diorama-danger/25'
};

export function TripStatusBadge({ status }: { status: TripStatus }) {
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${TRIP_BADGES[status]}`}
    >
      {status.replace('_', ' ')}
    </span>
  );
}

const VEHICLE_BADGES: Record<VehicleStatus, string> = {
  AVAILABLE: 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30',
  ON_TRIP: 'bg-diorama-apricot text-diorama-coral-ink border-diorama-apricot-deep',
  MAINTENANCE: 'bg-diorama-amber-soft text-diorama-amber border-diorama-amber/30'
};

export function VehicleStatusBadge({ status }: { status: VehicleStatus }) {
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${VEHICLE_BADGES[status]}`}
    >
      {VEHICLE_STATUS_LABELS[status]}
    </span>
  );
}

const MAINTENANCE_BADGES: Record<MaintenanceStatus, string> = {
  SCHEDULED: 'bg-diorama-apricot text-diorama-coral-ink border-diorama-apricot-deep',
  IN_PROGRESS: 'bg-diorama-amber-soft text-diorama-amber border-diorama-amber/30',
  COMPLETED: 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30',
  CANCELLED: 'bg-diorama-canvas text-diorama-muted border-diorama-border'
};

export function MaintenanceStatusBadge({ status }: { status: MaintenanceStatus }) {
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${MAINTENANCE_BADGES[status]}`}
    >
      {status.replace('_', ' ')}
    </span>
  );
}

const SEVERITY_BADGES: Record<TripIssueSeverity, string> = {
  LOW: 'bg-diorama-canvas text-diorama-ink-soft border-diorama-border',
  MEDIUM: 'bg-diorama-amber-soft text-diorama-amber border-diorama-amber/30',
  HIGH: 'bg-diorama-apricot text-diorama-coral-ink border-diorama-apricot-deep',
  CRITICAL: 'bg-diorama-danger-soft text-diorama-danger border-diorama-danger/30'
};

export function IssueSeverityBadge({ severity }: { severity: TripIssueSeverity }) {
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${SEVERITY_BADGES[severity]}`}
    >
      {severity}
    </span>
  );
}

const ISSUE_STATUS_BADGES: Record<TripIssueStatus, string> = {
  OPEN: 'bg-diorama-danger-soft text-diorama-danger border-diorama-danger/30',
  ACKNOWLEDGED: 'bg-diorama-amber-soft text-diorama-amber border-diorama-amber/30',
  RESOLVED: 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30'
};

export function IssueStatusBadge({ status }: { status: TripIssueStatus }) {
  return (
    <span
      className={`inline-flex items-center whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${ISSUE_STATUS_BADGES[status]}`}
    >
      {status}
    </span>
  );
}
