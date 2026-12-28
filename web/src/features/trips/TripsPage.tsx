import { isTrackingTokenUsable } from '../../lib/tracking';
import { trackingUrl } from '../../demo/mode';
import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ExternalLink, Plus, Search } from 'lucide-react';
import { listDrivers } from '../../api/drivers';
import { issueTripTrackingToken } from '../../api/ops';
import { assignTrip, cancelTrip, listTrips } from '../../api/trips';
import type { TripResponse, TripStatus } from '../../api/types';
import { listVehicles } from '../../api/vehicles';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { DispatchTime, StatusSwitch, Waypoints } from '../../components/common/Manifest';
import { canCreateTrip, canDispatch } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { CreateTripModal } from './CreateTripModal';
import { TripDetailDrawer } from './TripDetailDrawer';

export function TripsPage() {
  const user = useAuthStore((s) => s.user);
  const dispatchEnabled = canDispatch(user?.role);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const addToast = useOpsStore((s) => s.addToast);
  const queryClient = useQueryClient();

  const initialStatus = useOpsStore((s) => s.tripFilter);
  const [statusFilter, setStatusFilter] = useState<'ALL' | TripStatus>(initialStatus);
  const [search, setSearch] = useState('');
  const [createOpen, setCreateOpen] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 15_000);
    return () => clearInterval(timer);
  }, []);

  const tripsQuery = useQuery({ queryKey: ['trips'], queryFn: listTrips });
  const vehiclesQuery = useQuery({
    queryKey: ['vehicles'],
    queryFn: listVehicles,
    enabled: dispatchEnabled
  });
  const driversQuery = useQuery({
    queryKey: ['drivers'],
    queryFn: listDrivers,
    enabled: dispatchEnabled
  });

  const assignMutation = useMutation({
    mutationFn: ({ id, driverUsername }: { id: number; driverUsername: string }) =>
      assignTrip(id, { driverUsername }),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries({ queryKey: ['trips'] });
      addToast(`Assigned ${updated.code} to ${updated.driverUsername}`, 'success');
    },
    onError: (err: Error) => addToast(err.message || 'Assign failed', 'error')
  });

  const cancelMutation = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason?: string }) => cancelTrip(id, { reason }),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries({ queryKey: ['trips'] });
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast(`Cancelled ${updated.code}`, 'warning');
    },
    onError: (err: Error) => addToast(err.message || 'Cancel failed', 'error')
  });

  const trips = tripsQuery.data ?? [];
  const matches = trips.filter((t) => {
    if (!search.trim()) return true;
    const q = search.trim().toLowerCase();
    return (
      t.code.toLowerCase().includes(q) ||
      t.origin.toLowerCase().includes(q) ||
      t.destination.toLowerCase().includes(q) ||
      t.driverUsername.toLowerCase().includes(q) ||
      t.vehiclePlate.toLowerCase().includes(q)
    );
  });

  const filtered = matches.filter((t) => statusFilter === 'ALL' || t.status === statusFilter);
  const [cancelTarget, setCancelTarget] = useState<TripResponse | null>(null);
  const drivers = driversQuery.data ?? [];

  const handleOpenCustomerView = async (trip: TripResponse) => {
    try {
      let token = isTrackingTokenUsable(trip) ? trip.trackingToken : null;
      if (!token) {
        const updated = await issueTripTrackingToken(trip.id);
        token = updated.trackingToken;
        void queryClient.invalidateQueries({ queryKey: ['trips'] });
      }
      if (token) {
        window.open(trackingUrl(token), '_blank', 'noopener,noreferrer');
      }
    } catch (err) {
      addToast(
        err instanceof Error ? err.message : 'Unable to open customer tracking view',
        'error'
      );
    }
  };

  return (
    <div className="space-y-4">
      <div className="manifest-tools">
        <StatusSwitch
          options={['ALL', 'IN_PROGRESS', 'ASSIGNED', 'COMPLETED', 'CANCELLED'] as const}
          items={matches}
          value={statusFilter}
          onChange={setStatusFilter}
          label={(st) =>
            st === 'IN_PROGRESS' ? 'Active' : st.charAt(0) + st.slice(1).toLowerCase()
          }
        />
        <label className="manifest-search">
          <Search size={17} />
          <input
            type="search"
            aria-label="Filter trips"
            placeholder="Code, route, driver or plate"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
        </label>
        {canCreateTrip(user?.role) && (
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-flow-signal px-3.5 py-2 text-xs font-semibold text-white hover:bg-flow-signal-dark"
          >
            <Plus className="h-4 w-4" />
            New Trip
          </button>
        )}
      </div>

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="fleet-table trip-table overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Trip</th>
                <th className="px-4 py-3">Route</th>
                <th className="px-4 py-3">Driver &amp; Vehicle</th>
                <th className="px-4 py-3">Status &amp; GPS</th>
                <th className="px-4 py-3">Updated</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-flow-muted">
                    {tripsQuery.isLoading
                      ? 'Loading trips…'
                      : tripsQuery.isError
                        ? 'Unable to load trips.'
                        : trips.length === 0
                          ? 'No trips yet.'
                          : 'No trips match these filters.'}
                    {tripsQuery.isError ? (
                      <button
                        onClick={() => void tripsQuery.refetch()}
                        className="ml-2 font-bold text-flow-signal"
                      >
                        Retry
                      </button>
                    ) : (
                      trips.length > 0 && (
                        <button
                          className="ml-2 font-bold text-flow-signal"
                          onClick={() => {
                            setStatusFilter('ALL');
                            setSearch('');
                          }}
                        >
                          Clear filters
                        </button>
                      )
                    )}
                  </td>
                </tr>
              ) : (
                filtered.map((trip) => (
                  <tr key={trip.id} className="hover:bg-flow-surface/70">
                    <td data-label="Trip" className="px-4 py-3 font-mono font-bold text-flow-ink">
                      <button
                        className="hover:underline"
                        onClick={() => openTripDrawer(trip.id, 'route')}
                      >
                        {trip.code}
                      </button>
                    </td>
                    <td data-label="Route" className="px-4 py-3 text-flow-ink-soft">
                      <Waypoints {...trip} />
                    </td>
                    <td data-label="Driver & Vehicle" className="px-4 py-3">
                      <div className="font-semibold text-flow-ink">{trip.driverUsername}</div>
                      <div className="text-[11px] text-flow-muted">{trip.vehiclePlate}</div>
                    </td>
                    <td data-label="Status & GPS" className="px-4 py-3">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <TripStatusBadge status={trip.status} />
                        <GpsSignalBadge trip={trip} nowMs={nowMs} />
                      </div>
                    </td>
                    <td
                      data-label="Updated"
                      className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums"
                    >
                      <DispatchTime
                        value={trip.completedAt ?? trip.lastLocationAt ?? trip.startedAt}
                      />
                    </td>
                    <td data-label="Actions" className="px-4 py-3">
                      <div className="flex flex-wrap justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => openTripDrawer(trip.id, 'route')}
                          className="rounded-lg border border-flow-border bg-white px-2.5 py-1 font-semibold text-flow-ink hover:bg-flow-surface"
                        >
                          Inspect
                        </button>

                        {dispatchEnabled && (
                          <button
                            type="button"
                            onClick={() => void handleOpenCustomerView(trip)}
                            className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1 font-semibold text-flow-signal-dark hover:border-flow-signal"
                          >
                            <ExternalLink className="h-3 w-3" />
                            Customer view
                          </button>
                        )}

                        {dispatchEnabled && trip.status === 'ASSIGNED' && (
                          <>
                            <select
                              aria-label={`Reassign ${trip.code}`}
                              value={trip.driverUsername}
                              onChange={(e) =>
                                assignMutation.mutate({
                                  id: trip.id,
                                  driverUsername: e.target.value
                                })
                              }
                              className="rounded-lg border border-flow-border bg-flow-surface px-2 py-1 text-xs"
                            >
                              {drivers
                                .filter((d) => d.enabled)
                                .map((d) => (
                                  <option key={d.username} value={d.username}>
                                    {d.username}
                                  </option>
                                ))}
                            </select>
                            <button
                              type="button"
                              onClick={() => setCancelTarget(trip)}
                              className="rounded-lg border border-red-200 bg-red-50 px-2.5 py-1 font-semibold text-red-700 hover:bg-red-100"
                            >
                              Cancel
                            </button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {createOpen && (
        <CreateTripModal
          onClose={() => setCreateOpen(false)}
          vehicles={vehiclesQuery.data ?? []}
          drivers={drivers}
        />
      )}

      {cancelTarget && (
        <dialog
          className="quick-results p-6"
          aria-label="Cancel trip"
          ref={(dialog) => {
            if (dialog && !dialog.open) dialog.showModal();
          }}
          onClose={() => setCancelTarget(null)}
        >
          <h2>Cancel {cancelTarget.code}?</h2>
          <Waypoints {...cancelTarget} />
          <p className="text-sm text-flow-muted">
            This removes the assignment for {cancelTarget.driverUsername}. You can’t undo this
            action.
          </p>
          <div className="mt-6 flex justify-end gap-3 text-sm font-bold">
            <button className="p-3" onClick={() => setCancelTarget(null)}>
              Keep trip
            </button>
            <button
              className="rounded-xl bg-flow-danger p-3 text-white"
              onClick={() => {
                cancelMutation.mutate({
                  id: cancelTarget.id,
                  reason: 'Cancelled from Web Console'
                });
                setCancelTarget(null);
              }}
            >
              Cancel trip
            </button>
          </div>
        </dialog>
      )}
      <TripDetailDrawer />
    </div>
  );
}
