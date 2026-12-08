import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { getDashboardSummary } from '../../api/dashboard';
import { listTrips } from '../../api/trips';
import { GpsSignalBadge } from '../../components/common/GpsSignalBadge';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { LiveTrackingMap } from '../../components/map/LiveTrackingMap';
import { formatTimestamp } from '../../lib/format';
import { useOpsStore } from '../../stores/opsStore';

export function OverviewPage() {
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const setActiveView = useOpsStore((s) => s.setActiveView);
  const selectedTripId = useOpsStore((s) => s.selectedTripId);
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 15_000);
    return () => clearInterval(timer);
  }, []);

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

      <div className="grid gap-5 lg:grid-cols-[minmax(0,1.4fr)_minmax(0,1fr)]">
        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-flow-ink">Live Fleet Map</h2>
            <span className="text-xs text-flow-muted">
              {activeTrips.length} active trip{activeTrips.length === 1 ? '' : 's'}
            </span>
          </div>
          <LiveTrackingMap
            trips={trips}
            selectedTripId={selectedTripId}
            onSelectTrip={(tripId) => {
              setActiveView('trips');
              openTripDrawer(tripId, 'route');
            }}
          />
        </section>

        <section className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs">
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
                <button
                  key={trip.id}
                  type="button"
                  onClick={() => {
                    setActiveView('trips');
                    openTripDrawer(trip.id, 'route');
                  }}
                  className="w-full rounded-xl border border-flow-border-soft bg-flow-surface p-3 text-left transition hover:border-flow-green"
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
                  <div className="mt-1.5 flex items-center justify-between text-[11px] text-flow-muted">
                    <span>
                      {trip.driverUsername} • {trip.vehiclePlate}
                    </span>
                    <span>Last ping: {formatTimestamp(trip.lastLocationAt)}</span>
                  </div>
                </button>
              ))
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
