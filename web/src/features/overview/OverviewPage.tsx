import { useEffect, useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ExternalLink, RefreshCw, ShieldCheck } from 'lucide-react';
import { getDashboardSummary } from '../../api/dashboard';
import { listDriverSafetyScores } from '../../api/drivers';
import {
  createGeofence,
  listGeofenceEvents,
  listGeofences
} from '../../api/geofences';
import { issueTripTrackingToken } from '../../api/ops';
import { getTripRoute, listTrips } from '../../api/trips';
import { listVehicles } from '../../api/vehicles';
import type { GeofenceZoneType, TripResponse } from '../../api/types';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { CorridorDioramaRibbon } from '../../components/diorama/CorridorDioramaRibbon';
import { PopOutTruckCard } from '../../components/diorama/PopOutTruckCard';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { formatShortDateTime } from '../../lib/format';
import {
  computeTripGeoStats,
  formatDistance,
  getGpsSignalStatus
} from '../../lib/gps';
import { canDispatch } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { TripDetailDrawer } from '../trips/TripDetailDrawer';
import { DriverSafetyPanel } from './DriverSafetyPanel';
import { GeofenceManagerDrawer } from './GeofenceManagerDrawer';

function isTrackingTokenUsable(trip: TripResponse): boolean {
  if (!trip.trackingToken) return false;
  if (!trip.trackingTokenExpiresAt) return true;
  const expiresAtMs = Date.parse(trip.trackingTokenExpiresAt);
  return Number.isFinite(expiresAtMs) && expiresAtMs > Date.now() + 60_000;
}

