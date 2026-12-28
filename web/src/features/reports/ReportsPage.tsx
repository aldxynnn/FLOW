import { reportSummary } from './summary';
import { DispatchTime, Waypoints } from '../../components/common/Manifest';
import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download, SlidersHorizontal, Clock3 } from 'lucide-react';
import { exportTripsCsv, listTrips } from '../../api/trips';
import type { TripStatus } from '../../api/types';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { triggerBlobDownload } from '../../lib/format';
import { useOpsStore } from '../../stores/opsStore';

export function ReportsPage() {
  const addToast = useOpsStore((s) => s.addToast);
  const [status, setStatus] = useState<'' | TripStatus>('');
  const [driverUsername, setDriverUsername] = useState('');
  const [vehiclePlate, setVehiclePlate] = useState('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [exporting, setExporting] = useState(false);

  const tripsQuery = useQuery({
    queryKey: ['trips'],
    queryFn: listTrips
  });

  const trips = useMemo(() => tripsQuery.data ?? [], [tripsQuery.data]);
  const driverSuggestions = useMemo(
    () => Array.from(new Set(trips.map((t) => t.driverUsername))).sort(),
    [trips]
  );
  const plateSuggestions = useMemo(
    () => Array.from(new Set(trips.map((t) => t.vehiclePlate))).sort(),
    [trips]
  );

  // Mirror backend TripService.exportCsv() exact semantics so preview row count matches CSV export.
  const filtered = trips.filter((t) => {
    if (status && t.status !== status) return false;
    const cleanDriver = driverUsername.trim();
    if (cleanDriver && t.driverUsername !== cleanDriver) {
      return false;
    }
    const cleanPlate = vehiclePlate.trim().toUpperCase();
    if (cleanPlate && t.vehiclePlate.toUpperCase() !== cleanPlate) {
      return false;
    }
    if (from) {
      if (!t.startedAt || Date.parse(t.startedAt) < Date.parse(from)) return false;
    }
    if (to) {
      if (!t.startedAt || Date.parse(t.startedAt) > Date.parse(to)) return false;
    }
    return true;
  });

  const [filtersOpen, setFiltersOpen] = useState(false);
  const invalidWindow = !!(from && to && Date.parse(from) > Date.parse(to));
  const { counts, avgMinutes } = reportSummary(filtered);
  const segments = [
    ['Completed', counts.COMPLETED, 'var(--flow-completed)'],
    ['In progress', counts.IN_PROGRESS, '#ff5618'],
    ['Assigned', counts.ASSIGNED, '#f3b34b'],
    ['Cancelled', counts.CANCELLED, '#b42318']
  ] as const;
  const activeFilters = [status, driverUsername.trim(), vehiclePlate.trim(), from, to].filter(
    Boolean
  ).length;
  const handleExportCsv = async () => {
    setExporting(true);
    try {
      const blob = await exportTripsCsv({
        status: status || undefined,
        driverUsername: driverUsername.trim() || undefined,
        vehiclePlate: vehiclePlate.trim().toUpperCase() || undefined,
        from: from ? new Date(from).toISOString() : undefined,
        to: to ? new Date(to).toISOString() : undefined
      });
      triggerBlobDownload(blob, 'flow-trips-export.csv');
      addToast('CSV report downloaded', 'success');
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Export failed';
      addToast(message, 'error');
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className="space-y-4">
      <div className="report-panel rounded-2xl border border-flow-border bg-white p-5 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="waybill-stripe">Trip summary</h2>
          <div className="flex flex-wrap gap-2">
            <button
              className="report-toggle"
              aria-expanded={filtersOpen}
              onClick={() => setFiltersOpen((v) => !v)}
            >
              <SlidersHorizontal size={15} /> Filters
              {activeFilters ? ' (' + activeFilters + ')' : ''}
            </button>
            <button
              type="button"
              disabled={
                exporting ||
                invalidWindow ||
                tripsQuery.isLoading ||
                tripsQuery.isError ||
                !filtered.length
              }
              onClick={handleExportCsv}
              className="inline-flex items-center gap-1.5 rounded-xl bg-flow-signal px-4 py-2 text-xs font-semibold text-white hover:bg-flow-signal-dark disabled:opacity-50"
            >
              <Download className="h-4 w-4" />
              {exporting ? 'Exporting...' : 'Export CSV'}
            </button>
          </div>
        </div>
        {tripsQuery.isSuccess && (
          <div className="report-stats">
            <div>
              <strong>{filtered.length}</strong>
              <p>Matching trips</p>
            </div>
            <div>
              <div className="report-chart" aria-hidden="true">
                {segments.map(
                  ([name, n, color]) =>
                    n > 0 && <div key={name} style={{ flex: n, background: color }} />
                )}
              </div>
              <div className="report-legend">
                {segments.map(([name, n, color]) => (
                  <span key={name}>
                    <i style={{ background: color }} />
                    {name} <b>{n}</b>
                  </span>
                ))}
              </div>
            </div>
            <div>
              <strong>
                {avgMinutes == null
                  ? '—'
                  : (avgMinutes >= 60 ? Math.floor(avgMinutes / 60) + 'h ' : '') +
                    (avgMinutes % 60) +
                    'm'}
              </strong>
              <p className="flex items-center gap-1.5">
                <Clock3 size={14} />
                Avg. completed trip
              </p>
            </div>
          </div>
        )}
        <div className="report-filters" data-open={filtersOpen}>
          <label className="block font-semibold text-flow-ink-soft">
            Status
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value as '' | TripStatus)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            >
              <option value="">All statuses</option>
              <option value="ASSIGNED">Assigned</option>
              <option value="IN_PROGRESS">In progress</option>
              <option value="COMPLETED">Completed</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </label>

          <label className="block font-semibold text-flow-ink-soft">
            Driver (exact)
            <input
              type="text"
              list="report-driver-suggestions"
              placeholder="Username"
              value={driverUsername}
              onChange={(e) => setDriverUsername(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            />
            <datalist id="report-driver-suggestions">
              {driverSuggestions.map((driver) => (
                <option key={driver} value={driver} />
              ))}
            </datalist>
          </label>

          <label className="block font-semibold text-flow-ink-soft">
            Plate (exact)
            <input
              type="text"
              list="report-plate-suggestions"
              placeholder="B 9101 FLW"
              value={vehiclePlate}
              onChange={(e) => setVehiclePlate(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            />
            <datalist id="report-plate-suggestions">
              {plateSuggestions.map((plate) => (
                <option key={plate} value={plate} />
              ))}
            </datalist>
          </label>

          <label className="block font-semibold text-flow-ink-soft">
            Started from
            <input
              type="datetime-local"
              value={from}
              onChange={(e) => setFrom(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            />
          </label>

          <label className="block font-semibold text-flow-ink-soft">
            Started by
            <input
              type="datetime-local"
              value={to}
              onChange={(e) => setTo(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            />
          </label>
        </div>
        {invalidWindow && (
          <p className="mt-3 text-sm text-flow-danger" role="alert">
            Choose an end date after the start date.
          </p>
        )}
        {!!activeFilters && (
          <button
            className="mt-3 text-xs font-bold text-flow-signal"
            onClick={() => {
              setStatus('');
              setDriverUsername('');
              setVehiclePlate('');
              setFrom('');
              setTo('');
            }}
          >
            Clear filters
          </button>
        )}
      </div>

      {tripsQuery.isError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-xs text-red-800"
        >
          <span>Unable to load trips for report preview.</span>
          <button
            type="button"
            onClick={() => void tripsQuery.refetch()}
            className="rounded-md border border-red-300 bg-white px-2.5 py-1 font-semibold text-red-900 hover:bg-red-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="fleet-table report-table overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Route</th>
                <th className="px-4 py-3">Driver</th>
                <th className="px-4 py-3">Plate</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Started</th>
                <th className="px-4 py-3">Completed</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {tripsQuery.isLoading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-flow-muted">
                    Loading trips…
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-flow-muted">
                    No matching trips.
                  </td>
                </tr>
              ) : (
                filtered.map((trip) => (
                  <tr key={trip.id} className="hover:bg-flow-surface/70">
                    <td data-label="Trip" className="px-4 py-3 font-bold text-flow-ink">
                      {trip.code}
                    </td>
                    <td data-label="Route" className="px-4 py-3 text-flow-ink-soft">
                      <Waypoints {...trip} />
                    </td>
                    <td data-label="Driver" className="px-4 py-3">
                      {trip.driverUsername}
                    </td>
                    <td data-label="Vehicle" className="px-4 py-3">
                      {trip.vehiclePlate}
                    </td>
                    <td data-label="Status" className="px-4 py-3">
                      <TripStatusBadge status={trip.status} />
                    </td>
                    <td
                      data-label="Started"
                      className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums"
                    >
                      <DispatchTime value={trip.startedAt} />
                    </td>
                    <td
                      data-label="Completed"
                      className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums"
                    >
                      <DispatchTime value={trip.completedAt} />
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
