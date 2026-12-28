import { type FormEvent, useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Wrench, X } from 'lucide-react';
import {
  createVehicleMaintenance,
  listVehicleMaintenance,
  updateVehicleMaintenance
} from '../../api/vehicles';
import type { MaintenanceStatus, VehicleResponse } from '../../api/types';
import { MaintenanceStatusBadge } from '../../components/common/StatusBadge';
import { formatTimestamp } from '../../lib/format';
import { canManageVehicles } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

interface VehicleMaintenanceModalProps {
  vehicle: VehicleResponse | null;
  onClose: () => void;
}

export function VehicleMaintenanceModal({
  vehicle,
  onClose
}: VehicleMaintenanceModalProps) {
  const user = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [scheduledAt, setScheduledAt] = useState(() =>
    new Date(Date.now() + 86_400_000).toISOString().slice(0, 16)
  );
  const [status, setStatus] = useState<MaintenanceStatus>('SCHEDULED');

  const logsQuery = useQuery({
    queryKey: ['vehicle-maintenance', vehicle?.id],
    queryFn: () => listVehicleMaintenance(vehicle!.id),
    enabled: vehicle !== null
  });

  const createMutation = useMutation({
    mutationFn: () =>
      createVehicleMaintenance(vehicle!.id, {
        title: title.trim(),
        description: description.trim() || null,
        scheduledAt: new Date(scheduledAt).toISOString(),
        status
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['vehicle-maintenance', vehicle?.id] });
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast('Maintenance log saved', 'success');
      setTitle('');
      setDescription('');
    },
    onError: (err: Error) => addToast(err.message || 'Failed to schedule maintenance', 'error')
  });

  const updateMutation = useMutation({
    mutationFn: ({
      logId,
      nextStatus
    }: {
      logId: number;
      nextStatus: MaintenanceStatus;
    }) => updateVehicleMaintenance(vehicle!.id, logId, { status: nextStatus }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['vehicle-maintenance', vehicle?.id] });
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast('Maintenance status updated', 'success');
    },
    onError: (err: Error) => addToast(err.message || 'Update failed', 'error')
  });

  useEffect(() => {
    if (!vehicle) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [vehicle, onClose]);

  if (!vehicle) return null;

  const editable = canManageVehicles(user?.role);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    createMutation.mutate();
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={`Maintenance logs for ${vehicle.plateNumber}`}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/35 p-4 backdrop-blur-[1px]"
    >
      <div className="flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-flow-border px-5 py-4">
          <div className="flex items-center gap-2">
            <Wrench className="h-4 w-4 text-flow-signal" />
            <div>
              <h3 className="text-sm font-bold text-flow-ink">
                Maintenance — {vehicle.plateNumber}
              </h3>
              <p className="text-xs text-flow-muted">
                {vehicle.model} ({vehicle.type})
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close maintenance modal"
            className="rounded-lg p-1 text-flow-muted hover:bg-flow-surface hover:text-flow-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-5 overflow-y-auto p-5">
          {editable && (
            <form
              onSubmit={handleSubmit}
              className="space-y-3 rounded-xl border border-flow-border bg-flow-surface p-4 text-xs"
            >
              <div className="font-bold text-flow-ink">Schedule / Log Maintenance</div>
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block font-semibold text-flow-ink-soft">
                  Title
                  <input
                    type="text"
                    required
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    placeholder="Brake & oil service"
                    className="mt-1 w-full rounded-lg border border-flow-border bg-white px-3 py-1.5 text-xs"
                  />
                </label>
                <label className="block font-semibold text-flow-ink-soft">
                  Scheduled At
                  <input
                    type="datetime-local"
                    required
                    value={scheduledAt}
                    onChange={(e) => setScheduledAt(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-flow-border bg-white px-3 py-1.5 text-xs"
                  />
                </label>
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block font-semibold text-flow-ink-soft">
                  Initial Status
                  <select
                    value={status}
                    onChange={(e) => setStatus(e.target.value as MaintenanceStatus)}
                    className="mt-1 w-full rounded-lg border border-flow-border bg-white px-3 py-1.5 text-xs"
                  >
                    <option value="SCHEDULED">SCHEDULED</option>
                    <option value="IN_PROGRESS">IN_PROGRESS</option>
                    <option value="COMPLETED">COMPLETED</option>
                  </select>
                </label>
                <label className="block font-semibold text-flow-ink-soft">
                  Notes
                  <input
                    type="text"
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    placeholder="Optional service details"
                    className="mt-1 w-full rounded-lg border border-flow-border bg-white px-3 py-1.5 text-xs"
                  />
                </label>
              </div>
              <div className="flex justify-end">
                <button
                  type="submit"
                  disabled={createMutation.isPending}
                  className="rounded-lg bg-flow-signal px-3.5 py-1.5 font-semibold text-white hover:bg-flow-signal-dark disabled:opacity-50"
                >
                  {createMutation.isPending ? 'Saving...' : 'Save Log'}
                </button>
              </div>
            </form>
          )}

          <div className="space-y-2.5">
            <h4 className="text-xs font-bold uppercase tracking-wider text-flow-muted">
              Maintenance History
            </h4>
            {logsQuery.isLoading ? (
              <div className="text-xs text-flow-muted">Loading logs...</div>
            ) : (logsQuery.data ?? []).length === 0 ? (
              <div className="rounded-xl border border-dashed border-flow-border p-4 text-center text-xs text-flow-muted">
                No maintenance records for this vehicle.
              </div>
            ) : (
              (logsQuery.data ?? []).map((log) => (
                <div
                  key={log.id}
                  className="rounded-xl border border-flow-border bg-white p-3.5 text-xs"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-bold text-flow-ink">{log.title}</span>
                    <MaintenanceStatusBadge status={log.status} />
                  </div>
                  {log.description && (
                    <p className="mt-1 text-flow-ink-soft">{log.description}</p>
                  )}
                  <div className="mt-1.5 flex flex-wrap items-center justify-between gap-2 text-[11px] text-flow-muted tabular-nums">
                    <span>Scheduled: {formatTimestamp(log.scheduledAt)}</span>
                    {log.completedAt && (
                      <span>Completed: {formatTimestamp(log.completedAt)}</span>
                    )}
                  </div>
                  {editable &&
                    (log.status === 'SCHEDULED' || log.status === 'IN_PROGRESS') && (
                      <div className="mt-2.5 flex flex-wrap gap-2 border-t border-flow-border-soft pt-2">
                        {log.status === 'SCHEDULED' && (
                          <button
                            type="button"
                            onClick={() =>
                              updateMutation.mutate({
                                logId: log.id,
                                nextStatus: 'IN_PROGRESS'
                              })
                            }
                            className="rounded-lg border border-amber-300 bg-amber-50 px-2.5 py-1 font-semibold text-amber-900 hover:bg-amber-100"
                          >
                            Start Maintenance
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() =>
                            updateMutation.mutate({
                              logId: log.id,
                              nextStatus: 'COMPLETED'
                            })
                          }
                          className="rounded-lg bg-flow-signal px-2.5 py-1 font-semibold text-white hover:bg-flow-signal-dark"
                        >
                          Complete
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            updateMutation.mutate({
                              logId: log.id,
                              nextStatus: 'CANCELLED'
                            })
                          }
                          className="rounded-lg border border-flow-border px-2.5 py-1 font-semibold text-flow-muted hover:bg-flow-surface"
                        >
                          Cancel
                        </button>
                      </div>
                    )}
                </div>
              ))
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
