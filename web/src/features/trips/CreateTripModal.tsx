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
      addToast(`Trip ${created.code} dispatched`, 'success');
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
      className="fixed inset-0 z-50 flex items-center justify-center bg-diorama-ink/40 p-4 backdrop-blur-xs"
    >
      <div className="diorama-float w-full max-w-md p-6">
        <div className="flex items-center justify-between border-b border-diorama-divider pb-3">
          <h3 className="text-base font-extrabold text-diorama-ink">
            Dispatch New Corridor
          </h3>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-full p-1.5 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-3.5 text-xs">
          <label className="block font-bold text-diorama-ink-soft">
            Origin Port / Hub
            <input
              type="text"
              required
              value={origin}
              onChange={(e) => setOrigin(e.target.value)}
              placeholder="Tanjung Priok Port, Jakarta Utara"
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
            />
          </label>

          <label className="block font-bold text-diorama-ink-soft">
            Destination Warehouse
            <input
              type="text"
              required
              value={destination}
              onChange={(e) => setDestination(e.target.value)}
              placeholder="Cikarang Industrial Hub, Dock B4"
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
            />
          </label>

          <div className="grid grid-cols-2 gap-3">
            <label className="block font-bold text-diorama-ink-soft">
              Vehicle
              <select
                required
                value={vehiclePlate || availableVehicles[0]?.plateNumber || ''}
                onChange={(e) => setVehiclePlate(e.target.value)}
                className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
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

            <label className="block font-bold text-diorama-ink-soft">
              Driver
              <select
                required
                value={driverUsername || activeDrivers[0]?.username || ''}
                onChange={(e) => setDriverUsername(e.target.value)}
                className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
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

          <label className="block font-bold text-diorama-ink-soft">
            ETA (minutes)
            <input
              type="number"
              min={0}
              value={etaMinutes}
              onChange={(e) => setEtaMinutes(e.target.value)}
              className="diorama-control diorama-mono mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
            />
          </label>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-full border border-diorama-border px-4 py-2 text-xs font-bold text-diorama-ink-soft hover:bg-diorama-canvas"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={
                mutation.isPending ||
                availableVehicles.length === 0 ||
                activeDrivers.length === 0
              }
              className="diorama-dark-pill px-5 py-2 text-xs font-bold hover:bg-diorama-ink-soft disabled:opacity-50"
            >
              {mutation.isPending ? 'Dispatching...' : 'Create Trip'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
