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
import { formatTimestamp } from '../../lib/format';
import { canCreateTrip, canDispatch } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { CreateTripModal } from './CreateTripModal';
import { TripDetailDrawer } from './TripDetailDrawer';

export function TripsPage() {
  const user = useAuthStore((s) => s.user);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const geofences = useOpsStore((s) => s.geofences);
  const addToast = useOpsStore((s) => s.addToast);
  const queryClient = useQueryClient();

  const [statusFilter, setStatusFilter] = useState<'ALL' | TripStatus>('ALL');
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
    enabled: canDispatch(user?.role)
  });
  const driversQuery = useQuery({
    queryKey: ['drivers'],
    queryFn: listDrivers,
    enabled: canDispatch(user?.role)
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
    mutationFn: ({ id, reason }: { id: number; reason?: string }) =>
      cancelTrip(id, { reason }),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries({ queryKey: ['trips'] });
      void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
      void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
      addToast(`Cancelled ${updated.code}`, 'warning');
    },
    onError: (err: Error) => addToast(err.message || 'Cancel failed', 'error')
  });

  const trips = tripsQuery.data ?? [];
  const filtered = trips.filter((t) => {
    if (statusFilter !== 'ALL' && t.status !== statusFilter) return false;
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

  const drivers = driversQuery.data ?? [];

  const handleOpenCustomerView = async (trip: TripResponse) => {
    try {
      let token = trip.trackingToken;
      if (!token) {
        const updated = await issueTripTrackingToken(trip.id);
        token = updated.trackingToken;
        void queryClient.invalidateQueries({ queryKey: ['trips'] });
      }
      if (token) {
        window.open(`/track/${encodeURIComponent(token)}`, '_blank', 'noopener,noreferrer');
      }
    } catch (err) {
      addToast(
        err instanceof Error ? err.message : 'Unable to open customer tracking view',
        'error'
      );
    }
  };

  return (
    <div className="space-y-5">
      {/* Header & Filter Bar */}
      <div className="diorama-card flex flex-wrap items-center justify-between gap-4 px-5 py-4">
        <div>
          <h1 className="text-xl font-extrabold tracking-tight text-diorama-ink">
            Dispatch &amp; Trips
          </h1>
          <p className="mt-0.5 text-xs text-diorama-muted">
            Inspect active corridors, replay GPS trajectories with harsh-brake detection, and share customer tracking
          </p>
        </div>

        {canCreateTrip(user?.role) && (
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="diorama-dark-pill inline-flex items-center gap-2 px-4 py-2 text-xs font-bold hover:bg-diorama-ink-soft"
          >
            <span className="flex h-4 w-4 items-center justify-center rounded-full bg-diorama-coral text-diorama-surface">
              <Plus className="h-3 w-3" />
            </span>
            New Trip
          </button>
        )}
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="relative min-w-[240px] flex-1 sm:max-w-xs">
          <Search className="pointer-events-none absolute left-3.5 top-2.5 h-4 w-4 text-diorama-muted" />
          <input
            type="text"
            aria-label="Search trips"
            placeholder="Search code, driver, plate..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="w-full rounded-full border border-diorama-border bg-diorama-surface py-2 pl-10 pr-4 text-xs text-diorama-ink"
          />
        </div>

        <div className="flex flex-wrap gap-1 rounded-full border border-diorama-border bg-diorama-surface p-1">
          {(['ALL', 'IN_PROGRESS', 'ASSIGNED', 'COMPLETED', 'CANCELLED'] as const).map(
            (st) => (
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
                {st.replace('_', ' ')}
              </button>
            )
          )}
        </div>
      </div>

      {tripsQuery.isError && (
        <div
          role="alert"
          className="diorama-tile flex flex-wrap items-center justify-between gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-4 py-3 text-xs text-diorama-danger"
        >
          <span className="font-semibold">Unable to load trips list.</span>
          <button
            type="button"
            onClick={() => void tripsQuery.refetch()}
            className="rounded-full bg-diorama-danger px-3 py-1 font-bold text-diorama-surface"
          >
            Retry
          </button>
        </div>
      )}

      <div className="diorama-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-diorama-border bg-diorama-canvas font-bold uppercase tracking-wider text-diorama-muted">
              <tr>
                <th className="px-4 py-3">Trip</th>
                <th className="px-4 py-3">Corridor Route</th>
                <th className="px-4 py-3">Driver &amp; Vehicle</th>
                <th className="px-4 py-3">Status &amp; GPS</th>
                <th className="px-4 py-3">Updated</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-diorama-divider">
              {tripsQuery.isLoading ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-diorama-muted">
                    Loading trips…
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-diorama-muted">
                    No trips match the current filter.
                  </td>
                </tr>
              ) : (
                filtered.map((trip) => (
                  <tr key={trip.id} className="hover:bg-diorama-canvas">
                    <td className="diorama-mono whitespace-nowrap px-4 py-3 font-extrabold text-diorama-ink">
                      {trip.code}
                    </td>
                    <td className="px-4 py-3 font-medium text-diorama-ink-soft">
                      {trip.origin} → {trip.destination}
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-bold text-diorama-ink">{trip.driverUsername}</div>
                      <span className="diorama-mono mt-0.5 inline-block rounded-full bg-diorama-apricot px-2 py-0.5 text-xs font-semibold text-diorama-coral-ink">
                        {trip.vehiclePlate}
                      </span>
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <TripStatusBadge status={trip.status} />
                        <GpsSignalBadge trip={trip} nowMs={nowMs} />
                      </div>
                    </td>
                    <td className="diorama-mono whitespace-nowrap px-4 py-3 text-diorama-muted">
                      {formatTimestamp(trip.lastLocationAt ?? trip.completedAt ?? trip.startedAt)}
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => openTripDrawer(trip.id, 'route')}
                          className="rounded-full bg-diorama-ink px-3 py-1 font-bold text-diorama-surface hover:bg-diorama-ink-soft"
                        >
                          Inspect
                        </button>

                        <button
                          type="button"
                          onClick={() => void handleOpenCustomerView(trip)}
                          className="inline-flex items-center gap-1 rounded-full border border-diorama-border bg-diorama-canvas px-3 py-1 font-bold text-diorama-coral-ink hover:bg-diorama-apricot"
                        >
                          <ExternalLink className="h-3 w-3" />
                          Open Customer View
                        </button>

                        {canDispatch(user?.role) && trip.status === 'ASSIGNED' && (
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
                              className="diorama-control border border-diorama-border bg-diorama-canvas px-2 py-1 text-xs font-semibold text-diorama-ink"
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
                              onClick={() =>
                                cancelMutation.mutate({
                                  id: trip.id,
                                  reason: 'Cancelled from Web Console'
                                })
                              }
                              className="rounded-full border border-diorama-danger/30 bg-diorama-danger-soft px-3 py-1 font-bold text-diorama-danger hover:opacity-90"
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

      <CreateTripModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        vehicles={vehiclesQuery.data ?? []}
        drivers={drivers}
        geofences={geofences}
      />

      <TripDetailDrawer />
    </div>
  );
}
