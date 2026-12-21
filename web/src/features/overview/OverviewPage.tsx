import { useEffect, useMemo, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ChevronDown,
  ChevronUp,
  ExternalLink,
  RefreshCw,
  ShieldCheck
} from 'lucide-react';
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
import { formatTimestamp } from '../../lib/format';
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
  const [trayOpen, setTrayOpen] = useState(true);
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
    if (featuredGeo && featuredGeo.remainingMeters !== null && featuredTrip?.status === 'IN_PROGRESS') {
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

  return (
    <div className="relative min-h-dvh w-full overflow-x-clip bg-diorama-canvas">
      {/* Full-bleed Crisp 2D Live Fleet Map */}
      <section className="relative h-[68dvh] min-h-[520px] w-full lg:h-[78dvh] lg:min-h-[600px]">
        <h2 className="sr-only">Live Fleet Map</h2>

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
          heightClassName="h-full"
          fullBleed
        />

        {/* Top-Center Active Route Strip (real coordinates & telemetry only) */}
        {featuredTrip && (
          <div className="pointer-events-none absolute inset-x-0 top-16 z-20 flex justify-center px-4 lg:top-3 lg:px-64">
            <div className="pointer-events-auto w-full max-w-[620px]">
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
            </div>
          </div>
        )}

        {/* Load Error Banner floating cleanly if backend is waking */}
        {hasLoadError && (
          <div
            role="status"
            className="diorama-float absolute left-4 right-4 top-32 z-20 mx-auto flex max-w-xl flex-wrap items-center justify-between gap-2 border-diorama-amber/40 bg-diorama-amber-soft px-4 py-2.5 text-xs text-diorama-amber lg:top-20"
          >
            <span className="font-semibold">
              Operational telemetry is temporarily unreachable (the server may be waking from idle).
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

        {/* Bottom-Right Floating Truck Summary Card */}
        {featuredTrip && (
          <div className="pointer-events-none absolute bottom-10 right-5 z-20 hidden lg:block">
            <div className="pointer-events-auto">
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
          </div>
        )}
      </section>

      {/* Mobile & Tablet Truck Summary Card */}
      {featuredTrip && (
        <div className="px-4 pt-10 lg:hidden">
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

      {/* Lower Diorama Operations Dock: Active Execution, Geofences, Summary & Edge Telematics */}
      <div className="mx-auto max-w-7xl space-y-5 px-4 pb-24 pt-5 md:pb-10 md:pl-22 md:pr-6">
        {/* Compact Corridor Telemetry Strip + Geofence Trigger */}
        <div className="diorama-card flex flex-wrap items-center justify-between gap-4 px-5 py-3.5">
          <div className="flex flex-wrap items-center gap-6">
            <div>
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Active Trips
              </div>
              <div className="diorama-mono text-xl font-extrabold text-diorama-coral-ink">
                {summary?.activeTrips ?? activeTrips.length}
              </div>
            </div>
            <div className="h-8 w-px bg-diorama-divider" />
            <div>
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Assigned
              </div>
              <div className="diorama-mono text-xl font-extrabold text-diorama-ink">
                {summary?.assignedTrips ?? '—'}
              </div>
            </div>
            <div className="h-8 w-px bg-diorama-divider" />
            <div>
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Completed
              </div>
              <div className="diorama-mono text-xl font-extrabold text-diorama-ink">
                {summary?.completedTrips ?? '—'}
              </div>
            </div>
            <div className="h-8 w-px bg-diorama-divider" />
            <div>
              <div className="text-xs font-semibold uppercase tracking-wide text-diorama-muted">
                Ready Fleet
              </div>
              <div className="diorama-mono text-xl font-extrabold text-diorama-mint-ink">
                {summary?.availableVehicles ?? '—'}
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setTrayOpen((v) => !v)}
              className="inline-flex items-center gap-1 rounded-full border border-diorama-border bg-diorama-surface px-3 py-2 text-xs font-semibold text-diorama-ink hover:bg-diorama-canvas"
            >
              {trayOpen ? (
                <>
                  <ChevronUp className="h-3.5 w-3.5" /> Collapse trays
                </>
              ) : (
                <>
                  <ChevronDown className="h-3.5 w-3.5" /> Expand trays
                </>
              )}
            </button>
          </div>
        </div>

        {trayOpen && (
          <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.15fr)]">
            {/* Active Execution Card */}
            <section className="diorama-card min-w-0 p-5">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <h2 className="text-base font-extrabold tracking-tight text-diorama-ink">
                    Active Execution
                  </h2>
                  <p className="text-xs text-diorama-muted">
                    Select an active trip to inspect its live position and GPS trail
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
                  <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
                    Loading active corridors…
                  </div>
                ) : activeTrips.length === 0 ? (
                  <div className="diorama-tile border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
                    No trips are currently in progress. Dispatch a new trip to track it live on the map.
                  </div>
                ) : (
                  activeTrips.map((trip) => {
                    const isFocused = featuredTrip?.id === trip.id;
                    return (
                      <div
                        key={trip.id}
                        className={`diorama-tile border p-3.5 ${
                          isFocused
                            ? 'border-diorama-coral bg-diorama-apricot'
                            : 'border-diorama-border bg-diorama-canvas hover:border-diorama-ink-soft'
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
                              focusMapOn(trip.latitude, trip.longitude, trip.code, 14.5);
                            }
                          }}
                          className="w-full text-left"
                        >
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <div className="flex items-center gap-2">
                              <span className="diorama-mono text-sm font-extrabold text-diorama-ink">
                                {trip.code}
                              </span>
                              <span className="diorama-mono rounded-full bg-diorama-surface px-2 py-0.5 text-xs font-semibold text-diorama-coral-ink">
                                {trip.vehiclePlate}
                              </span>
                            </div>
                            <div className="flex items-center gap-1.5">
                              <GpsSignalBadge trip={trip} nowMs={nowMs} />
                              <TripStatusBadge status={trip.status} />
                            </div>
                          </div>
                          <div className="mt-1.5 text-xs font-medium text-diorama-ink-soft">
                            {trip.origin} → {trip.destination}
                          </div>
                          <div className="diorama-mono mt-1.5 flex flex-wrap items-center justify-between gap-1 text-xs text-diorama-muted">
                            <span>{trip.driverUsername}</span>
                            <span>Last ping: {formatTimestamp(trip.lastLocationAt)}</span>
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
                            Open Customer View
                          </button>
                        </div>
                      </div>
                    );
                  })
                )}
              </div>
            </section>

            {/* Driver Safety Telematics Card */}
            {dispatchEnabled ? (
              <DriverSafetyPanel />
            ) : (
              <section className="diorama-card flex flex-col items-center justify-center p-6 text-center">
                <ShieldCheck className="h-8 w-8 text-diorama-mint-ink" />
                <h3 className="mt-2 text-sm font-bold text-diorama-ink">
                  Corridor Telemetry Active
                </h3>
                <p className="mt-1 max-w-sm text-xs text-diorama-muted">
                  Your live shipment stream is synced over WebSocket with automatic reconnect.
                </p>
              </section>
            )}
          </div>
        )}
      </div>

      <GeofenceManagerDrawer />
      <TripDetailDrawer />
    </div>
  );
}
