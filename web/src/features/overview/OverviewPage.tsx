import { useCallback, useEffect, useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ExternalLink, Mic, Pentagon, Sliders, Smartphone } from 'lucide-react';
import { getDashboardSummary } from '../../api/dashboard';
import {
  listDriverBridgeSessions,
  listRecentPodVerifications
} from '../../api/driverBridge';
import {
  createGeofence,
  listGeofenceEvents,
  listGeofences
} from '../../api/geofences';
import {
  fetchFleetReplay,
  getSimulatorState,
  issueTripTrackingToken,
  listColdChainAlerts
} from '../../api/ops';
import { listTrips } from '../../api/trips';
import type {
  FleetReplayResponse,
  GeofenceZoneType,
  SimVehicleSnapshot,
  TripResponse
} from '../../api/types';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { formatTimestamp } from '../../lib/format';
import { canDispatch, canOperateSimulator } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';
import { PairPhoneModal } from '../bridge/PairPhoneModal';
import { PodVerificationBreakdownCard } from '../trips/PodVerificationBreakdownCard';
import { ColdChainAlertsPanel } from './ColdChainAlertsPanel';
import { DriverSafetyPanel } from './DriverSafetyPanel';
import { GeofenceManagerDrawer } from './GeofenceManagerDrawer';
import { SimulationChaosDrawer } from './SimulationChaosDrawer';
import {
  TimeMachineScrubber,
  type ReplayMode,
  type ReplaySpeed,
  type ReplayWindowMinutes
} from './TimeMachineScrubber';

