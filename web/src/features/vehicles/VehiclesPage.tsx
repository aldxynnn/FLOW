import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Wrench } from 'lucide-react';
import {
  createVehicle,
  listVehicles,
  updateVehicleStatus
} from '../../api/vehicles';
import type { VehicleResponse, VehicleStatus } from '../../api/types';
import { VehicleStatusBadge } from '../../components/common/StatusBadge';
import { formatTimestamp } from '../../lib/format';
import { canManageVehicles, VEHICLE_STATUS_LABELS } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { VehicleMaintenanceModal } from './VehicleMaintenanceModal';

export function VehiclesPage() {
  const user = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [statusFilter, setStatusFilter] = useState<'ALL' | VehicleStatus>('ALL');
  const [selectedVehicle, setSelectedVehicle] = useState<VehicleResponse | null>(null);
  const [showCreate, setShowCreate] = useState(false);

  const [plateNumber, setPlateNumber] = useState('');
  const [model, setModel] = useState('');
  const [type, setType] = useState('Van');

  const vehiclesQuery = useQuery({
    queryKey: ['vehicles'],
    queryFn: listVehicles
  });

  const createMutation = useMutation({
    mutationFn: createVehicle,
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast(`Vehicle ${created.plateNumber} added`, 'success');
      setPlateNumber('');
      setModel('');
      setShowCreate(false);
    },
    onError: (err: Error) => addToast(err.message || 'Failed to add vehicle', 'error')
  });

  const statusMutation = useMutation({
    mutationFn: ({ id, status }: { id: number; status: VehicleStatus }) =>
      updateVehicleStatus(id, status),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast(`${updated.plateNumber} status → ${VEHICLE_STATUS_LABELS[updated.status]}`, 'success');
    },
    onError: (err: Error) => addToast(err.message || 'Failed to update vehicle status', 'error')
  });

  const vehicles = vehiclesQuery.data ?? [];
  const filtered = vehicles.filter((v) =>
    statusFilter === 'ALL' ? true : v.status === statusFilter
  );

  const editable = canManageVehicles(user?.role);

  const handleCreate = (e: FormEvent) => {
    e.preventDefault();
    createMutation.mutate({
      plateNumber: plateNumber.trim().toUpperCase(),
      model: model.trim(),
      type: type.trim()
    });
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-1 rounded-xl border border-flow-border bg-white p-1">
          {(['ALL', 'AVAILABLE', 'ON_TRIP', 'MAINTENANCE'] as const).map((st) => (
            <button
              key={st}
              type="button"
              onClick={() => setStatusFilter(st)}
              className={`rounded-lg px-3 py-1 text-xs font-semibold transition ${
                statusFilter === st
                  ? 'bg-flow-green-soft text-flow-green-dark'
                  : 'text-flow-muted hover:text-flow-ink'
              }`}
            >
              {st === 'ALL' ? 'ALL' : VEHICLE_STATUS_LABELS[st]}
            </button>
          ))}
        </div>

        {editable && (
          <button
            type="button"
            onClick={() => setShowCreate((s) => !s)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-flow-green px-3.5 py-2 text-xs font-semibold text-white hover:bg-flow-green-dark"
          >
            <Plus className="h-4 w-4" />
            Add Vehicle
          </button>
        )}
      </div>

      {showCreate && editable && (
        <form
          onSubmit={handleCreate}
          className="grid gap-3 rounded-2xl border border-flow-border bg-white p-4 text-xs shadow-xs sm:grid-cols-4"
        >
          <input
            type="text"
            required
            placeholder="Plate (e.g. B 1234 XYZ)"
            value={plateNumber}
            onChange={(e) => setPlateNumber(e.target.value)}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <input
            type="text"
            required
            placeholder="Model (e.g. Isuzu Elf)"
            value={model}
            onChange={(e) => setModel(e.target.value)}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <input
            type="text"
            required
            placeholder="Type (Van / Truck)"
            value={type}
            onChange={(e) => setType(e.target.value)}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="rounded-xl bg-flow-green px-4 py-2 font-semibold text-white hover:bg-flow-green-dark"
          >
            {createMutation.isPending ? 'Saving...' : 'Save Vehicle'}
          </button>
        </form>
      )}

      {vehiclesQuery.isError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-xs text-red-800"
        >
          <span>
            {vehiclesQuery.error instanceof Error
              ? vehiclesQuery.error.message
              : 'Unable to load vehicles.'}
          </span>
          <button
            type="button"
            onClick={() => void vehiclesQuery.refetch()}
            className="rounded-md border border-red-300 bg-white px-2.5 py-1 font-semibold text-red-900 hover:bg-red-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="fleet-table overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Plate</th>
                <th className="px-4 py-3">Model &amp; Type</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Last Maintenance</th>
                <th className="px-4 py-3">Next Scheduled</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {vehiclesQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-flow-muted">
                    Loading vehicles...
                  </td>
                </tr>
              ) : vehiclesQuery.isError ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-red-700">
                    Failed to load fleet inventory.
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-flow-muted">
                    No vehicles found.
                  </td>
                </tr>
              ) : (
                filtered.map((vehicle) => (
                  <tr key={vehicle.id} className="hover:bg-flow-surface/70">
                    <td data-label="Plate" className="px-4 py-3 font-bold text-flow-ink">
                      {vehicle.plateNumber}
                    </td>
                    <td data-label="Model & Type" className="px-4 py-3 text-flow-ink-soft">
                      {vehicle.model} • {vehicle.type}
                    </td>
                    <td data-label="Status" className="px-4 py-3">
                      <VehicleStatusBadge status={vehicle.status} />
                    </td>
                    <td data-label="Last Maintenance" className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums">
                      {formatTimestamp(vehicle.lastMaintenanceAt)}
                    </td>
                    <td data-label="Next Scheduled" className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums">
                      {formatTimestamp(vehicle.nextMaintenanceAt)}
                    </td>
                    <td data-label="Actions" className="px-4 py-3">
                      <div className="flex flex-wrap justify-end gap-1.5">
                        {editable && (
                          <select
                            aria-label={`Status for ${vehicle.plateNumber}`}
                            value={vehicle.status}
                            disabled={statusMutation.isPending}
                            onChange={(e) =>
                              statusMutation.mutate({
                                id: vehicle.id,
                                status: e.target.value as VehicleStatus
                              })
                            }
                            className="rounded-lg border border-flow-border bg-flow-surface px-2 py-1 text-xs"
                          >
                            <option value="AVAILABLE">Available</option>
                            <option value="ON_TRIP">On Trip (In Use)</option>
                            <option value="MAINTENANCE">Maintenance</option>
                          </select>
                        )}
                        <button
                          type="button"
                          onClick={() => setSelectedVehicle(vehicle)}
                          className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2.5 py-1 font-semibold text-flow-ink hover:bg-flow-surface"
                        >
                          <Wrench className="h-3.5 w-3.5 text-flow-green" />
                          Maintenance
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <VehicleMaintenanceModal
        vehicle={selectedVehicle}
        onClose={() => setSelectedVehicle(null)}
      />
    </div>
  );
}
