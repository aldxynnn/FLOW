import { type FormEvent, useEffect, useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Loader2, MapPin, Search, X } from 'lucide-react';
import { createTrip } from '../../api/trips';
import type {
  DriverSummary,
  GeofenceResponse,
  VehicleResponse
} from '../../api/types';
import { type GeocodedPlace, searchLocations } from '../../lib/geocoding';
import { useOpsStore } from '../../stores/opsStore';

interface CreateTripModalProps {
  open: boolean;
  onClose: () => void;
  vehicles: VehicleResponse[];
  drivers: DriverSummary[];
  geofences?: GeofenceResponse[];
}

interface LocationFieldProps {
  label: string;
  placeholder: string;
  value: string;
  coords: { lat: number; lng: number } | null;
  geofences: GeofenceResponse[];
  onChangeText: (text: string) => void;
  onSelectPlace: (place: GeocodedPlace) => void;
  onClearCoords: () => void;
}

function LocationSearchField({
  label,
  placeholder,
  value,
  coords,
  geofences,
  onChangeText,
  onSelectPlace,
  onClearCoords
}: LocationFieldProps) {
  const [searching, setSearching] = useState(false);
  const [results, setResults] = useState<GeocodedPlace[]>([]);
  const [searchError, setSearchError] = useState<string | null>(null);

  const handleSearch = async () => {
    const q = value.trim();
    if (q.length < 2) {
      setSearchError('Enter at least 2 characters to find map coordinates.');
      return;
    }
    setSearching(true);
    setSearchError(null);
    try {
      const matches = await searchLocations(q);
      setResults(matches);
      if (matches.length === 0) {
        setSearchError('No matching map location found. Try a city or district name.');
      }
    } catch (err) {
      setSearchError(
        err instanceof Error ? err.message : 'Unable to reach address search. Try again shortly.'
      );
    } finally {
      setSearching(false);
    }
  };

  return (
    <div className="space-y-1.5">
      <div className="flex items-center justify-between gap-2">
        <label className="text-xs font-bold text-diorama-ink-soft">{label}</label>
        {coords ? (
          <span className="diorama-mono inline-flex items-center gap-1 rounded-full bg-diorama-mint-soft px-2 py-0.5 text-xs font-bold text-diorama-mint-ink">
            <CheckCircle2 className="h-3 w-3" />
            {coords.lat.toFixed(4)}, {coords.lng.toFixed(4)}
          </span>
        ) : (
          <span className="text-xs text-diorama-muted">
            Find or pick hub to pin on map
          </span>
        )}
      </div>

      <div className="flex gap-1.5">
        <input
          type="text"
          required
          value={value}
          onChange={(e) => {
            onChangeText(e.target.value);
            if (coords) onClearCoords();
            if (results.length > 0) setResults([]);
            if (searchError) setSearchError(null);
          }}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !coords && value.trim().length >= 2) {
              e.preventDefault();
              void handleSearch();
            }
          }}
          placeholder={placeholder}
          className="diorama-control min-w-0 flex-1 border border-diorama-border bg-diorama-canvas px-3 py-2 text-sm text-diorama-ink"
        />
        <button
          type="button"
          onClick={() => void handleSearch()}
          disabled={searching || value.trim().length < 2}
          className="diorama-control inline-flex shrink-0 items-center gap-1 border border-diorama-border bg-diorama-surface px-3 py-2 text-xs font-bold text-diorama-ink hover:bg-diorama-apricot disabled:opacity-50"
        >
          {searching ? (
            <Loader2 className="h-3.5 w-3.5 animate-spin" />
          ) : (
            <Search className="h-3.5 w-3.5 text-diorama-coral-ink" />
          )}
          Search
        </button>
      </div>

      {geofences.length > 0 && (
        <div className="flex flex-wrap items-center gap-1">
          {geofences.slice(0, 4).map((gf) => (
            <button
              key={gf.id}
              type="button"
              onClick={() => {
                onSelectPlace({
                  label: gf.name,
                  latitude: Number(gf.centerLat.toFixed(5)),
                  longitude: Number(gf.centerLng.toFixed(5))
                });
                setResults([]);
                setSearchError(null);
              }}
              className="inline-flex items-center gap-1 rounded-full border border-diorama-border bg-diorama-surface px-2.5 py-0.5 text-xs font-semibold text-diorama-ink-soft hover:border-diorama-coral hover:bg-diorama-apricot hover:text-diorama-ink"
            >
              <MapPin className="h-3 w-3 text-diorama-coral-ink" />
              {gf.name}
            </button>
          ))}
        </div>
      )}

      {searchError && (
        <div className="text-xs font-medium text-diorama-danger">{searchError}</div>
      )}

      {results.length > 0 && (
        <ul className="diorama-tile max-h-36 divide-y divide-diorama-divider overflow-y-auto border border-diorama-border bg-diorama-surface shadow-sm">
          {results.map((item) => (
            <li key={`${item.latitude}-${item.longitude}-${item.label}`}>
              <button
                type="button"
                onClick={() => {
                  onSelectPlace(item);
                  setResults([]);
                  setSearchError(null);
                }}
                className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-xs hover:bg-diorama-apricot"
              >
                <span className="truncate font-semibold text-diorama-ink">
                  {item.label}
                </span>
                <span className="diorama-mono shrink-0 text-xs text-diorama-muted">
                  {item.latitude.toFixed(3)}, {item.longitude.toFixed(3)}
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function CreateTripModal({
  open,
  onClose,
  vehicles,
  drivers,
  geofences = []
}: CreateTripModalProps) {
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [origin, setOrigin] = useState('');
  const [originCoords, setOriginCoords] = useState<{ lat: number; lng: number } | null>(
    null
  );
  const [destination, setDestination] = useState('');
  const [destCoords, setDestCoords] = useState<{ lat: number; lng: number } | null>(
    null
  );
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
      setOriginCoords(null);
      setDestination('');
      setDestCoords(null);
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
  const activeGeofences = geofences.filter((g) => g.active);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    mutation.mutate({
      origin: origin.trim(),
      destination: destination.trim(),
      originLatitude: originCoords?.lat ?? null,
      originLongitude: originCoords?.lng ?? null,
      destinationLatitude: destCoords?.lat ?? null,
      destinationLongitude: destCoords?.lng ?? null,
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
      <div className="diorama-float max-h-[90dvh] w-full max-w-lg overflow-y-auto p-6">
        <div className="flex items-center justify-between border-b border-diorama-divider pb-3">
          <div>
            <h3 className="text-base font-extrabold text-diorama-ink">
              Dispatch New Trip
            </h3>
            <p className="text-xs text-diorama-muted">
              Search or pick a saved hub so map pins and distance match real locations
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-full p-1.5 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-4 text-xs">
          <LocationSearchField
            label="Origin Port / Hub"
            placeholder="e.g. Tanjung Priok, Jakarta"
            value={origin}
            coords={originCoords}
            geofences={activeGeofences}
            onChangeText={setOrigin}
            onSelectPlace={(place) => {
              setOrigin(place.label);
              setOriginCoords({ lat: place.latitude, lng: place.longitude });
            }}
            onClearCoords={() => setOriginCoords(null)}
          />

          <LocationSearchField
            label="Destination Warehouse / City"
            placeholder="e.g. Bandung, Jawa Barat"
            value={destination}
            coords={destCoords}
            geofences={activeGeofences}
            onChangeText={setDestination}
            onSelectPlace={(place) => {
              setDestination(place.label);
              setDestCoords({ lat: place.latitude, lng: place.longitude });
            }}
            onClearCoords={() => setDestCoords(null)}
          />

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
            Estimated ETA (minutes)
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
