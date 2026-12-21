import { useEffect } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ExternalLink, X } from 'lucide-react';
import { issueTripTrackingToken } from '../../api/ops';
import { getTrip, getTripRoute } from '../../api/trips';
import type { TripResponse } from '../../api/types';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { RoutePlaybackMap } from '../../components/map/RoutePlaybackMap';
import { formatTimestamp } from '../../lib/format';
import { type TripDrawerTab, useOpsStore } from '../../stores/opsStore';
import { TripIssuesPanel } from './TripIssuesPanel';
import { TripPodCard } from './TripPodCard';

function isTrackingTokenUsable(trip: TripResponse): boolean {
  if (!trip.trackingToken) return false;
  if (!trip.trackingTokenExpiresAt) return true;
  const expiresAtMs = Date.parse(trip.trackingTokenExpiresAt);
  return Number.isFinite(expiresAtMs) && expiresAtMs > Date.now() + 60_000;
}

export function TripDetailDrawer() {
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
    { id: 'route', label: 'Route & Tracking' },
    { id: 'pod', label: 'Proof of Delivery' },
    { id: 'issues', label: 'Driver Issues' }
  ];

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={trip ? `Trip details for ${trip.code}` : `Trip #${selectedTripId} details`}
      onClick={(e) => {
        if (e.target === e.currentTarget) closeTripDrawer();
      }}
      className="fixed inset-0 z-40 flex justify-end bg-diorama-ink/35 backdrop-blur-xs"
    >
      <div className="flex h-full w-full max-w-2xl flex-col border-l border-diorama-border bg-diorama-surface shadow-lg">
        <div className="flex items-start justify-between gap-3 border-b border-diorama-border px-5 py-4">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="diorama-mono text-lg font-extrabold text-diorama-ink">
                {trip ? trip.code : `Trip #${selectedTripId}`}
              </h2>
              {trip && <TripStatusBadge status={trip.status} />}
              {trip && <GpsSignalBadge trip={trip} />}
            </div>
            {trip && (
              <p className="mt-1 text-xs text-diorama-muted">
                {trip.origin} → {trip.destination} · {trip.driverUsername}{' '}
                <span className="diorama-mono whitespace-nowrap">({trip.vehiclePlate})</span>
              </p>
            )}
          </div>

          <div className="flex shrink-0 items-center gap-2">
            {trip && (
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
                      window.open(
                        `/track/${encodeURIComponent(token)}`,
                        '_blank',
                        'noopener,noreferrer'
                      );
                    }
                  } catch (err) {
                    addToast(
                      err instanceof Error ? err.message : 'Unable to open customer view',
                      'error'
                    );
                  }
                }}
                className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full border border-diorama-border bg-diorama-apricot px-3 py-1.5 text-xs font-bold text-diorama-coral-ink hover:bg-diorama-apricot-deep"
              >
                <ExternalLink className="h-3.5 w-3.5" />
                Open Customer View
              </button>
            )}
            <button
              type="button"
              onClick={closeTripDrawer}
              aria-label="Close trip details"
              className="rounded-full p-2 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div className="flex gap-2 border-b border-diorama-border bg-diorama-canvas px-5 py-2.5">
          {tabs.map((tab) => {
            const active = selectedTripTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => openTripDrawer(selectedTripId, tab.id)}
                className={`rounded-full px-3.5 py-1.5 text-xs font-bold ${
                  active
                    ? 'bg-diorama-ink text-diorama-surface'
                    : 'text-diorama-muted hover:bg-diorama-surface hover:text-diorama-ink'
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        <div className="flex-1 overflow-y-auto p-5">
          {selectedTripTab === 'route' && (
            <div className="space-y-4">
              {trip && (
                <div className="grid grid-cols-2 gap-2.5 text-xs sm:grid-cols-3">
                  <div className="diorama-tile bg-diorama-canvas p-3">
                    <div className="text-diorama-muted">Started</div>
                    <div className="diorama-mono mt-0.5 font-bold text-diorama-ink">
                      {formatTimestamp(trip.startedAt)}
                    </div>
                  </div>
                  <div className="diorama-tile bg-diorama-canvas p-3">
                    <div className="text-diorama-muted">Completed</div>
                    <div className="diorama-mono mt-0.5 font-bold text-diorama-ink">
                      {formatTimestamp(trip.completedAt)}
                    </div>
                  </div>
                  <div className="diorama-tile bg-diorama-apricot p-3">
                    <div className="text-diorama-muted">ETA</div>
                    <div className="diorama-mono mt-0.5 font-extrabold text-diorama-coral-ink">
                      {trip.status === 'COMPLETED'
                        ? 'Delivered'
                        : `${trip.etaMinutes} min`}
                    </div>
                  </div>
                </div>
              )}

              {trip?.status === 'IN_PROGRESS' && (
                <div className="space-y-2">
                  <h3 className="text-xs font-extrabold uppercase tracking-wider text-diorama-muted">
                    Live Position
                  </h3>
                  <LiveTrackingMap
                    trips={[trip]}
                    selectedTripId={trip.id}
                    heightClassName="h-[240px]"
                    showTopControls={false}
                  />
                </div>
              )}

              <div className="space-y-2">
                <h3 className="text-xs font-extrabold uppercase tracking-wider text-diorama-muted">
                  Route History Playback
                </h3>
                {routeQuery.isLoading ? (
                  <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
                    Loading route history…
                  </div>
                ) : routeQuery.isError ? (
                  <div className="diorama-tile border border-diorama-danger/30 bg-diorama-danger-soft p-5 text-center text-xs text-diorama-danger">
                    <div className="font-semibold">Unable to load route history.</div>
                    <button
                      type="button"
                      onClick={() => void routeQuery.refetch()}
                      className="mt-2 rounded-full bg-diorama-danger px-3 py-1 font-bold text-diorama-surface"
                    >
                      Retry
                    </button>
                  </div>
                ) : routeQuery.data ? (
                  <RoutePlaybackMap route={routeQuery.data} />
                ) : (
                  <div className="diorama-tile border border-dashed border-diorama-border p-6 text-center text-xs text-diorama-muted">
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
