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
import { formatTimestamp } from '../../lib/format';
import { canCreateTrip, canDispatch } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { CreateTripModal } from './CreateTripModal';
import { TripDetailDrawer } from './TripDetailDrawer';

export function TripsPage() {
  const user = useAuthStore((s) => s.user);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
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
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-flow-muted" />
            <input
              type="text"
              placeholder="Search code, driver, plate..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className="rounded-xl border border-flow-border bg-white py-2 pl-9 pr-3 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
            />
          </div>

          <div className="flex flex-wrap gap-1 rounded-xl border border-flow-border bg-white p-1">
            {(['ALL', 'IN_PROGRESS', 'ASSIGNED', 'COMPLETED', 'CANCELLED'] as const).map(
              (st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setStatusFilter(st)}
                  className={`rounded-lg px-2.5 py-1 text-xs font-semibold transition ${
                    statusFilter === st
                      ? 'bg-flow-green-soft text-flow-green-dark'
                      : 'text-flow-muted hover:text-flow-ink'
                  }`}
                >
                  {st.replace('_', ' ')}
                </button>
              )
            )}
          </div>
        </div>

        {canCreateTrip(user?.role) && (
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-flow-green px-3.5 py-2 text-xs font-semibold text-white hover:bg-flow-green-dark"
          >
            <Plus className="h-4 w-4" />
            New Trip
          </button>
        )}
      </div>

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="fleet-table overflow-x-auto">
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
                    No trips match the current filter.
                  </td>
                </tr>
              ) : (
                filtered.map((trip) => (
                  <tr key={trip.id} className="hover:bg-flow-surface/70">
                    <td data-label="Trip" className="px-4 py-3 font-bold text-flow-ink">{trip.code}</td>
                    <td data-label="Route" className="px-4 py-3 text-flow-ink-soft">
                      {trip.origin} → {trip.destination}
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
                    <td data-label="Updated" className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums">
                      {formatTimestamp(trip.lastLocationAt ?? trip.completedAt ?? trip.startedAt)}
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

                        <button
                          type="button"
                          onClick={() => void handleOpenCustomerView(trip)}
                          className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1 font-semibold text-flow-green-dark hover:border-flow-green"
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
                              onClick={() =>
                                cancelMutation.mutate({
                                  id: trip.id,
                                  reason: 'Cancelled from Web Console'
                                })
                              }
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

      <CreateTripModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        vehicles={vehiclesQuery.data ?? []}
        drivers={drivers}
      />

      <TripDetailDrawer />
    </div>
  );
}
