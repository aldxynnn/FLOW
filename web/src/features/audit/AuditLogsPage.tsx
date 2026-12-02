import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight, ShieldAlert } from 'lucide-react';
import { listAuditLogs } from '../../api/audit';
import { formatTimestamp } from '../../lib/format';
import { canViewAuditLogs } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';

export function AuditLogsPage() {
  const user = useAuthStore((s) => s.user);
  const [actorUsername, setActorUsername] = useState('');
  const [action, setAction] = useState('');
  const [entityType, setEntityType] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);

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
        <h2 className="text-sm font-bold text-flow-ink">Security &amp; Operations Audit Log</h2>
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
            placeholder="Action (e.g. TRIP_CREATED)"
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

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Timestamp</th>
                <th className="px-4 py-3">Actor</th>
                <th className="px-4 py-3">Action</th>
                <th className="px-4 py-3">Entity</th>
                <th className="px-4 py-3">Details</th>
                <th className="px-4 py-3">IP</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {auditQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-flow-muted">
                    Loading audit logs...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-flow-muted">
                    No audit records found.
                  </td>
                </tr>
              ) : (
                items.map((log) => (
                  <tr key={log.id} className="hover:bg-flow-surface/70">
                    <td className="whitespace-nowrap px-4 py-3 text-flow-muted">
                      {formatTimestamp(log.createdAt)}
                    </td>
                    <td className="px-4 py-3">
                      <span className="font-semibold text-flow-ink">{log.actorUsername}</span>
                      {log.actorRole && (
                        <span className="ml-1.5 rounded bg-flow-surface px-1.5 py-0.5 text-[10px] font-medium text-flow-muted">
                          {log.actorRole}
                        </span>
                      )}
                    </td>
                    <td className="px-4 py-3 font-mono text-[11px] font-semibold text-flow-green-dark">
                      {log.action}
                    </td>
                    <td className="px-4 py-3 text-flow-ink-soft">
                      {log.entityType}
                      {log.entityId ? ` #${log.entityId}` : ''}
                    </td>
                    <td className="max-w-md px-4 py-3 text-flow-ink-soft">
                      {log.details ?? '—'}
                    </td>
                    <td className="px-4 py-3 font-mono text-[11px] text-flow-muted">
                      {log.ipAddress ?? '—'}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {data && (
          <div className="flex items-center justify-between border-t border-flow-border-soft bg-flow-surface px-4 py-3 text-xs text-flow-muted">
            <span>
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