export function OverviewPage() {
  const user = useAuthStore((s) => s.user);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const setActiveView = useOpsStore((s) => s.setActiveView);
  const selectedTripId = useOpsStore((s) => s.selectedTripId);
  const simulatorRunning = useOpsStore((s) => s.simulatorRunning);
  const simVehicles = useOpsStore((s) => s.simVehicles);
  const activeHazards = useOpsStore((s) => s.activeHazards);
  const selectedSimVehicleId = useOpsStore((s) => s.selectedSimVehicleId);
  const setSelectedSimVehicleId = useOpsStore((s) => s.setSelectedSimVehicleId);
  const setChaosDrawerOpen = useOpsStore((s) => s.setChaosDrawerOpen);
  const applySimulatorTick = useOpsStore((s) => s.applySimulatorTick);
  const bridgeSessions = useOpsStore((s) => s.bridgeSessions);
  const setBridgeSessions = useOpsStore((s) => s.setBridgeSessions);
  const pairPhoneModalOpen = useOpsStore((s) => s.pairPhoneModalOpen);
  const setPairPhoneModalOpen = useOpsStore((s) => s.setPairPhoneModalOpen);
  const recentPodAudits = useOpsStore((s) => s.recentPodAudits);
  const setRecentPodAudits = useOpsStore((s) => s.setRecentPodAudits);
  const geofences = useOpsStore((s) => s.geofences);
  const setGeofences = useOpsStore((s) => s.setGeofences);
  const upsertGeofence = useOpsStore((s) => s.upsertGeofence);
  const setGeofenceEvents = useOpsStore((s) => s.setGeofenceEvents);
  const setGeofenceDrawerOpen = useOpsStore((s) => s.setGeofenceDrawerOpen);
  const drawingGeofenceMode = useOpsStore((s) => s.drawingGeofenceMode);
  const setDrawingGeofenceMode = useOpsStore((s) => s.setDrawingGeofenceMode);
  const setColdChainAlerts = useOpsStore((s) => s.setColdChainAlerts);
  const mapFocusTarget = useOpsStore((s) => s.mapFocusTarget);
  const highlightedVehicleIds = useOpsStore((s) => s.highlightedVehicleIds);
  const highlightedHazardId = useOpsStore((s) => s.highlightedHazardId);
  const setAiPaletteOpen = useOpsStore((s) => s.setAiPaletteOpen);
  const focusMapOn = useOpsStore((s) => s.focusMapOn);
  const addToast = useOpsStore((s) => s.addToast);
  const [nowMs, setNowMs] = useState(() => Date.now());

  // Phase 5: Global Fleet Time-Machine Replay state
  const [replayMode, setReplayMode] = useState<ReplayMode>('LIVE');
  const [replayWindowMinutes, setReplayWindowMinutes] = useState<ReplayWindowMinutes>(15);
  const [replayData, setReplayData] = useState<FleetReplayResponse | null>(null);
  const [replayLoading, setReplayLoading] = useState(false);
  const [replayError, setReplayError] = useState<string | null>(null);
  const [replayBucketIndex, setReplayBucketIndex] = useState(0);
  const [replayPlaying, setReplayPlaying] = useState(false);
  const [replaySpeed, setReplaySpeed] = useState<ReplaySpeed>(4);

  const loadReplayWindow = useCallback(
    async (minutes: ReplayWindowMinutes) => {
      setReplayLoading(true);
      setReplayError(null);
      try {
        const to = new Date();
        const from = new Date(to.getTime() - minutes * 60_000);
        const result = await fetchFleetReplay({
          from: from.toISOString(),
          to: to.toISOString(),
          maxBuckets: 90
        });
        setReplayData(result);
        setReplayBucketIndex(Math.max(0, result.buckets.length - 1));
      } catch (err) {
        setReplayError(
          err instanceof Error ? err.message : 'Unable to load fleet replay history'
        );
      } finally {
        setReplayLoading(false);
      }
    },
    []
  );

  useEffect(() => {
    if (replayMode === 'REPLAY' && canDispatch(user?.role)) {
      void loadReplayWindow(replayWindowMinutes);
    }
  }, [replayMode, replayWindowMinutes, user?.role, loadReplayWindow]);

  const activeReplayBucket = useMemo(() => {
    if (replayMode !== 'REPLAY' || !replayData || replayData.buckets.length === 0) {
      return null;
    }
    const idx = Math.min(replayBucketIndex, replayData.buckets.length - 1);
    return replayData.buckets[idx] ?? null;
  }, [replayMode, replayData, replayBucketIndex]);

  const displayedVehicles: SimVehicleSnapshot[] = useMemo(() => {
    if (replayMode !== 'REPLAY' || !activeReplayBucket) {
      return simVehicles;
    }
    const liveRoutesById = new Map(simVehicles.map((v) => [v.id, v]));
    return activeReplayBucket.vehicles.map((rv) => {
      const liveMatch = liveRoutesById.get(rv.id);
      return {
        id: rv.id,
        tripCode: rv.tripCode,
        vehiclePlate: rv.vehiclePlate,
        corridor: rv.corridor,
        origin: liveMatch?.origin ?? rv.corridor,
        destination: liveMatch?.destination ?? 'Replay Target',
        cargoType: rv.cargoType,
        capacityKg: liveMatch?.capacityKg ?? 10_000,
        cargoWeightKg: liveMatch?.cargoWeightKg ?? 6_500,
        status: rv.status,
        latitude: rv.latitude,
        longitude: rv.longitude,
        bearing: rv.bearing,
        speedKmh: rv.speedKmh,
        etaMinutes: rv.etaMinutes,
        progressPercent: rv.progressPercent,
        routeCoordinates: liveMatch?.routeCoordinates ?? [[rv.longitude, rv.latitude]],
        rescueForVehicleId: liveMatch?.rescueForVehicleId ?? null,
        deadzoneRemainingSeconds: null,
        cargoTempCelsius: rv.cargoTempCelsius,
        doorOpen: rv.doorOpen,
        fuelPercent: rv.fuelPercent ?? undefined,
        lastUpdatedAt: activeReplayBucket.timestamp
      };
    });
  }, [replayMode, activeReplayBucket, simVehicles]);

  const displayedHazards = useMemo(() => {
    if (replayMode === 'REPLAY' && activeReplayBucket) {
      return activeReplayBucket.hazards;
    }
    return activeHazards;
  }, [replayMode, activeReplayBucket, activeHazards]);

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 15_000);
    return () => clearInterval(timer);
  }, []);

  // Hydrate simulator state on Overview mount if user has ops visibility
  useEffect(() => {
    if (!canDispatch(user?.role)) return;
    let cancelled = false;
    getSimulatorState()
      .then((state) => {
        if (!cancelled) {
          applySimulatorTick(state);
        }
      })
      .catch(() => {
        // Simulator state is optional on initial load
      });
    listDriverBridgeSessions()
      .then((sessions) => {
        if (!cancelled) {
          setBridgeSessions(sessions);
        }
      })
      .catch(() => {
        // Optional on initial load
      });
    listRecentPodVerifications()
      .then((audits) => {
        if (!cancelled) {
          setRecentPodAudits(audits);
        }
      })
      .catch(() => {
        // Optional on initial load
      });
    listGeofences()
      .then((zones) => {
        if (!cancelled) {
          setGeofences(zones);
        }
      })
      .catch(() => {
        // Optional on initial load
      });
    listGeofenceEvents(40)
      .then((events) => {
        if (!cancelled) {
          setGeofenceEvents(events);
        }
      })
      .catch(() => {
        // Optional on initial load
      });
    listColdChainAlerts(30)
      .then((alerts) => {
        if (!cancelled) {
          setColdChainAlerts(alerts);
        }
      })
      .catch(() => {
        // Optional on initial load
      });
    return () => {
      cancelled = true;
    };
  }, [
    user?.role,
    applySimulatorTick,
    setBridgeSessions,
    setRecentPodAudits,
    setGeofences,
    setGeofenceEvents,
    setColdChainAlerts
  ]);

  const handleSaveDrawnGeofence = async (payload: {
    name: string;
    zoneType: GeofenceZoneType;
    polygon: [number, number][];
  }) => {
    try {
      const created = await createGeofence(payload);
      upsertGeofence(created);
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
      let token = trip.trackingToken;
      if (!token) {
        const updated = await issueTripTrackingToken(trip.id);
        token = updated.trackingToken;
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
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-sm font-bold text-flow-ink">3D Tactical Fleet Map</h2>
              {replayMode === 'REPLAY' ? (
                <span className="rounded-full border border-slate-300 bg-slate-900 px-2 py-0.5 text-[10px] font-bold text-white tabular-nums">
                  REPLAY • {displayedVehicles.filter((v) => v.status !== 'IDLE').length} trucks
                </span>
              ) : (
                simulatorRunning && (
                  <span className="rounded-full bg-flow-green-soft px-2 py-0.5 text-[10px] font-bold text-flow-green-dark tabular-nums">
                    Twin Live • {simVehicles.filter((v) => v.status !== 'IDLE').length} trucks
                  </span>
                )
              )}
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="mr-0.5 text-xs text-flow-muted tabular-nums">
                {activeTrips.length} active trip{activeTrips.length === 1 ? '' : 's'}
              </span>
              {canDispatch(user?.role) && (
                <>
                  <button
                    type="button"
                    onClick={() => setGeofenceDrawerOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-xs font-semibold text-flow-ink shadow-2xs tabular-nums transition hover:border-flow-green hover:bg-flow-surface"
                  >
                    <Pentagon className="h-3.5 w-3.5 text-flow-green" />
                    Geofences ({geofences.filter((g) => g.active).length})
                  </button>
                  <button
                    type="button"
                    onClick={() => setPairPhoneModalOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-xs font-semibold text-flow-ink shadow-2xs transition hover:border-flow-green hover:bg-flow-surface"
                  >
                    <Smartphone className="h-3.5 w-3.5 text-flow-green" />
                    Pair Your Phone Live
                  </button>
                  <button
                    type="button"
                    onClick={() => setChaosDrawerOpen(true)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-xs font-semibold text-flow-ink shadow-2xs transition hover:border-flow-green hover:bg-flow-surface"
                  >
                    <Sliders className="h-3.5 w-3.5 text-flow-green" />
                    Simulation &amp; Chaos
                  </button>
                  {canOperateSimulator(user?.role) && (
                    <button
                      type="button"
                      onClick={() => setAiPaletteOpen(true)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-flow-green bg-flow-green-soft px-2.5 py-1 text-xs font-semibold text-flow-green-dark shadow-2xs transition hover:bg-flow-green hover:text-white"
                    >
                      <Mic className="h-3.5 w-3.5" />
                      Voice AI
                    </button>
                  )}
                </>
              )}
            </div>
          </div>
          <LiveTrackingMap
            trips={trips}
            simVehicles={displayedVehicles}
            bridgeSessions={replayMode === 'REPLAY' ? [] : bridgeSessions}
            hazards={displayedHazards}
            geofences={geofences}
            drawingGeofenceMode={drawingGeofenceMode}
            onSaveDrawnGeofence={handleSaveDrawnGeofence}
            onCancelDrawing={() => setDrawingGeofenceMode(false)}
            mapFocusTarget={mapFocusTarget}
            highlightedVehicleIds={highlightedVehicleIds}
            highlightedHazardId={highlightedHazardId}
            selectedTripId={selectedTripId}
            selectedSimVehicleId={selectedSimVehicleId}
            onSelectTrip={(tripId) => {
              setActiveView('trips');
              openTripDrawer(tripId, 'route');
            }}
            onSelectSimVehicle={(vid) => setSelectedSimVehicleId(vid)}
          />
          {canDispatch(user?.role) && (
            <TimeMachineScrubber
              mode={replayMode}
              onModeChange={(nextMode) => {
                setReplayMode(nextMode);
                if (nextMode === 'LIVE') {
                  setReplayPlaying(false);
                }
              }}
              windowMinutes={replayWindowMinutes}
              onWindowMinutesChange={(mins) => {
                setReplayPlaying(false);
                setReplayWindowMinutes(mins);
              }}
              replayData={replayData}
              loading={replayLoading}
              error={replayError}
              bucketIndex={replayBucketIndex}
              onBucketIndexChange={setReplayBucketIndex}
              playing={replayPlaying}
              onPlayingChange={setReplayPlaying}
              speed={replaySpeed}
              onSpeedChange={setReplaySpeed}
              onRefresh={() => void loadReplayWindow(replayWindowMinutes)}
              onSelectAnomaly={(marker) =>
                focusMapOn(marker.latitude, marker.longitude, marker.label, 11.5)
              }
            />
          )}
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
            {activeTrips.length === 0 ? (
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

      {canDispatch(user?.role) && <ColdChainAlertsPanel />}

      {canDispatch(user?.role) && <DriverSafetyPanel />}

      {recentPodAudits.length > 0 && (
        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-flow-ink">
              Recent 3-Layer Anti-Fraud POD Audits
            </h2>
            <span className="text-xs text-flow-muted tabular-nums">
              {recentPodAudits.length} recent audit{recentPodAudits.length === 1 ? '' : 's'}
            </span>
          </div>
          <div className="grid gap-3 lg:grid-cols-2">
            {recentPodAudits.slice(0, 4).map((audit) => (
              <PodVerificationBreakdownCard key={audit.id} verification={audit} />
            ))}
          </div>
        </section>
      )}

      <SimulationChaosDrawer />
      <GeofenceManagerDrawer />
      <PairPhoneModal
        open={pairPhoneModalOpen}
        onClose={() => setPairPhoneModalOpen(false)}
        activeTrips={activeTrips}
      />
    </div>
  );
}
