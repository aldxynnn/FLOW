import { useEffect, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ExternalLink, Pentagon } from 'lucide-react';
import { getDashboardSummary } from '../../api/dashboard';
import {
  createGeofence,
  listGeofenceEvents,
  listGeofences
} from '../../api/geofences';
import { issueTripTrackingToken } from '../../api/ops';
import { listTrips } from '../../api/trips';
import type { GeofenceZoneType, TripResponse } from '../../api/types';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { formatTimestamp } from '../../lib/format';
import { canDispatch } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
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
  const setGeofenceDrawerOpen = useOpsStore((s) => s.setGeofenceDrawerOpen);
  const drawingGeofenceMode = useOpsStore((s) => s.drawingGeofenceMode);
  const setDrawingGeofenceMode = useOpsStore((s) => s.setDrawingGeofenceMode);
  const mapFocusTarget = useOpsStore((s) => s.mapFocusTarget);
  const addToast = useOpsStore((s) => s.addToast);
  const [nowMs, setNowMs] = useState(() => Date.now());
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

  const summaryQuery = useQuery({
    queryKey: ['dashboard', 'summary'],
    queryFn: getDashboardSummary
  });

  const tripsQuery = useQuery({
    queryKey: ['trips'],
    queryFn: listTrips
  });

  const summary = summaryQuery.data;
  const trips = Array.isArray(tripsQuery.data) ? tripsQuery.data : [];
  const activeTrips = trips.filter((t) => t && t.status === 'IN_PROGRESS');
  const hasLoadError = summaryQuery.isError || tripsQuery.isError;

  const kpis = [
    { label: 'Active Trips', value: summary?.activeTrips ?? '—', accent: 'text-flow-green' },
    { label: 'Assigned Trips', value: summary?.assignedTrips ?? '—', accent: 'text-sky-700' },
    { label: 'Completed Trips', value: summary?.completedTrips ?? '—', accent: 'text-flow-ink' },
    { label: 'Available Vehicles', value: summary?.availableVehicles ?? '—', accent: 'text-emerald-700' },
    { label: 'Active Drivers', value: summary?.activeDrivers ?? '—', accent: 'text-flow-ink' }
  ];

  return (
    <div className="space-y-5">
      {hasLoadError && (
        <div
          role="status"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 text-xs text-amber-800"
        >
          <span>
            Operational telemetry is temporarily unreachable (the server may be waking from idle).
          </span>
          <button
            type="button"
            onClick={() => {
              void summaryQuery.refetch();
              void tripsQuery.refetch();
            }}
            className="rounded-md border border-amber-300 bg-white px-2.5 py-1 font-medium text-amber-900 hover:bg-amber-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
        {kpis.map((kpi) => (
          <div
            key={kpi.label}
            className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs"
          >
            <div className="text-xs font-medium text-flow-muted">{kpi.label}</div>
            <div className={`mt-1.5 text-2xl font-bold tabular-nums ${kpi.accent}`}>
              {kpi.value}
            </div>
          </div>
        ))}
      </div>

      <div className="grid gap-5 lg:grid-cols-[minmax(0,1.45fr)_minmax(0,1fr)]">
        <section className="min-w-0 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-flow-ink">Live Fleet Map</h2>
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="mr-0.5 text-xs text-flow-muted tabular-nums">
                {activeTrips.length} active trip{activeTrips.length === 1 ? '' : 's'}
              </span>
              {dispatchEnabled && (
                <button
                  type="button"
                  onClick={() => setGeofenceDrawerOpen(true)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-xs font-semibold text-flow-ink shadow-2xs tabular-nums transition hover:border-flow-green hover:bg-flow-surface"
                >
                  <Pentagon className="h-3.5 w-3.5 text-flow-green" />
                  Geofences ({geofences.filter((g) => g.active).length})
                </button>
              )}
            </div>
          </div>

          <LiveTrackingMap
            trips={trips}
            geofences={geofences}
            drawingGeofenceMode={drawingGeofenceMode}
            onSaveDrawnGeofence={handleSaveDrawnGeofence}
            onCancelDrawing={() => setDrawingGeofenceMode(false)}
            mapFocusTarget={mapFocusTarget}
            selectedTripId={selectedTripId}
            onSelectTrip={(tripId) => {
              setActiveView('trips');
              openTripDrawer(tripId, 'route');
            }}
          />
        </section>

        <section className="min-w-0 rounded-2xl border border-flow-border bg-white p-4 shadow-xs">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-flow-ink">Active Execution</h2>
            <button
              type="button"
              onClick={() => setActiveView('trips')}
              className="text-xs font-semibold text-flow-green hover:underline"
            >
              View all trips
            </button>
          </div>

          <div className="mt-3 space-y-2.5">
            {tripsQuery.isLoading ? (
              <div className="rounded-xl border border-flow-border bg-flow-surface p-6 text-center text-xs text-flow-muted">
                Loading active trips…
              </div>
            ) : activeTrips.length === 0 ? (
              <div className="rounded-xl border border-dashed border-flow-border p-6 text-center text-xs text-flow-muted">
                No trips are currently in progress.
              </div>
            ) : (
              activeTrips.map((trip) => (
                <div
                  key={trip.id}
                  className="rounded-xl border border-flow-border-soft bg-flow-surface p-3 transition hover:border-flow-green"
                >
                  <button
                    type="button"
                    onClick={() => {
                      setActiveView('trips');
                      openTripDrawer(trip.id, 'route');
                    }}
                    className="w-full text-left"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="text-sm font-bold text-flow-ink">{trip.code}</span>
                      <div className="flex items-center gap-1.5">
                        <GpsSignalBadge trip={trip} nowMs={nowMs} />
                        <TripStatusBadge status={trip.status} />
                      </div>
                    </div>
                    <div className="mt-1 text-xs text-flow-ink-soft">
                      {trip.origin} → {trip.destination}
                    </div>
                    <div className="mt-1.5 flex flex-wrap items-center justify-between gap-1 text-[11px] text-flow-muted">
                      <span>
                        {trip.driverUsername} • {trip.vehiclePlate}
                      </span>
                      <span className="tabular-nums">
                        Last ping: {formatTimestamp(trip.lastLocationAt)}
                      </span>
                    </div>
                  </button>
                  <div className="mt-2 flex justify-end border-t border-flow-border-soft pt-2">
                    <button
                      type="button"
                      onClick={() => void handleOpenCustomerView(trip)}
                      className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-green hover:underline"
                    >
                      <ExternalLink className="h-3 w-3" />
                      Open Customer View
                    </button>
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
