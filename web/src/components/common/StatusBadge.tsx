import type {
  MaintenanceStatus,
  TripIssueSeverity,
  TripIssueStatus,
  TripStatus,
  VehicleStatus
} from '../../api/types';
import { VEHICLE_STATUS_LABELS } from '../../lib/rbac';

const TRIP_BADGES: Record<TripStatus, string> = {
  ASSIGNED: 'bg-sky-50 text-sky-800 border-sky-200',
  IN_PROGRESS: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  COMPLETED: 'bg-slate-100 text-slate-700 border-slate-200',
  CANCELLED: 'bg-red-50 text-red-800 border-red-200'
};

export function TripStatusBadge({ status }: { status: TripStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${TRIP_BADGES[status]}`}
    >
      {status.replace('_', ' ')}
    </span>
  );
}

const VEHICLE_BADGES: Record<VehicleStatus, string> = {
  AVAILABLE: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  ON_TRIP: 'bg-sky-50 text-sky-800 border-sky-200',
  MAINTENANCE: 'bg-amber-50 text-amber-800 border-amber-200'
};

export function VehicleStatusBadge({ status }: { status: VehicleStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${VEHICLE_BADGES[status]}`}
    >
      {VEHICLE_STATUS_LABELS[status]}
    </span>
  );
}

const MAINTENANCE_BADGES: Record<MaintenanceStatus, string> = {
  SCHEDULED: 'bg-sky-50 text-sky-800 border-sky-200',
  IN_PROGRESS: 'bg-amber-50 text-amber-800 border-amber-200',
  COMPLETED: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  CANCELLED: 'bg-slate-100 text-slate-600 border-slate-200'
};

export function MaintenanceStatusBadge({ status }: { status: MaintenanceStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${MAINTENANCE_BADGES[status]}`}
    >
      {status.replace('_', ' ')}
    </span>
  );
}

const SEVERITY_BADGES: Record<TripIssueSeverity, string> = {
  LOW: 'bg-slate-100 text-slate-700 border-slate-200',
  MEDIUM: 'bg-amber-50 text-amber-800 border-amber-200',
  HIGH: 'bg-orange-50 text-orange-800 border-orange-200',
  CRITICAL: 'bg-red-50 text-red-800 border-red-200'
};

export function IssueSeverityBadge({ severity }: { severity: TripIssueSeverity }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-semibold ${SEVERITY_BADGES[severity]}`}
    >
      {severity}
    </span>
  );
}

const ISSUE_STATUS_BADGES: Record<TripIssueStatus, string> = {
  OPEN: 'bg-red-50 text-red-800 border-red-200',
  ACKNOWLEDGED: 'bg-amber-50 text-amber-800 border-amber-200',
  RESOLVED: 'bg-emerald-50 text-emerald-800 border-emerald-200'
};

export function IssueStatusBadge({ status }: { status: TripIssueStatus }) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-semibold ${ISSUE_STATUS_BADGES[status]}`}
    >
      {status}
    </span>
  );
}
