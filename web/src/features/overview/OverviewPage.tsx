import { isTrackingTokenUsable } from '../../lib/tracking';
import { Waypoints } from '../../components/common/Manifest';
import { demoMode, trackingUrl } from '../../demo/mode';
import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowUpRight,
  Clock3,
  ListFilter,
  ArrowRight,
  CheckCheck,
  Crosshair,
  ExternalLink,
  ListChecks,
  Pentagon,
  Route,
  Truck,
  Users
} from 'lucide-react';
import { getDashboardSummary } from '../../api/dashboard';
import { createGeofence, listGeofenceEvents, listGeofences } from '../../api/geofences';
import { issueTripTrackingToken } from '../../api/ops';
import { listTrips } from '../../api/trips';
import type { GeofenceZoneType, TripResponse } from '../../api/types';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { getGpsSignalStatus } from '../../lib/gps';
import { formatTimestamp } from '../../lib/format';
import { canDispatch, canViewVehicles } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { reportSummary } from '../reports/summary';
import { DriverSafetyPanel } from './DriverSafetyPanel';
import { GeofenceManagerDrawer } from './GeofenceManagerDrawer';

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
  const setGeofenceDrawerOpen = useOpsStore((s) => s.setGeofenceDrawerOpen);
  const drawingGeofenceMode = useOpsStore((s) => s.drawingGeofenceMode);
  const setDrawingGeofenceMode = useOpsStore((s) => s.setDrawingGeofenceMode);
  const mapFocusTarget = useOpsStore((s) => s.mapFocusTarget);
  const addToast = useOpsStore((s) => s.addToast);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [issuesOnly, setIssuesOnly] = useState(false);
  const clearMapFocus = useOpsStore((s) => s.clearMapFocus);
  const focusMap = useOpsStore((s) => s.focusMapOn);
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
      addToast(err instanceof Error ? err.message : 'Unable to create geofence', 'error');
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
        window.open(trackingUrl(token), '_blank', 'noopener,noreferrer');
      }
    } catch (err) {
      addToast(
        err instanceof Error ? err.message : 'Unable to open customer tracking view',
        'error'
      );
    }
  };

  const summaryQuery = useQuery({
    queryKey: ['dashboard', 'summary'],
    queryFn: getDashboardSummary,
    enabled: dispatchEnabled
  });

  const tripsQuery = useQuery({
    queryKey: ['trips'],
    refetchInterval: demoMode ? 10_000 : false,
    queryFn: listTrips
  });

  const summary = dispatchEnabled ? summaryQuery.data : undefined;
  const trips = Array.isArray(tripsQuery.data) ? tripsQuery.data : [];
  const activeTrips = trips.filter((t) => t && t.status === 'IN_PROGRESS');
  const needsAttention = activeTrips.filter((t) => getGpsSignalStatus(t, nowMs).state !== 'fresh');
  const visibleTrips = issuesOnly ? needsAttention : activeTrips;
  const hasLoadError = (dispatchEnabled && summaryQuery.isError) || tripsQuery.isError;
  // The trips endpoint is scoped to the signed-in driver. The fleet summary is dispatch-only.
  const ownCounts = !dispatchEnabled && tripsQuery.isSuccess ? reportSummary(trips).counts : null;

  const tripStats = [
    {
      label: 'Active Trips',
      value: summary?.activeTrips ?? ownCounts?.IN_PROGRESS ?? '—',
      icon: Route,
      go: () => setActiveView('trips', { trip: 'IN_PROGRESS' })
    },
    {
      label: 'Assigned Trips',
      value: summary?.assignedTrips ?? ownCounts?.ASSIGNED ?? '—',
      icon: ListChecks,
      go: () => setActiveView('trips', { trip: 'ASSIGNED' })
    },
    {
      label: 'Completed Trips',
      value: summary?.completedTrips ?? ownCounts?.COMPLETED ?? '—',
      icon: CheckCheck,
      go: () => setActiveView('trips', { trip: 'COMPLETED' })
    }
  ];
  const kpis = dispatchEnabled
    ? [
        ...tripStats,
        {
          label: 'Available Vehicles',
          value: summary?.availableVehicles ?? '—',
          icon: Truck,
          go: canViewVehicles(user?.role)
            ? () => setActiveView('vehicles', { vehicle: 'AVAILABLE' })
            : undefined
        },
        { label: 'Active Drivers', value: summary?.activeDrivers ?? '—', icon: Users }
      ]
    : tripStats;

  return (
    <div className="space-y-5">
      {hasLoadError && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 text-xs text-amber-800"
        >
          <span>We couldn’t refresh trip data. Check your connection and try again.</span>
          <button
            type="button"
            onClick={() => {
              if (dispatchEnabled) void summaryQuery.refetch();
              void tripsQuery.refetch();
            }}
            className="rounded-md border border-amber-300 bg-white px-2.5 py-1 font-medium text-amber-900 hover:bg-amber-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className={dispatchEnabled ? 'fleet-stats' : 'fleet-stats driver-stats'}>
        {kpis.map(({ label, value, icon: Icon, go }) => {
          const Tile = go ? 'button' : 'div';
          return (
            <Tile key={label} className="fleet-stat" onClick={go}>
              <span>
                <Icon size={16} />
                {label}
              </span>
              <strong>
                {value}
                {go && <ArrowUpRight size={15} />}
              </strong>
            </Tile>
          );
        })}
      </div>

      <div className="fleet-board">
        <section className="map-panel" id="fleet-map">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-flow-ink">
              {dispatchEnabled ? 'Live Fleet Map' : 'My trip map'}
            </h2>
            <div className="flex flex-wrap items-center gap-1.5">
              {mapFocusTarget && (
                <button className="text-xs font-bold text-flow-signal px-2" onClick={clearMapFocus}>
                  Show fleet
                </button>
              )}
              <span className="mr-0.5 text-xs text-flow-muted tabular-nums">
                {activeTrips.length} active trip{activeTrips.length === 1 ? '' : 's'}
              </span>
              {dispatchEnabled && (
                <button
                  type="button"
                  onClick={() => setGeofenceDrawerOpen(true)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-xs font-semibold text-flow-ink shadow-2xs tabular-nums transition hover:border-flow-signal hover:bg-flow-surface"
                >
                  <Pentagon className="h-3.5 w-3.5 text-flow-signal" />
                  Geofences ({geofences.filter((g) => g.active).length})
                </button>
              )}
            </div>
          </div>

          <LiveTrackingMap
            heightClassName="h-[315px] sm:h-[448px]"
            trips={trips}
            geofences={geofences}
            drawingGeofenceMode={drawingGeofenceMode}
            onSaveDrawnGeofence={handleSaveDrawnGeofence}
            onCancelDrawing={() => setDrawingGeofenceMode(false)}
            mapFocusTarget={mapFocusTarget}
            selectedTripId={
              activeTrips.find((t) => t.code === mapFocusTarget?.label)?.id ?? selectedTripId
            }
            onSelectTrip={(tripId) => {
              setActiveView('trips');
              openTripDrawer(tripId, 'route');
            }}
          />
        </section>

        <section className="run-panel">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-flow-ink">Trips in motion</h2>
            <button
              type="button"
              onClick={() => setActiveView('trips')}
              className="flex items-center gap-2 text-xs font-bold text-flow-signal hover:underline"
            >
              View all trips <ArrowRight size={15} />
            </button>
          </div>

          <div className="fleet-active">
            {(issuesOnly || needsAttention.length > 0) && (
              <button
                className="flex w-full items-center justify-between rounded-lg bg-flow-warning-soft px-3 py-2 text-xs font-bold text-flow-warning"
                aria-pressed={issuesOnly}
                onClick={() => setIssuesOnly((v) => !v)}
              >
                <span className="flex items-center gap-2">
                  <ListFilter size={15} />
                  GPS needs attention · {needsAttention.length}
                </span>
                <span>{issuesOnly ? 'Show all' : 'Filter'}</span>
              </button>
            )}
            {tripsQuery.isLoading ? (
              <div className="rounded-xl border border-flow-border bg-flow-surface p-6 text-center text-xs text-flow-muted">
                Loading active trips…
              </div>
            ) : visibleTrips.length === 0 ? (
              <div className="rounded-xl border border-dashed border-flow-border p-6 text-center text-xs text-flow-muted">
                {issuesOnly
                  ? 'All active trips have a recent GPS signal.'
                  : 'No trips are currently in progress.'}
              </div>
            ) : (
              visibleTrips.map((trip) => (
                <div
                  key={trip.id}
                  className="fleet-run"
                  data-located={mapFocusTarget?.label === trip.code}
                >
                  <button
                    type="button"
                    onClick={() => {
                      setActiveView('trips');
                      openTripDrawer(trip.id, 'route');
                    }}
                    className="block w-full text-left"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="font-mono text-sm font-bold text-flow-ink">{trip.code}</span>
                      <GpsSignalBadge trip={trip} nowMs={nowMs} />
                    </div>
                    <Waypoints {...trip} />
                    <div className="mt-1.5 flex flex-wrap items-center justify-between gap-1 text-[11px] text-flow-muted">
                      <span>
                        <span>{trip.driverUsername}</span> ·{' '}
                        <b className="font-mono">{trip.vehiclePlate}</b>
                      </span>
                      <span className="tabular-nums" title={formatTimestamp(trip.lastLocationAt)}>
                        {trip.lastLocationAt && Number.isFinite(Date.parse(trip.lastLocationAt))
                          ? 'Ping ' +
                            new Date(trip.lastLocationAt).toLocaleTimeString([], {
                              hour: '2-digit',
                              minute: '2-digit'
                            })
                          : 'No GPS update'}
                      </span>
                    </div>
                  </button>
                  <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-flow-border-soft pt-3">
                    {trip.latitude != null && trip.longitude != null && (
                      <button
                        type="button"
                        onClick={() => {
                          focusMap(trip.latitude!, trip.longitude!, trip.code, 13);
                          document.getElementById('fleet-map')?.scrollIntoView({ block: 'center' });
                        }}
                        className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-ink"
                      >
                        <Crosshair size={14} /> Locate
                      </button>
                    )}
                    {trip.etaMinutes > 0 && (
                      <span className="run-eta">
                        <Clock3 size={13} /> ETA {trip.etaMinutes} min
                      </span>
                    )}
                    {dispatchEnabled && (
                      <button
                        type="button"
                        onClick={() => void handleOpenCustomerView(trip)}
                        className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-signal hover:underline"
                      >
                        <ExternalLink className="h-3 w-3" />
                        Customer view
                      </button>
                    )}
                  </div>
                </div>
              ))
            )}
          </div>
        </section>
      </div>

      {dispatchEnabled && <DriverSafetyPanel />}

      <GeofenceManagerDrawer />
    </div>
  );
}
