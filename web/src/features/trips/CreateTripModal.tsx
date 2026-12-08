import { type FormEvent, useEffect, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { X } from 'lucide-react';
import { createTrip } from '../../api/trips';
import type { DriverSummary, VehicleResponse } from '../../api/types';
import { useOpsStore } from '../../stores/opsStore';

interface CreateTripModalProps {
  open: boolean;
  onClose: () => void;
  vehicles: VehicleResponse[];
  drivers: DriverSummary[];
}

export function CreateTripModal({
  open,
  onClose,
  vehicles,
  drivers
}: CreateTripModalProps) {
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
      setOrigin('');
      setDestination('');
      onClose();
    },
    onError: (err: Error) => {
      addToast(err.message || 'Failed to create trip', 'error');
    }
  });

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  const availableVehicles = vehicles.filter((v) => v.status === 'AVAILABLE');
  const activeDrivers = drivers.filter((d) => d.enabled);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    mutation.mutate({
      origin: origin.trim(),
      destination: destination.trim(),
      vehiclePlate: vehiclePlate || availableVehicles[0]?.plateNumber || '',
      driverUsername: driverUsername || activeDrivers[0]?.username || '',
      etaMinutes: Number(etaMinutes) || 0
    });
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Create New Trip"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/35 p-4 backdrop-blur-[1px]"
    >
      <div className="w-full max-w-md rounded-2xl border border-flow-border bg-white p-5 shadow-xl">
        <div className="flex items-center justify-between border-b border-flow-border-soft pb-3">
          <h3 className="text-base font-bold text-flow-ink">Create New Trip</h3>
          <button
            type="button"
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
              required
              value={destination}
              onChange={(e) => setDestination(e.target.value)}
              placeholder="Hub Bandung"
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
            />
          </label>

          <div className="grid grid-cols-2 gap-3">
            <label className="block font-semibold text-flow-ink-soft">
              Vehicle
              <select
                required
                value={vehiclePlate || availableVehicles[0]?.plateNumber || ''}
                onChange={(e) => setVehiclePlate(e.target.value)}
                className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
              >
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
                value={driverUsername || activeDrivers[0]?.username || ''}
                onChange={(e) => setDriverUsername(e.target.value)}
                className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2 text-sm text-flow-ink"
              >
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

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-xl border border-flow-border px-4 py-2 text-xs font-semibold text-flow-ink-soft hover:bg-flow-surface"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={mutation.isPending || availableVehicles.length === 0 || activeDrivers.length === 0}
              className="rounded-xl bg-flow-green px-4 py-2 text-xs font-semibold text-white hover:bg-flow-green-dark disabled:opacity-50"
            >
              {mutation.isPending ? 'Creating...' : 'Create Trip'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
