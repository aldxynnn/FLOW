import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarClock, Plus, Wrench } from 'lucide-react';
import {
  createVehicle,
  listVehicles,
  updateVehicleStatus
} from '../../api/vehicles';
import type { VehicleResponse, VehicleStatus } from '../../api/types';
import { VehicleStatusBadge } from '../../components/common/StatusBadge';
import { IsometricTruck } from '../../components/diorama/CargoIllustrations';
import { formatTimestamp } from '../../lib/format';
import { canManageVehicles, VEHICLE_STATUS_LABELS } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { VehicleMaintenanceModal } from './VehicleMaintenanceModal';

function resolveTruckVariant(vehicle: VehicleResponse): 'truck' | 'van' | 'maintenance' {
  if (vehicle.status === 'MAINTENANCE') return 'maintenance';
  return vehicle.type.toUpperCase().includes('VAN') ? 'van' : 'truck';
}

export function VehiclesPage() {
  const user = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [statusFilter, setStatusFilter] = useState<'ALL' | VehicleStatus>('ALL');
  const [selectedVehicle, setSelectedVehicle] = useState<VehicleResponse | null>(null);
  const [showCreate, setShowCreate] = useState(false);

  const [plateNumber, setPlateNumber] = useState('');
  const [model, setModel] = useState('');
  const [type, setType] = useState('TRUCK');

  const vehiclesQuery = useQuery({
    queryKey: ['vehicles'],
    queryFn: listVehicles
  });

  const createMutation = useMutation({
    mutationFn: createVehicle,
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast(`Vehicle ${created.plateNumber} added to garage`, 'success');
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
      addToast(
        `${updated.plateNumber} status → ${VEHICLE_STATUS_LABELS[updated.status]}`,
        'success'
      );
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to update vehicle status', 'error')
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
    <div className="space-y-5">
      {/* 3D Garage Header & Status Filter Bar */}
      <div className="diorama-card flex flex-wrap items-center justify-between gap-4 px-5 py-4">
        <div>
          <h1 className="text-xl font-extrabold tracking-tight text-diorama-ink">
            3D Fleet Garage
          </h1>
          <p className="mt-0.5 text-xs text-diorama-muted">
            Inspect active bay readiness, status transitions, and maintenance schedules
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <div className="flex flex-wrap gap-1 rounded-full border border-diorama-border bg-diorama-canvas p-1">
            {(['ALL', 'AVAILABLE', 'ON_TRIP', 'MAINTENANCE'] as const).map((st) => (
              <button
                key={st}
                type="button"
                onClick={() => setStatusFilter(st)}
                className={`rounded-full px-3 py-1 text-xs font-bold ${
                  statusFilter === st
                    ? 'bg-diorama-ink text-diorama-surface'
                    : 'text-diorama-muted hover:text-diorama-ink'
                }`}
              >
                {st === 'ALL' ? 'All' : VEHICLE_STATUS_LABELS[st]}
              </button>
            ))}
          </div>

          {editable && (
            <button
              type="button"
              onClick={() => setShowCreate((s) => !s)}
              className="diorama-dark-pill inline-flex items-center gap-1.5 px-4 py-2 text-xs font-bold hover:bg-diorama-ink-soft"
            >
              <span className="flex h-4 w-4 items-center justify-center rounded-full bg-diorama-coral text-diorama-surface">
                <Plus className="h-3 w-3" />
              </span>
              Add Vehicle
            </button>
          )}
        </div>
      </div>

      {showCreate && editable && (
        <form
          onSubmit={handleCreate}
          className="diorama-card grid gap-3 p-5 text-xs sm:grid-cols-4"
        >
          <label className="block font-bold text-diorama-ink-soft">
            Plate Number
            <input
              type="text"
              required
              placeholder="B 9104 FLW"
              value={plateNumber}
              onChange={(e) => setPlateNumber(e.target.value)}
              className="diorama-control diorama-mono mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
            />
          </label>
          <label className="block font-bold text-diorama-ink-soft">
            Vehicle Model
            <input
              type="text"
              required
              placeholder="Isuzu Elf NMR 71"
              value={model}
              onChange={(e) => setModel(e.target.value)}
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
            />
          </label>
          <label className="block font-bold text-diorama-ink-soft">
            Body Type
            <input
              type="text"
              required
              placeholder="TRUCK / VAN"
              value={type}
              onChange={(e) => setType(e.target.value)}
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
            />
          </label>
          <div className="flex items-end">
            <button
              type="submit"
              disabled={createMutation.isPending}
              className="diorama-dark-pill h-10 w-full px-4 text-xs font-bold hover:bg-diorama-ink-soft disabled:opacity-50"
            >
              {createMutation.isPending ? 'Saving...' : 'Register Bay'}
            </button>
          </div>
        </form>
      )}

      {vehiclesQuery.isError && (
        <div
          role="alert"
          className="diorama-tile flex flex-wrap items-center justify-between gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-4 py-3 text-xs text-diorama-danger"
        >
          <span className="font-semibold">
            {vehiclesQuery.error instanceof Error
              ? vehiclesQuery.error.message
              : 'Unable to load vehicles.'}
          </span>
          <button
            type="button"
            onClick={() => void vehiclesQuery.refetch()}
            className="rounded-full bg-diorama-danger px-3 py-1 font-bold text-diorama-surface"
          >
            Retry
          </button>
        </div>
      )}

      {/* 3D Garage Bay Grid */}
      {vehiclesQuery.isLoading ? (
        <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3].map((slot) => (
            <div
              key={slot}
              className="diorama-card h-64 animate-pulse bg-diorama-surface p-5"
            />
          ))}
        </div>
      ) : filtered.length === 0 ? (
        <div className="diorama-card p-10 text-center">
          <IsometricTruck className="mx-auto h-16 w-28 opacity-75" />
          <h2 className="mt-3 text-base font-bold text-diorama-ink">
            No vehicles in this garage bay filter
          </h2>
          <p className="mt-1 text-xs text-diorama-muted">
            Switch status filters or register a new vehicle unit to begin dispatching.
          </p>
        </div>
      ) : (
        <div
          data-testid="vehicles-3d-garage-grid"
          className="grid gap-6 pt-5 sm:grid-cols-2 lg:grid-cols-3"
        >
          {filtered.map((vehicle) => (
            <article
              key={vehicle.id}
              className="diorama-card relative flex flex-col justify-between p-5 pt-6"
            >
              {/* Pop-Out 3D Isometric Truck / Van perched on the Garage Bay */}
              <div className="pointer-events-none absolute -top-7 right-4">
                <IsometricTruck
                  variant={resolveTruckVariant(vehicle)}
                  className="h-18 w-28"
                />
              </div>

              <div>
                <div className="flex flex-wrap items-center gap-2 pr-24">
                  <span className="diorama-mono rounded-full bg-diorama-apricot px-3 py-1 text-xs font-extrabold text-diorama-coral-ink">
                    {vehicle.plateNumber}
                  </span>
                  <VehicleStatusBadge status={vehicle.status} />
                </div>

                <h2 className="mt-3 text-lg font-extrabold tracking-tight text-diorama-ink">
                  {vehicle.model}
                </h2>
                <p className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                  {vehicle.type}
                </p>

                <div className="mt-4 grid grid-cols-2 gap-2 text-xs">
                  <div className="diorama-tile bg-diorama-canvas p-3">
                    <div className="flex items-center gap-1 text-diorama-muted">
                      <CalendarClock className="h-3.5 w-3.5 shrink-0 text-diorama-coral-ink" />
                      <span className="truncate">Last Service</span>
                    </div>
                    <div className="diorama-mono mt-1 truncate font-bold text-diorama-ink">
                      {formatTimestamp(vehicle.lastMaintenanceAt)}
                    </div>
                  </div>
                  <div className="diorama-tile bg-diorama-canvas p-3">
                    <div className="flex items-center gap-1 text-diorama-muted">
                      <Wrench className="h-3.5 w-3.5 shrink-0 text-diorama-mint-ink" />
                      <span className="truncate">Next Due</span>
                    </div>
                    <div className="diorama-mono mt-1 truncate font-bold text-diorama-ink">
                      {formatTimestamp(vehicle.nextMaintenanceAt)}
                    </div>
                  </div>
                </div>

                {vehicle.maintenanceNotes && (
                  <p className="diorama-tile mt-2.5 bg-diorama-apricot px-3 py-2 text-xs text-diorama-ink-soft">
                    {vehicle.maintenanceNotes}
                  </p>
                )}
              </div>

              <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-diorama-divider pt-3.5">
                {editable ? (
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
                    className="diorama-control border border-diorama-border bg-diorama-canvas px-2.5 py-1.5 text-xs font-semibold text-diorama-ink"
                  >
                    <option value="AVAILABLE">Available</option>
                    <option value="ON_TRIP">On Trip (In Use)</option>
                    <option value="MAINTENANCE">Maintenance</option>
                  </select>
                ) : (
                  <span className="text-xs text-diorama-muted">Read-only status</span>
                )}

                <button
                  type="button"
                  onClick={() => setSelectedVehicle(vehicle)}
                  className="inline-flex items-center gap-1.5 rounded-full bg-diorama-ink px-3.5 py-1.5 text-xs font-bold text-diorama-surface hover:bg-diorama-ink-soft"
                >
                  <Wrench className="h-3.5 w-3.5 text-diorama-coral" />
                  Maintenance
                </button>
              </div>
            </article>
          ))}
        </div>
      )}

      <VehicleMaintenanceModal
        vehicle={selectedVehicle}
        onClose={() => setSelectedVehicle(null)}
      />
    </div>
  );
}
