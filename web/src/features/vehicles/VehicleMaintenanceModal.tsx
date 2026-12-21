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
      className="fixed inset-0 z-50 flex items-center justify-center bg-diorama-ink/40 p-4 backdrop-blur-xs"
    >
      <div className="diorama-float flex max-h-[90dvh] w-full max-w-2xl flex-col overflow-hidden">
        <div className="flex items-center justify-between border-b border-diorama-border px-5 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-full bg-diorama-apricot text-diorama-coral-ink">
              <Wrench className="h-4 w-4" />
            </div>
            <div>
              <h3 className="diorama-mono text-sm font-extrabold text-diorama-ink">
                Maintenance — {vehicle.plateNumber}
              </h3>
              <p className="text-xs text-diorama-muted">
                {vehicle.model} ({vehicle.type})
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close maintenance modal"
            className="rounded-full p-2 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-5 overflow-y-auto p-5">
          {editable && (
            <form
              onSubmit={handleSubmit}
              className="diorama-tile space-y-3 border border-diorama-border bg-diorama-canvas p-4 text-xs"
            >
              <div className="font-extrabold text-diorama-ink">Schedule / Log Maintenance</div>
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block font-bold text-diorama-ink-soft">
                  Title
                  <input
                    type="text"
                    required
                    value={title}
                    onChange={(e) => setTitle(e.target.value)}
                    placeholder="Brake & oil service"
                    className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-surface px-3 py-1.5 text-xs text-diorama-ink"
                  />
                </label>
                <label className="block font-bold text-diorama-ink-soft">
                  Scheduled At
                  <input
                    type="datetime-local"
                    required
                    value={scheduledAt}
                    onChange={(e) => setScheduledAt(e.target.value)}
                    className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-surface px-3 py-1.5 text-xs text-diorama-ink"
                  />
                </label>
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block font-bold text-diorama-ink-soft">
                  Initial Status
                  <select
                    value={status}
                    onChange={(e) => setStatus(e.target.value as MaintenanceStatus)}
                    className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-surface px-3 py-1.5 text-xs text-diorama-ink"
                  >
                    <option value="SCHEDULED">SCHEDULED</option>
                    <option value="IN_PROGRESS">IN_PROGRESS</option>
                    <option value="COMPLETED">COMPLETED</option>
                  </select>
                </label>
                <label className="block font-bold text-diorama-ink-soft">
                  Notes
                  <input
                    type="text"
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                    placeholder="Optional service details"
                    className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-surface px-3 py-1.5 text-xs text-diorama-ink"
                  />
                </label>
              </div>
              <div className="flex justify-end">
                <button
                  type="submit"
                  disabled={createMutation.isPending}
                  className="diorama-dark-pill px-4 py-1.5 font-bold hover:bg-diorama-ink-soft disabled:opacity-50"
                >
                  {createMutation.isPending ? 'Saving...' : 'Save Log'}
                </button>
              </div>
            </form>
          )}

          <div className="space-y-2.5">
            <h4 className="text-xs font-extrabold uppercase tracking-wider text-diorama-muted">
              Maintenance History
            </h4>
            {logsQuery.isLoading ? (
              <div className="text-xs text-diorama-muted">Loading logs…</div>
            ) : (logsQuery.data ?? []).length === 0 ? (
              <div className="diorama-tile border border-dashed border-diorama-border p-4 text-center text-xs text-diorama-muted">
                No maintenance records for this vehicle.
              </div>
            ) : (
              (logsQuery.data ?? []).map((log) => (
                <div
                  key={log.id}
                  className="diorama-tile border border-diorama-border bg-diorama-surface p-3.5 text-xs"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-extrabold text-diorama-ink">{log.title}</span>
                    <MaintenanceStatusBadge status={log.status} />
                  </div>
                  {log.description && (
                    <p className="mt-1 text-diorama-ink-soft">{log.description}</p>
                  )}
                  <div className="diorama-mono mt-1.5 flex flex-wrap items-center justify-between gap-2 text-xs text-diorama-muted">
                    <span>Scheduled: {formatTimestamp(log.scheduledAt)}</span>
                    {log.completedAt && (
                      <span>Completed: {formatTimestamp(log.completedAt)}</span>
                    )}
                  </div>
                  {editable &&
                    (log.status === 'SCHEDULED' || log.status === 'IN_PROGRESS') && (
                      <div className="mt-2.5 flex flex-wrap gap-2 border-t border-diorama-divider pt-2">
                        {log.status === 'SCHEDULED' && (
                          <button
                            type="button"
                            onClick={() =>
                              updateMutation.mutate({
                                logId: log.id,
                                nextStatus: 'IN_PROGRESS'
                              })
                            }
                            className="rounded-full border border-diorama-amber/30 bg-diorama-amber-soft px-3 py-1 font-bold text-diorama-amber"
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
                          className="rounded-full bg-diorama-ink px-3 py-1 font-bold text-diorama-surface hover:bg-diorama-ink-soft"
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
                          className="rounded-full border border-diorama-border px-3 py-1 font-bold text-diorama-muted hover:bg-diorama-canvas"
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
