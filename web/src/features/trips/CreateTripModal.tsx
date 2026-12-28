import { type FormEvent, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { X } from 'lucide-react';
import { createTrip } from '../../api/trips';
import type { DriverSummary, VehicleResponse } from '../../api/types';
import { useOpsStore } from '../../stores/opsStore';

interface CreateTripModalProps {
  onClose: () => void;
  vehicles: VehicleResponse[];
  drivers: DriverSummary[];
}

export function CreateTripModal({ onClose, vehicles, drivers }: CreateTripModalProps) {
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [origin, setOrigin] = useState('');
  const [destination, setDestination] = useState('');
  const [vehiclePlate, setVehiclePlate] = useState('');
  const [driverUsername, setDriverUsername] = useState('');
  const [etaMinutes, setEtaMinutes] = useState('45');

  const mutation = useMutation({
    mutationFn: createTrip,
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['trips'] });
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast(`Trip ${created.code} created`, 'success');
      onClose();
    }
  });

  const availableVehicles = vehicles.filter((v) => v.status === 'AVAILABLE');
  const activeDrivers = drivers.filter((d) => d.enabled);

  const selectedPlate =
    availableVehicles.find((v) => v.plateNumber === vehiclePlate)?.plateNumber ??
    (vehiclePlate ? '' : (availableVehicles[0]?.plateNumber ?? ''));
  const selectedDriver =
    activeDrivers.find((d) => d.username === driverUsername)?.username ??
    (driverUsername ? '' : (activeDrivers[0]?.username ?? ''));
  const canCreate =
    Boolean(origin.trim() && destination.trim() && selectedPlate && selectedDriver) &&
    !mutation.isPending;

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!canCreate) return;
    mutation.mutate({
      origin: origin.trim(),
      destination: destination.trim(),
      vehiclePlate: selectedPlate,
      driverUsername: selectedDriver,
      etaMinutes: Number(etaMinutes) || 0
    });
  };

  return (
    <dialog
      aria-label="Create trip"
      className="quick-results trip-create"
      ref={(dialog) => {
        if (dialog && !dialog.open) dialog.showModal();
      }}
      onCancel={(e) => {
        if (mutation.isPending) e.preventDefault();
      }}
      onClose={onClose}
      onClick={(event) => {
        if (event.target === event.currentTarget && !mutation.isPending)
          event.currentTarget.close();
      }}
    >
      <div className="p-5">
        <div className="flex items-center justify-between border-b border-flow-border-soft pb-3">
          <h3 className="text-base font-bold text-flow-ink">Create trip</h3>
          <button
            type="button"
            disabled={mutation.isPending}
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1 text-flow-muted hover:bg-flow-surface hover:text-flow-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-3.5 text-xs">
          <label className="block font-semibold text-flow-ink-soft">
            Origin
            <input
              type="text"
              maxLength={120}
              required
              value={origin}
              onChange={(e) => setOrigin(e.target.value)}
              placeholder="Warehouse A, Jakarta"
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
            />
          </label>

          <label className="block font-semibold text-flow-ink-soft">
            Destination
            <input
              type="text"
              maxLength={120}
              required
              value={destination}
              onChange={(e) => setDestination(e.target.value)}
              placeholder="Hub Bandung"
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
            />
          </label>

          <div className="grid gap-3">
            <label className="block font-semibold text-flow-ink-soft">
              Vehicle
              <select
                required
                value={selectedPlate}
                onChange={(e) => setVehiclePlate(e.target.value)}
                className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
              >
                {vehiclePlate && !selectedPlate && availableVehicles.length > 0 && (
                  <option value="">Choose another vehicle</option>
                )}
                {availableVehicles.length === 0 ? (
                  <option value="">No available vehicles</option>
                ) : (
                  availableVehicles.map((v) => (
                    <option key={v.id} value={v.plateNumber}>
                      {v.plateNumber} ({v.model})
                    </option>
                  ))
                )}
              </select>
            </label>

            <label className="block font-semibold text-flow-ink-soft">
              Driver
              <select
                required
                value={selectedDriver}
                onChange={(e) => setDriverUsername(e.target.value)}
                className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
              >
                {driverUsername && !selectedDriver && activeDrivers.length > 0 && (
                  <option value="">Choose another driver</option>
                )}
                {activeDrivers.length === 0 ? (
                  <option value="">No active drivers</option>
                ) : (
                  activeDrivers.map((d) => (
                    <option key={d.username} value={d.username}>
                      {d.username}
                    </option>
                  ))
                )}
              </select>
            </label>
          </div>

          <label className="block font-semibold text-flow-ink-soft">
            ETA (minutes)
            <input
              type="number"
              min={0}
              value={etaMinutes}
              onChange={(e) => setEtaMinutes(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
            />
          </label>

          {mutation.error && (
            <p role="alert" className="font-medium text-flow-danger">
              {mutation.error.message || 'Couldn’t create the trip. Please try again.'}
            </p>
          )}
          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              disabled={mutation.isPending}
              onClick={onClose}
              className="rounded-xl border border-flow-border px-4 py-2 text-xs font-semibold text-flow-ink-soft hover:bg-flow-surface"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={!canCreate}
              className="rounded-xl bg-flow-signal px-4 py-2 text-xs font-semibold text-white hover:bg-flow-signal-dark disabled:opacity-50"
            >
              {mutation.isPending ? 'Creating…' : 'Create trip'}
            </button>
          </div>
        </form>
      </div>
    </dialog>
  );
}
