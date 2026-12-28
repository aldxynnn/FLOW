import { useAuthStore } from '../../stores/authStore';
import { canDispatch } from '../../lib/rbac';
import { isTrackingTokenUsable } from '../../lib/tracking';
import { DispatchTime, Waypoints } from '../../components/common/Manifest';
import { trackingUrl } from '../../demo/mode';
import { useEffect } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ExternalLink, X } from 'lucide-react';
import { issueTripTrackingToken } from '../../api/ops';
import { getTrip, getTripRoute } from '../../api/trips';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { RoutePlaybackMap } from '../../components/map/RoutePlaybackMap';
import { type TripDrawerTab, useOpsStore } from '../../stores/opsStore';
import { TripIssuesPanel } from './TripIssuesPanel';
import { TripPodCard } from './TripPodCard';
import { Waybill } from './Waybill';

export function TripDetailDrawer() {
  const dispatchEnabled = useAuthStore((state) => canDispatch(state.user?.role));
  const selectedTripId = useOpsStore((s) => s.selectedTripId);
  const selectedTripTab = useOpsStore((s) => s.selectedTripTab);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const closeTripDrawer = useOpsStore((s) => s.closeTripDrawer);
  const addToast = useOpsStore((s) => s.addToast);
  const queryClient = useQueryClient();

  const tripQuery = useQuery({
    queryKey: ['trip', selectedTripId],
    queryFn: () => getTrip(selectedTripId as number),
    enabled: selectedTripId !== null
  });

  const routeQuery = useQuery({
    queryKey: ['trip-route', selectedTripId],
    queryFn: () => getTripRoute(selectedTripId as number),
    enabled: selectedTripId !== null && selectedTripTab === 'route'
  });

  useEffect(() => {
    if (selectedTripId === null) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') closeTripDrawer();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [selectedTripId, closeTripDrawer]);

  if (selectedTripId === null) return null;

  const trip = tripQuery.data;

  const tabs: { id: TripDrawerTab; label: string }[] = [
    { id: 'route', label: 'Route' },
    { id: 'pod', label: 'Proof of Delivery' },
    { id: 'issues', label: 'Issues' },
    { id: 'waybill', label: 'Waybill' }
  ];

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={trip ? `Trip details for ${trip.code}` : `Trip #${selectedTripId} details`}
      onClick={(e) => {
        if (e.target === e.currentTarget) closeTripDrawer();
      }}
      className="fixed inset-0 z-40 flex justify-end bg-slate-900/25 backdrop-blur-[1px]"
    >
      <div className="trip-drawer flex h-full w-full max-w-2xl flex-col bg-white shadow-2xl">
        <div className="flex items-start justify-between gap-3 border-b border-flow-border px-5 py-4">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-base font-bold text-flow-ink">
                {trip ? trip.code : `Trip #${selectedTripId}`}
              </h2>
              {trip && <TripStatusBadge status={trip.status} />}
              {trip && <GpsSignalBadge trip={trip} />}
            </div>
            {trip && (
              <div>
                <Waypoints {...trip} />
                <p className="text-xs text-flow-muted">
                  {trip.driverUsername} · <b className="font-mono">{trip.vehiclePlate}</b>
                </p>
              </div>
            )}
          </div>

          <div className="drawer-actions flex items-center gap-2">
            {trip && dispatchEnabled && (
              <button
                type="button"
                onClick={async () => {
                  try {
                    let token = isTrackingTokenUsable(trip) ? trip.trackingToken : null;
                    if (!token) {
                      const updated = await issueTripTrackingToken(trip.id);
                      token = updated.trackingToken;
                      void queryClient.invalidateQueries({ queryKey: ['trip', trip.id] });
                      void queryClient.invalidateQueries({ queryKey: ['trips'] });
                    }
                    if (token) {
                      window.open(trackingUrl(token), '_blank', 'noopener,noreferrer');
                    }
                  } catch (err) {
                    addToast(
                      err instanceof Error ? err.message : 'Unable to open customer view',
                      'error'
                    );
                  }
                }}
                className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs font-semibold text-flow-signal-dark hover:border-flow-signal"
              >
                <ExternalLink className="h-3.5 w-3.5" />
                Customer view
              </button>
            )}
            <button
              type="button"
              onClick={closeTripDrawer}
              aria-label="Close trip details"
              className="rounded-lg p-1.5 text-flow-muted hover:bg-flow-surface hover:text-flow-ink"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div className="flex gap-1 border-b border-flow-border bg-flow-surface px-5 pt-2">
          {tabs.map((tab) => {
            const active = selectedTripTab === tab.id;
            return (
              <button
                key={tab.id}
                aria-pressed={active}
                type="button"
                onClick={() => openTripDrawer(selectedTripId, tab.id)}
                className={`rounded-t-lg px-3.5 py-2 text-xs font-semibold transition ${
                  active
                    ? 'border border-b-transparent border-flow-border bg-white text-flow-signal-dark'
                    : 'text-flow-muted hover:text-flow-ink'
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        <div key={selectedTripTab} className="flex-1 overflow-y-auto p-5">
          {selectedTripTab === 'waybill' &&
            (trip ? (
              <Waybill trip={trip} />
            ) : tripQuery.isError ? (
              <button
                className="text-sm font-bold text-flow-signal"
                onClick={() => void tripQuery.refetch()}
              >
                Retry loading waybill
              </button>
            ) : (
              <p role="status" className="text-sm text-flow-muted">
                Loading waybill…
              </p>
            ))}
          {selectedTripTab === 'route' && (
            <div className="space-y-4">
              {trip && (
                <div className="grid grid-cols-3 gap-2 text-xs">
                  <div className="rounded-lg border border-flow-border-soft bg-flow-surface p-2.5">
                    <div className="text-flow-muted">Started</div>
                    <div className="mt-0.5 font-medium text-flow-ink tabular-nums">
                      <DispatchTime value={trip.startedAt} />
                    </div>
                  </div>
                  <div className="rounded-lg border border-flow-border-soft bg-flow-surface p-2.5">
                    <div className="text-flow-muted">Completed</div>
                    <div className="mt-0.5 font-medium text-flow-ink tabular-nums">
                      <DispatchTime value={trip.completedAt} />
                    </div>
                  </div>
                  <div className="rounded-lg border border-flow-border-soft bg-flow-surface p-2.5">
                    <div className="text-flow-muted">ETA</div>
                    <div className="mt-0.5 font-medium text-flow-ink tabular-nums">
                      {trip.status === 'COMPLETED'
                        ? 'Delivered'
                        : trip.status === 'CANCELLED'
                          ? 'Cancelled'
                          : trip.etaMinutes > 0
                            ? trip.etaMinutes + ' min'
                            : '—'}
                    </div>
                  </div>
                </div>
              )}

              {trip?.status === 'IN_PROGRESS' && (
                <div className="space-y-2">
                  <h3 className="text-xs font-bold uppercase tracking-wider text-flow-muted">
                    Live Position
                  </h3>
                  <LiveTrackingMap
                    trips={[trip]}
                    selectedTripId={trip.id}
                    heightClassName="h-[240px]"
                  />
                </div>
              )}

              <div className="space-y-2">
                <h3 className="text-xs font-bold uppercase tracking-wider text-flow-muted">
                  Route History Playback
                </h3>
                {routeQuery.isLoading ? (
                  <div className="rounded-xl border border-flow-border bg-flow-surface p-6 text-center text-xs text-flow-muted">
                    Loading route history...
                  </div>
                ) : routeQuery.isError ? (
                  <div className="rounded-xl border border-red-200 bg-red-50 p-5 text-center text-xs text-red-700">
                    <div>Unable to load route history.</div>
                    <button
                      type="button"
                      onClick={() => void routeQuery.refetch()}
                      className="mt-2 rounded-md border border-red-300 bg-white px-2.5 py-1 font-semibold text-red-800 hover:bg-red-100"
                    >
                      Retry
                    </button>
                  </div>
                ) : routeQuery.data ? (
                  <RoutePlaybackMap route={routeQuery.data} />
                ) : (
                  <div className="rounded-xl border border-dashed border-flow-border p-6 text-center text-xs text-flow-muted">
                    Route data unavailable.
                  </div>
                )}
              </div>
            </div>
          )}

          {selectedTripTab === 'pod' && <TripPodCard tripId={selectedTripId} />}

          {selectedTripTab === 'issues' && <TripIssuesPanel tripId={selectedTripId} />}
        </div>
      </div>
    </div>
  );
}
