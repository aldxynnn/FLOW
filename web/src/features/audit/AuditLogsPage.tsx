import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import {
  ChevronLeft,
  ChevronRight,
  Copy,
  Link2,
  Lock,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  ShieldX
} from 'lucide-react';
import { listAuditLogs, verifyAuditChain } from '../../api/audit';
import type { AuditChainVerificationResponse } from '../../api/types';
import { formatShortDateTime, formatTimestamp } from '../../lib/format';
import { canViewAuditLogs } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

function shortHash(hash?: string | null, length = 8): string {
  if (!hash) return '—';
  return `${hash.slice(0, length)}…`;
}

export function AuditLogsPage() {
  const user = useAuthStore((s) => s.user);
  const addToast = useOpsStore((s) => s.addToast);
  const [actorUsername, setActorUsername] = useState('');
  const [action, setAction] = useState('');
  const [entityType, setEntityType] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const [verification, setVerification] =
    useState<AuditChainVerificationResponse | null>(null);
  const [verifyError, setVerifyError] = useState<string | null>(null);

  const allowed = canViewAuditLogs(user?.role);

  const auditQuery = useQuery({
    queryKey: ['audit-logs', actorUsername, action, entityType, page, size],
    queryFn: () =>
      listAuditLogs({
        actorUsername: actorUsername.trim() || undefined,
        action: action.trim() || undefined,
        entityType: entityType.trim() || undefined,
        page,
        size
      }),
    enabled: allowed
  });

  const verifyMutation = useMutation({
    mutationFn: verifyAuditChain,
    onSuccess: (result) => {
      setVerification(result);
      setVerifyError(null);
    },
    onError: (err) => {
      setVerifyError(
        err instanceof Error
          ? err.message
          : 'Unable to verify cryptographic audit chain'
      );
    }
  });

  const copyHash = (hash: string) => {
    void navigator.clipboard?.writeText(hash).then(() => {
      addToast('Entry hash copied to clipboard', 'info');
    });
  };

  if (!allowed) {
    return (
      <div className="diorama-card flex flex-col items-center justify-center border-diorama-danger/30 bg-diorama-danger-soft p-8 text-center">
        <ShieldAlert className="h-8 w-8 text-diorama-danger" />
        <h2 className="mt-2 text-base font-extrabold text-diorama-ink">
          Access Restricted
        </h2>
        <p className="mt-1 text-xs text-diorama-danger">
          Audit logs are restricted to ADMIN and FLEET_MANAGER roles.
        </p>
      </div>
    );
  }

  const data = auditQuery.data;
  const items = data?.items ?? [];

  return (
    <div className="space-y-5">
      {/* Editorial Cryptographic Ledger Header */}
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-diorama-border pb-4">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-extrabold tracking-tight text-diorama-ink">
              Audit Log
            </h1>
            <span className="diorama-mono inline-flex items-center gap-1 rounded-full border border-diorama-border bg-diorama-surface px-2.5 py-0.5 text-xs font-semibold text-diorama-ink-soft">
              <Lock className="h-3 w-3 text-diorama-coral" />
              SHA-256 Chain
            </span>
          </div>
          <p className="mt-0.5 text-xs text-diorama-muted">
            Tamper-evident hash-chained activity ledger for trips, vehicles, users, geofences, and proof of delivery.
          </p>
        </div>

        <button
          type="button"
          onClick={() => verifyMutation.mutate()}
          disabled={verifyMutation.isPending}
          className="diorama-dark-pill inline-flex items-center gap-2 px-4 py-2 text-xs font-bold hover:bg-diorama-ink-soft disabled:opacity-60"
        >
          {verifyMutation.isPending ? (
            <RefreshCw className="h-3.5 w-3.5 animate-spin text-diorama-coral" />
          ) : (
            <ShieldCheck className="h-3.5 w-3.5 text-diorama-coral" />
          )}
          <span>{verifyMutation.isPending ? 'Verifying...' : 'Verify Integrity'}</span>
        </button>
      </div>

      {verifyError && (
        <div
          role="alert"
          className="diorama-tile flex items-center gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-3.5 py-2.5 text-xs text-diorama-danger"
        >
          <ShieldX className="h-4 w-4 shrink-0" />
          <span className="font-semibold">{verifyError}</span>
        </div>
      )}

      {verification && (
        <div
          role="status"
          data-testid="audit-chain-verification-badge"
          className={`diorama-tile flow-modal-enter flex flex-wrap items-center justify-between gap-3 border px-4 py-3.5 text-xs ${
            verification.valid
              ? 'border-diorama-mint/40 bg-diorama-mint-soft text-diorama-mint-ink'
              : 'border-diorama-danger/40 bg-diorama-danger-soft text-diorama-danger'
          }`}
        >
          <div className="flex items-center gap-3">
            {verification.valid ? (
              <ShieldCheck className="h-5 w-5 shrink-0" />
            ) : (
              <ShieldX className="h-5 w-5 shrink-0" />
            )}
            <div>
              <div className="text-sm font-extrabold">
                {verification.valid
                  ? 'Audit Chain Verified — No Tampering Detected'
                  : `Integrity Breach Detected at Record #${verification.firstBrokenRecordId ?? 'unknown'}`}
              </div>
              <div className="diorama-mono mt-0.5 text-xs opacity-90">
                {verification.totalRecordsChecked} record
                {verification.totalRecordsChecked === 1 ? '' : 's'} checked · Verified{' '}
                {formatTimestamp(verification.verifiedAt)}
                {verification.failureReason ? ` · ${verification.failureReason}` : ''}
              </div>
            </div>
          </div>
          {verification.latestEntryHash && (
            <div
              title={verification.latestEntryHash}
              className="diorama-mono rounded-full bg-diorama-ink px-3 py-1 text-xs font-bold text-diorama-surface"
            >
              HEAD {shortHash(verification.latestEntryHash, 12)}
            </div>
          )}
        </div>
      )}

      {/* Filter Bar */}
      <div className="diorama-card grid gap-3 p-4 text-xs sm:grid-cols-4">
        <label className="block font-bold text-diorama-ink-soft">
          Actor
          <input
            type="text"
            aria-label="Filter actor username"
            placeholder="e.g. demo_admin"
            value={actorUsername}
            onChange={(e) => {
              setActorUsername(e.target.value);
              setPage(0);
            }}
            className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-normal text-diorama-ink"
          />
        </label>
        <label className="block font-bold text-diorama-ink-soft">
          Action
          <input
            type="text"
            aria-label="Filter action"
            placeholder="e.g. TRIP_ASSIGNED"
            value={action}
            onChange={(e) => {
              setAction(e.target.value);
              setPage(0);
            }}
            className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-normal text-diorama-ink"
          />
        </label>
        <label className="block font-bold text-diorama-ink-soft">
          Entity
          <input
            type="text"
            aria-label="Filter entity type"
            placeholder="e.g. TRIP, VEHICLE"
            value={entityType}
            onChange={(e) => {
              setEntityType(e.target.value);
              setPage(0);
            }}
            className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-normal text-diorama-ink"
          />
        </label>
        <label className="block font-bold text-diorama-ink-soft">
          Rows per page
          <select
            value={size}
            onChange={(e) => {
              setSize(Number(e.target.value));
              setPage(0);
            }}
            aria-label="Page size"
            className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-semibold text-diorama-ink"
          >
            <option value={25}>25 per page</option>
            <option value={50}>50 per page</option>
            <option value={100}>100 per page</option>
          </select>
        </label>
      </div>

      {auditQuery.isError && (
        <div
          role="alert"
          className="diorama-tile flex flex-wrap items-center justify-between gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-4 py-3 text-xs text-diorama-danger"
        >
          <span className="font-semibold">
            {auditQuery.error instanceof Error
              ? auditQuery.error.message
              : 'Unable to load audit logs.'}
          </span>
          <button
            type="button"
            onClick={() => void auditQuery.refetch()}
            className="rounded-full bg-diorama-danger px-3 py-1 font-bold text-diorama-surface"
          >
            Retry
          </button>
        </div>
      )}

      <div className="diorama-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-diorama-border bg-diorama-canvas font-bold uppercase tracking-wider text-diorama-muted">
              <tr>
                <th className="px-3.5 py-3">Time</th>
                <th className="px-3.5 py-3">Actor</th>
                <th className="px-3.5 py-3">Action</th>
                <th className="px-3.5 py-3">Entity</th>
                <th className="px-3.5 py-3">Details</th>
                <th className="px-3.5 py-3">Hash Chain</th>
                <th className="px-3.5 py-3">IP</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-diorama-divider">
              {auditQuery.isLoading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-diorama-muted">
                    Loading audit logs…
                  </td>
                </tr>
              ) : auditQuery.isError ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-diorama-danger">
                    Failed to load audit records.
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-diorama-muted">
                    No audit records match your filter.
                  </td>
                </tr>
              ) : (
                items.map((log) => {
                  const isBrokenRow =
                    verification &&
                    !verification.valid &&
                    verification.firstBrokenRecordId === log.id;
                  return (
                    <tr
                      key={log.id}
                      className={
                        isBrokenRow
                          ? 'bg-diorama-danger-soft'
                          : 'hover:bg-diorama-canvas/70'
                      }
                    >
                      <td
                        className="diorama-mono whitespace-nowrap px-3.5 py-3 text-diorama-muted"
                        title={formatTimestamp(log.createdAt)}
                      >
                        {formatShortDateTime(log.createdAt)}
                      </td>
                      <td className="whitespace-nowrap px-3.5 py-3">
                        <span className="font-bold text-diorama-ink">
                          {log.actorUsername}
                        </span>
                      </td>
                      <td className="whitespace-nowrap px-3.5 py-3">
                        <div className="flex items-center gap-1.5">
                          <span className="diorama-mono font-bold text-diorama-ink">
                            {log.action}
                          </span>
                          {log.criticalEvent && (
                            <span className="inline-flex items-center gap-1 rounded-full bg-diorama-apricot px-2 py-0.5 text-xs font-bold text-diorama-coral-ink">
                              <Link2 className="h-3 w-3" />
                              Chained
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="diorama-mono whitespace-nowrap px-3.5 py-3 text-diorama-ink-soft">
                        {log.entityType}
                        {log.entityId ? ` #${log.entityId}` : ''}
                      </td>
                      <td className="max-w-[200px] px-3.5 py-3 text-diorama-ink-soft">
                        <div className="truncate" title={log.details ?? undefined}>
                          {log.details ?? '—'}
                        </div>
                      </td>
                      <td className="diorama-mono whitespace-nowrap px-3.5 py-3 text-diorama-ink-soft">
                        {log.entryHash ? (
                          <div className="flex items-center gap-1.5">
                            <span
                              className={`h-2 w-2 rounded-full ${
                                isBrokenRow
                                  ? 'bg-diorama-danger'
                                  : log.criticalEvent
                                    ? 'bg-diorama-coral'
                                    : 'bg-diorama-mint'
                              }`}
                            />
                            <button
                              type="button"
                              onClick={() => copyHash(log.entryHash!)}
                              title={`Click to copy ${log.entryHash}`}
                              className="inline-flex items-center gap-1 rounded-full border border-diorama-border bg-diorama-canvas px-2 py-0.5 text-xs hover:border-diorama-ink-soft"
                            >
                              <span>{shortHash(log.entryHash)}</span>
                              <Copy className="h-3 w-3 text-diorama-muted" />
                            </button>
                          </div>
                        ) : (
                          '—'
                        )}
                      </td>
                      <td className="diorama-mono whitespace-nowrap px-3.5 py-3 text-diorama-muted">
                        {log.ipAddress ?? '—'}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        {data && (
          <div className="flex items-center justify-between border-t border-diorama-divider bg-diorama-canvas px-4 py-3 text-xs text-diorama-muted">
            <span className="diorama-mono">
              Page {data.page + 1} of {Math.max(1, data.totalPages)} ({data.totalElements}{' '}
              records)
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="diorama-control inline-flex items-center gap-1 border border-diorama-border bg-diorama-surface px-3 py-1 font-bold text-diorama-ink disabled:opacity-40"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                <span>Prev</span>
              </button>
              <button
                type="button"
                disabled={page + 1 >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="diorama-control inline-flex items-center gap-1 border border-diorama-border bg-diorama-surface px-3 py-1 font-bold text-diorama-ink disabled:opacity-40"
              >
                <span>Next</span>
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
