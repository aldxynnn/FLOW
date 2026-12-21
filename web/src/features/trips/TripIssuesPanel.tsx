import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { listTripIssues, updateTripIssue } from '../../api/trips';
import type { TripIssueStatus } from '../../api/types';
import { IssueSeverityBadge, IssueStatusBadge } from '../../components/common/StatusBadge';
import { formatTimestamp } from '../../lib/format';
import { canDispatch } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

interface TripIssuesPanelProps {
  tripId: number;
}

export function TripIssuesPanel({ tripId }: TripIssuesPanelProps) {
  const user = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);
  const syncIssueAlert = useOpsStore((s) => s.syncIssueAlert);

  const [notesByIssue, setNotesByIssue] = useState<Record<number, string>>({});

  const issuesQuery = useQuery({
    queryKey: ['trip-issues', tripId],
    queryFn: () => listTripIssues(tripId)
  });

  const updateMutation = useMutation({
    mutationFn: ({
      issueId,
      status,
      resolutionNote
    }: {
      issueId: number;
      status: TripIssueStatus;
      resolutionNote?: string;
    }) => updateTripIssue(tripId, issueId, { status, resolutionNote }),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries({ queryKey: ['trip-issues', tripId] });
      syncIssueAlert(updated);
      addToast(`Issue #${updated.id} updated to ${updated.status}`, 'success');
    },
    onError: (err: Error) => {
      addToast(err.message || 'Failed to update issue', 'error');
    }
  });

  if (issuesQuery.isLoading) {
    return (
      <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
        Loading trip issues…
      </div>
    );
  }

  const issues = issuesQuery.data ?? [];
  if (issues.length === 0) {
    return (
      <div className="diorama-tile border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-sm text-diorama-muted">
        No driver issues reported for this trip.
      </div>
    );
  }

  const editable = canDispatch(user?.role);

  return (
    <div className="space-y-3">
      {issues.map((issue) => (
        <div
          key={issue.id}
          className="diorama-tile space-y-2.5 border border-diorama-border bg-diorama-surface p-4"
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <span className="text-xs font-extrabold text-diorama-ink">
                {issue.category.replace(/_/g, ' ')}
              </span>
              <IssueSeverityBadge severity={issue.severity} />
            </div>
            <IssueStatusBadge status={issue.status} />
          </div>

          <p className="text-xs text-diorama-ink-soft">{issue.description}</p>

          <div className="diorama-mono text-xs text-diorama-muted">
            Reported by {issue.reportedBy} · {formatTimestamp(issue.reportedAt)}
          </div>

          {issue.resolutionNote && (
            <div className="diorama-control bg-diorama-canvas p-2.5 text-xs text-diorama-ink-soft">
              <span className="font-bold text-diorama-ink">Resolution:</span>{' '}
              {issue.resolutionNote}
              {issue.resolvedBy && ` (by ${issue.resolvedBy})`}
            </div>
          )}

          {editable && issue.status !== 'RESOLVED' && (
            <div className="space-y-2 border-t border-diorama-divider pt-2.5">
              <input
                type="text"
                placeholder="Resolution or dispatcher note (optional)"
                value={notesByIssue[issue.id] ?? ''}
                onChange={(e) =>
                  setNotesByIssue((prev) => ({
                    ...prev,
                    [issue.id]: e.target.value
                  }))
                }
                className="diorama-control w-full border border-diorama-border bg-diorama-canvas px-3 py-1.5 text-xs text-diorama-ink"
              />
              <div className="flex items-center gap-2">
                {issue.status === 'OPEN' && (
                  <button
                    type="button"
                    disabled={updateMutation.isPending}
                    onClick={() =>
                      updateMutation.mutate({
                        issueId: issue.id,
                        status: 'ACKNOWLEDGED',
                        resolutionNote: notesByIssue[issue.id]
                      })
                    }
                    className="rounded-full border border-diorama-amber/30 bg-diorama-amber-soft px-3.5 py-1.5 text-xs font-bold text-diorama-amber"
                  >
                    Acknowledge
                  </button>
                )}
                <button
                  type="button"
                  disabled={updateMutation.isPending}
                  onClick={() =>
                    updateMutation.mutate({
                      issueId: issue.id,
                      status: 'RESOLVED',
                      resolutionNote: notesByIssue[issue.id]
                    })
                  }
                  className="rounded-full bg-diorama-ink px-3.5 py-1.5 text-xs font-bold text-diorama-surface hover:bg-diorama-ink-soft"
                >
                  Mark Resolved
                </button>
              </div>
            </div>
          )}
        </div>
      ))}
    </div>
  );
}