export function OverviewPage() {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const setActiveView = useOpsStore((s) => s.setActiveView);
  const selectedTripId = useOpsStore((s) => s.selectedTripId);
  const geofences = useOpsStore((s) => s.geofences);
  const setGeofences = useOpsStore((s) => s.setGeofences);
  const upsertGeofence = useOpsStore((s) => s.upsertGeofence);
  const setGeofenceEvents = useOpsStore((s) => s.setGeofenceEvents);
  const drawingGeofenceMode = useOpsStore((s) => s.drawingGeofenceMode);
  const setDrawingGeofenceMode = useOpsStore((s) => s.setDrawingGeofenceMode);
  const mapFocusTarget = useOpsStore((s) => s.mapFocusTarget);
  const focusMapOn = useOpsStore((s) => s.focusMapOn);
  const addToast = useOpsStore((s) => s.addToast);

  const [nowMs, setNowMs] = useState(() => Date.now());
  const [focusedTripId, setFocusedTripId] = useState<number | null>(null);
  const dispatchEnabled = canDispatch(user?.role);

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 15_000);
    return () => clearInterval(timer);
  }, []);

  const geofencesQuery = useQuery({
    queryKey: ['geofences'],
    queryFn: listGeofences,
    enabled: dispatchEnabled
  });

  const geofenceEventsQuery = useQuery({
    queryKey: ['geofence-events'],
    queryFn: () => listGeofenceEvents(40),
    enabled: dispatchEnabled
  });

  const summaryQuery = useQuery({
    queryKey: ['dashboard', 'summary'],
    queryFn: getDashboardSummary
  });

  const tripsQuery = useQuery({
    queryKey: ['trips'],
    queryFn: listTrips
  });

  const vehiclesQuery = useQuery({
    queryKey: ['vehicles'],
    queryFn: listVehicles,
    enabled: dispatchEnabled
  });

  const safetyQuery = useQuery({
    queryKey: ['driver-safety-scores'],
    queryFn: listDriverSafetyScores,
    enabled: dispatchEnabled
  });

  useEffect(() => {
    if (geofencesQuery.data) {
      setGeofences(geofencesQuery.data);
    }
  }, [geofencesQuery.data, setGeofences]);

  useEffect(() => {
    if (geofenceEventsQuery.data) {
      setGeofenceEvents(geofenceEventsQuery.data);
    }
  }, [geofenceEventsQuery.data, setGeofenceEvents]);

  const handleSaveDrawnGeofence = async (payload: {
    name: string;
    zoneType: GeofenceZoneType;
    polygon: [number, number][];
  }) => {
    try {
      const created = await createGeofence(payload);
      upsertGeofence(created);
      void queryClient.invalidateQueries({ queryKey: ['geofences'] });
      setDrawingGeofenceMode(false);
      addToast(`Created ${created.zoneType} geofence "${created.name}"`, 'success');
    } catch (err) {
      addToast(
        err instanceof Error ? err.message : 'Unable to create geofence',
        'error'
      );
    }
  };

  const handleOpenCustomerView = async (trip: TripResponse) => {
    try {
      let token = isTrackingTokenUsable(trip) ? trip.trackingToken : null;
      if (!token) {
        const updated = await issueTripTrackingToken(trip.id);
        token = updated.trackingToken;
        void queryClient.invalidateQueries({ queryKey: ['trips'] });
        void queryClient.invalidateQueries({ queryKey: ['trip', trip.id] });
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

  const summary = summaryQuery.data;
  const trips = useMemo(
    () => (Array.isArray(tripsQuery.data) ? tripsQuery.data : []),
    [tripsQuery.data]
  );
  const activeTrips = useMemo(
    () => trips.filter((t) => t && t.status === 'IN_PROGRESS'),
    [trips]
  );
  const vehicles = useMemo(
    () => (Array.isArray(vehiclesQuery.data) ? vehiclesQuery.data : []),
    [vehiclesQuery.data]
  );
  const safetyScores = useMemo(
    () => (Array.isArray(safetyQuery.data) ? safetyQuery.data : []),
    [safetyQuery.data]
  );

  const featuredTrip = useMemo(() => {
    if (focusedTripId !== null) {
      const found = activeTrips.find((t) => t.id === focusedTripId);
      if (found) return found;
    }
    return activeTrips[0] ?? trips[0] ?? null;
  }, [activeTrips, trips, focusedTripId]);

  const featuredVehicle = useMemo(
    () => vehicles.find((v) => v.plateNumber === featuredTrip?.vehiclePlate),
    [vehicles, featuredTrip]
  );

  const featuredSafety = useMemo(
    () => safetyScores.find((s) => s.driverUsername === featuredTrip?.driverUsername),
    [safetyScores, featuredTrip]
  );

  const featuredRouteQuery = useQuery({
    queryKey: ['trip', featuredTrip?.id, 'route'],
    queryFn: () => getTripRoute(featuredTrip!.id),
    enabled: typeof featuredTrip?.id === 'number'
  });

  const featuredRouteCoords = useMemo(
    () => featuredRouteQuery.data?.coordinates ?? [],
    [featuredRouteQuery.data]
  );

  const hasLoadError = summaryQuery.isError || tripsQuery.isError;

  const featuredGeo = useMemo(
    () => (featuredTrip ? computeTripGeoStats(featuredTrip) : null),
    [featuredTrip]
  );

  const featuredSignal = useMemo(
    () => (featuredTrip ? getGpsSignalStatus(featuredTrip, nowMs) : null),
    [featuredTrip, nowMs]
  );

  const featuredDistance = useMemo(() => {
    if (
      featuredGeo &&
      featuredGeo.remainingMeters !== null &&
      featuredTrip?.status === 'IN_PROGRESS'
    ) {
      return {
        caption: 'Remaining',
        label: formatDistance(featuredGeo.remainingMeters)
      };
    }
    const trackedMeters = featuredRouteQuery.data?.totalDistanceMeters ?? 0;
    if (trackedMeters > 0) {
      return {
        caption: 'Tracked',
        label: formatDistance(trackedMeters)
      };
    }
    if (featuredGeo && featuredGeo.totalMeters !== null) {
      return {
        caption: 'Distance',
        label: formatDistance(featuredGeo.totalMeters)
      };
    }
    return { caption: 'Tracked', label: '—' };
  }, [featuredGeo, featuredRouteQuery.data, featuredTrip?.status]);

  const activeCount = summary?.activeTrips ?? activeTrips.length;

  return (
    <div className="space-y-5">
      {/* Server waking / error banner */}
      {hasLoadError && (
        <div
          role="status"
          className="diorama-tile flex flex-wrap items-center justify-between gap-2 border border-diorama-amber/40 bg-diorama-amber-soft px-4 py-3 text-xs text-diorama-amber"
        >
          <span className="font-semibold">
            Unable to reach the server right now (it may still be waking from idle).
          </span>
          <button
            type="button"
            onClick={() => {
              void summaryQuery.refetch();
              void tripsQuery.refetch();
            }}
            className="inline-flex items-center gap-1 rounded-full bg-diorama-ink px-3 py-1 font-bold text-diorama-surface hover:bg-diorama-ink-soft"
          >
            <RefreshCw className="h-3 w-3" />
            Retry
          </button>
        </div>
      )}

      {/* Calm Monochrome Fleet Summary Bar */}
      <section className="diorama-card grid grid-cols-2 divide-y divide-diorama-divider sm:grid-cols-4 sm:divide-x sm:divide-y-0">
        <div className="px-5 py-3.5">
          <div className="text-xs font-semibold text-diorama-muted">Active Trips</div>
          <div className="mt-1 flex items-baseline gap-2">
            <span
              className={`diorama-mono text-2xl font-extrabold ${
                activeCount > 0 ? 'text-diorama-coral-ink' : 'text-diorama-ink'
              }`}
            >
              {activeCount}
            </span>
            <span className="text-xs text-diorama-muted">in transit</span>
          </div>
        </div>
        <div className="px-5 py-3.5">
          <div className="text-xs font-semibold text-diorama-muted">Assigned</div>
          <div className="mt-1 flex items-baseline gap-2">
            <span className="diorama-mono text-2xl font-extrabold text-diorama-ink">
              {summary?.assignedTrips ?? '—'}
            </span>
            <span className="text-xs text-diorama-muted">queued</span>
          </div>
        </div>
        <div className="px-5 py-3.5">
          <div className="text-xs font-semibold text-diorama-muted">Completed</div>
          <div className="mt-1 flex items-baseline gap-2">
            <span className="diorama-mono text-2xl font-extrabold text-diorama-ink">
              {summary?.completedTrips ?? '—'}
            </span>
            <span className="text-xs text-diorama-muted">delivered</span>
          </div>
        </div>
        <div className="px-5 py-3.5">
          <div className="text-xs font-semibold text-diorama-muted">Ready Vehicles</div>
          <div className="mt-1 flex items-baseline gap-2">
            <span className="diorama-mono text-2xl font-extrabold text-diorama-ink">
              {summary?.availableVehicles ?? '—'}
            </span>
            <span className="text-xs text-diorama-muted">available</span>
          </div>
        </div>
      </section>

      {/* Active Route Summary Bar (in normal flow — never collides with header or map) */}
      {featuredTrip && (
        <CorridorDioramaRibbon
          origin={featuredTrip.origin}
          destination={featuredTrip.destination}
          departedLabel={
            featuredTrip.startedAt
              ? `${new Date(featuredTrip.startedAt).toLocaleTimeString([], {
                  hour: '2-digit',
                  minute: '2-digit'
                })} · Departed`
              : 'Assigned'
          }
          etaLabel={
            featuredTrip.status === 'COMPLETED'
              ? 'Delivered'
              : featuredTrip.etaMinutes > 0
                ? `ETA ${featuredTrip.etaMinutes}m`
                : featuredTrip.status.replace('_', ' ')
          }
          vehiclePlate={featuredTrip.vehiclePlate}
          speedLabel={
            featuredGeo &&
            featuredGeo.remainingMeters !== null &&
            featuredTrip.status === 'IN_PROGRESS'
              ? `${formatDistance(featuredGeo.remainingMeters)} left`
              : featuredSignal?.label
          }
          progressPercent={featuredGeo?.progressPercent ?? null}
          live={featuredTrip.status === 'IN_PROGRESS'}
          onClick={() => {
            if (
              typeof featuredTrip.latitude === 'number' &&
              typeof featuredTrip.longitude === 'number'
            ) {
              focusMapOn(
                featuredTrip.latitude,
                featuredTrip.longitude,
                featuredTrip.code,
                13.5
              );
            }
          }}
        />
      )}

      {/* Primary Stage: Crisp 2D Live Fleet Map + Docked Selected Trip Panel (Zero Overlaps) */}
      <section
        className={
          featuredTrip
            ? 'grid gap-5 xl:grid-cols-[minmax(0,1fr)_330px]'
            : 'grid gap-5'
        }
      >
        <h2 className="sr-only">Live Fleet Map</h2>

        <div className="min-w-0">
          <LiveTrackingMap
            trips={trips}
            geofences={geofences}
            drawingGeofenceMode={drawingGeofenceMode}
            onSaveDrawnGeofence={handleSaveDrawnGeofence}
            onCancelDrawing={() => setDrawingGeofenceMode(false)}
            mapFocusTarget={mapFocusTarget}
            selectedTripId={featuredTrip?.id ?? selectedTripId}
            selectedTripCoordinates={featuredRouteCoords}
            onSelectTrip={(tripId) => {
              setFocusedTripId(tripId);
              openTripDrawer(tripId, 'route');
            }}
            heightClassName="h-[420px] sm:h-[500px] xl:h-[540px]"
          />
        </div>

        {featuredTrip && (
          <div className="min-w-0">
            <PopOutTruckCard
              trip={featuredTrip}
              vehicleModel={featuredVehicle?.model}
              safety={featuredSafety}
              distanceLabel={featuredDistance.label}
              distanceCaption={featuredDistance.caption}
              nowMs={nowMs}
              onInspectPod={() => openTripDrawer(featuredTrip.id, 'pod')}
              onInspectRoute={() => openTripDrawer(featuredTrip.id, 'route')}
              onShareLive={() => void handleOpenCustomerView(featuredTrip)}
            />
          </div>
        )}
      </section>

      {/* Secondary Operations Grid: Active Trips + Driver Safety */}
      <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.15fr)]">
        <section className="diorama-card min-w-0 p-5">
          <div className="flex items-center justify-between gap-2">
            <div>
              <h2 className="text-base font-extrabold tracking-tight text-diorama-ink">
                Active Trips
              </h2>
              <p className="text-xs text-diorama-muted">
                Select a trip to center the map and inspect its GPS trail
              </p>
            </div>
            <button
              type="button"
              onClick={() => setActiveView('trips')}
              className="text-xs font-bold text-diorama-coral-ink hover:underline"
            >
              View all trips
            </button>
          </div>

          <div className="mt-4 space-y-2.5">
            {tripsQuery.isLoading ? (
              <div className="space-y-2.5">
                {[1, 2].map((slot) => (
                  <div
                    key={slot}
                    className="diorama-tile h-24 animate-pulse border border-diorama-border bg-diorama-canvas"
                  />
                ))}
              </div>
            ) : activeTrips.length === 0 ? (
              <div className="diorama-tile border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
                No trips are currently in progress. Dispatch a trip to follow it live on the map.
              </div>
            ) : (
              activeTrips.map((trip) => {
                const isFocused = featuredTrip?.id === trip.id;
                return (
                  <div
                    key={trip.id}
                    className={`diorama-tile border p-3.5 ${
                      isFocused
                        ? 'border-diorama-coral bg-diorama-apricot/45'
                        : 'border-diorama-border bg-diorama-surface hover:border-diorama-ink-soft'
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => {
                        setFocusedTripId(trip.id);
                        if (
                          typeof trip.latitude === 'number' &&
                          typeof trip.longitude === 'number'
                        ) {
                          focusMapOn(trip.latitude, trip.longitude, trip.code, 14);
                        }
                      }}
                      className="w-full text-left"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="diorama-mono text-sm font-extrabold text-diorama-ink">
                            {trip.code}
                          </span>
                          <span className="diorama-mono rounded-full border border-diorama-border bg-diorama-surface px-2 py-0.5 text-xs font-semibold text-diorama-ink-soft">
                            {trip.vehiclePlate}
                          </span>
                        </div>
                        <div className="flex flex-wrap items-center gap-1.5">
                          <GpsSignalBadge trip={trip} nowMs={nowMs} />
                          <TripStatusBadge status={trip.status} />
                        </div>
                      </div>
                      <div className="mt-1.5 text-xs font-medium text-diorama-ink-soft">
                        {trip.origin} → {trip.destination}
                      </div>
                      <div className="diorama-mono mt-1.5 flex flex-wrap items-center justify-between gap-1 text-xs text-diorama-muted">
                        <span>{trip.driverUsername}</span>
                        <span>Last ping: {formatShortDateTime(trip.lastLocationAt)}</span>
                      </div>
                    </button>
                    <div className="mt-2.5 flex items-center justify-between border-t border-diorama-divider pt-2">
                      <button
                        type="button"
                        onClick={() => openTripDrawer(trip.id, 'route')}
                        className="text-xs font-bold text-diorama-ink hover:text-diorama-coral-ink"
                      >
                        Inspect Route &amp; POD
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleOpenCustomerView(trip)}
                        className="inline-flex items-center gap-1 text-xs font-bold text-diorama-coral-ink hover:underline"
                      >
                        <ExternalLink className="h-3.5 w-3.5" />
                        <span>Customer link</span>
                      </button>
                    </div>
                  </div>
                );
              })
            )}
          </div>
        </section>

        {dispatchEnabled ? (
          <DriverSafetyPanel />
        ) : (
          <section className="diorama-card flex flex-col items-center justify-center p-6 text-center">
            <ShieldCheck className="h-7 w-7 text-diorama-ink" />
            <h3 className="mt-2 text-sm font-bold text-diorama-ink">
              Live Updates Connected
            </h3>
            <p className="mt-1 max-w-sm text-xs text-diorama-muted">
              Trip locations and status updates refresh automatically in real time.
            </p>
          </section>
        )}
      </div>

      <GeofenceManagerDrawer />
      <TripDetailDrawer />
    </div>
  );
}
