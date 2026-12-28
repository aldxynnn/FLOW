import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import {
  ChevronLeft,
  ChevronRight,
  Lock,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  ShieldX
} from 'lucide-react';
import { listAuditLogs, verifyAuditChain } from '../../api/audit';
import type { AuditChainVerificationResponse } from '../../api/types';
import { formatTimestamp } from '../../lib/format';
import { canViewAuditLogs } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';

function shortHash(hash?: string | null): string {
  if (!hash) return '—';
  return `${hash.slice(0, 12)}…`;
}

export function AuditLogsPage() {
  const user = useAuthStore((s) => s.user);
  const [actorUsername, setActorUsername] = useState('');
  const [action, setAction] = useState('');
  const [entityType, setEntityType] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const [verification, setVerification] = useState<AuditChainVerificationResponse | null>(null);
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
        err instanceof Error ? err.message : 'Unable to verify cryptographic audit chain'
      );
    }
  });

  if (!allowed) {
    return (
      <div className="flex flex-col items-center justify-center rounded-2xl border border-red-200 bg-red-50 p-8 text-center">
        <ShieldAlert className="h-8 w-8 text-red-600" />
        <h2 className="mt-2 text-sm font-bold text-red-900">Access Restricted</h2>
        <p className="mt-1 text-xs text-red-700">
          Audit logs are restricted to ADMIN and FLEET_MANAGER roles.
        </p>
      </div>
    );
  }

  const data = auditQuery.data;
  const items = data?.items ?? [];

  return (
    <div className="space-y-4">
      <div className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-sm font-bold text-flow-ink">
                Security &amp; Operations Audit Ledger
              </h2>
              <span className="inline-flex items-center gap-1 rounded-full border border-flow-border bg-flow-surface px-2 py-0.5 text-[10px] font-semibold text-flow-muted">
                <Lock className="h-3 w-3 text-flow-signal" />
                SHA-256 Hash-Chained
              </span>
            </div>
            <p className="mt-0.5 text-xs text-flow-muted">
              Tamper-evident ledger chaining every critical dispatch, geofence, and POD audit event.
            </p>
          </div>

          <button
            type="button"
            onClick={() => verifyMutation.mutate()}
            disabled={verifyMutation.isPending}
            className="inline-flex items-center gap-1.5 rounded-xl border border-flow-signal bg-flow-signal px-3 py-2 text-xs font-semibold text-white shadow-2xs transition hover:bg-flow-signal-dark disabled:opacity-60"
          >
            {verifyMutation.isPending ? (
              <RefreshCw className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <ShieldCheck className="h-3.5 w-3.5" />
            )}
            {verifyMutation.isPending ? 'Verifying Chain...' : 'Verify Ledger Integrity'}
          </button>
        </div>

        {verifyError && (
          <div
            role="alert"
            className="mt-3 flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-800"
          >
            <ShieldX className="h-4 w-4 shrink-0 text-red-600" />
            <span>{verifyError}</span>
          </div>
        )}

        {verification && (
          <div
            role="status"
            data-testid="audit-chain-verification-badge"
            className={`mt-3 flex flex-wrap items-center justify-between gap-3 rounded-xl border px-3.5 py-2.5 text-xs ${
              verification.valid
                ? 'border-flow-signal-border bg-flow-signal-pale/80 text-flow-signal-dark'
                : 'border-red-200 bg-red-50 text-red-950'
            }`}
          >
            <div className="flex items-center gap-2.5">
              {verification.valid ? (
                <ShieldCheck className="h-4 w-4 shrink-0 text-flow-accent" />
              ) : (
                <ShieldX className="h-4 w-4 shrink-0 text-red-600" />
              )}
              <div>
                <div className="font-bold">
                  {verification.valid
                    ? 'Cryptographic Chain Verified — Zero Tampering Detected'
                    : `Integrity Breach Detected at Record #${verification.firstBrokenRecordId ?? 'unknown'}`}
                </div>
                <div className="mt-0.5 text-[11px] opacity-85 tabular-nums">
                  {verification.totalRecordsChecked} record
                  {verification.totalRecordsChecked === 1 ? '' : 's'} checked • Verified{' '}
                  {formatTimestamp(verification.verifiedAt)}
                  {verification.failureReason ? ` • ${verification.failureReason}` : ''}
                </div>
              </div>
            </div>
            {verification.latestEntryHash && (
              <div
                title={verification.latestEntryHash}
                className="rounded-lg border border-current/15 bg-white/80 px-2.5 py-1 font-mono text-[11px] font-semibold"
              >
                HEAD {shortHash(verification.latestEntryHash)}
              </div>
            )}
          </div>
        )}

        <div className="mt-3 grid gap-3 text-xs sm:grid-cols-4">
          <input
            type="text"
            placeholder="Filter actor username..."
            value={actorUsername}
            onChange={(e) => {
              setActorUsername(e.target.value);
              setPage(0);
            }}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <input
            type="text"
            placeholder="Action (e.g. TRIP_ASSIGNED)"
            value={action}
            onChange={(e) => {
              setAction(e.target.value);
              setPage(0);
            }}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <input
            type="text"
            placeholder="Entity (e.g. TRIP, VEHICLE)"
            value={entityType}
            onChange={(e) => {
              setEntityType(e.target.value);
              setPage(0);
            }}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <select
            value={size}
            onChange={(e) => {
              setSize(Number(e.target.value));
              setPage(0);
            }}
            aria-label="Page size"
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          >
            <option value={25}>25 per page</option>
            <option value={50}>50 per page</option>
            <option value={100}>100 per page</option>
          </select>
        </div>
      </div>

      {auditQuery.isError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-xs text-red-800"
        >
          <span>
            {auditQuery.error instanceof Error
              ? auditQuery.error.message
              : 'Unable to load audit logs.'}
          </span>
          <button
            type="button"
            onClick={() => void auditQuery.refetch()}
            className="rounded-md border border-red-300 bg-white px-2.5 py-1 font-semibold text-red-900 hover:bg-red-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="fleet-table audit-table overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Timestamp</th>
                <th className="px-4 py-3">Actor</th>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Entity</th>
                <th className="px-4 py-3">Details</th>
                <th className="px-4 py-3">SHA-256 Digest</th>
                <th className="px-4 py-3">IP</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {auditQuery.isLoading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-flow-muted">
                    Loading audit logs...
                  </td>
                </tr>
              ) : auditQuery.isError ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-red-700">
                    Failed to load audit records.
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-flow-muted">
                    No audit records found.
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
                          ? 'bg-red-50/90 hover:bg-red-100/70'
                          : 'hover:bg-flow-surface/70'
                      }
                    >
                      <td data-label="Timestamp" className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums">
                        {formatTimestamp(log.createdAt)}
                      </td>
                      <td data-label="Actor" className="px-4 py-3">
                        <span className="font-semibold text-flow-ink">{log.actorUsername}</span>
                        {log.actorRole && (
                          <span className="ml-1.5 rounded bg-flow-surface px-1.5 py-0.5 text-[10px] font-medium text-flow-muted">
                            {log.actorRole}
                          </span>
                        )}
                      </td>
                      <td data-label="Action" className="px-4 py-3">
                        <div className="flex items-center gap-1.5">
                          <span className="font-mono text-[11px] font-semibold text-flow-signal-dark">
                            {log.action}
                          </span>
                          {log.criticalEvent && (
                            <span className="rounded border border-flow-signal-border bg-flow-signal-pale px-1.5 py-0.5 text-[9px] font-bold uppercase tracking-wide text-flow-signal-dark">
                              Chained
                            </span>
                          )}
                        </div>
                      </td>
                      <td data-label="Entity" className="px-4 py-3 text-flow-ink-soft">
                        {log.entityType}
                        {log.entityId ? ` #${log.entityId}` : ''}
                      </td>
                      <td data-label="Details" className="max-w-md px-4 py-3 text-flow-ink-soft">
                        {log.details ?? '—'}
                      </td>
                      <td data-label="Digest" className="whitespace-nowrap px-4 py-3 font-mono text-[11px] text-flow-muted">
                        <span title={log.entryHash ?? undefined}>
                          {shortHash(log.entryHash)}
                        </span>
                      </td>
                      <td data-label="IP address" className="px-4 py-3 font-mono text-[11px] text-flow-muted">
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
          <div className="flex items-center justify-between border-t border-flow-border-soft bg-flow-surface px-4 py-3 text-xs text-flow-muted">
            <span className="tabular-nums">
              Page {data.page + 1} of {Math.max(1, data.totalPages)} ({data.totalElements} records)
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2.5 py-1 font-medium text-flow-ink disabled:opacity-40"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                Prev
              </button>
              <button
                type="button"
                disabled={page + 1 >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2.5 py-1 font-medium text-flow-ink disabled:opacity-40"
              >
                Next
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
