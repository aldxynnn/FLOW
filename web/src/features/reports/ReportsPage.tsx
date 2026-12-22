import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download, RotateCcw } from 'lucide-react';
import { exportTripsCsv, listTrips } from '../../api/trips';
import type { TripStatus } from '../../api/types';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { formatShortDateTime, formatTimestamp, triggerBlobDownload } from '../../lib/format';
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

  const hasFilters = Boolean(status || driverUsername || vehiclePlate || from || to);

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

  const completedCount = filtered.filter((t) => t.status === 'COMPLETED').length;
  const activeCount = filtered.filter((t) => t.status === 'IN_PROGRESS').length;

  const handleResetFilters = () => {
    setStatus('');
    setDriverUsername('');
    setVehiclePlate('');
    setFrom('');
    setTo('');
  };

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
    <div className="space-y-5">
      <div className="diorama-card p-5">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="text-xl font-extrabold tracking-tight text-diorama-ink">
              Trip Reports &amp; CSV Export
            </h1>
            <p className="mt-0.5 text-xs text-diorama-muted">
              Filter completed and active trips by driver, vehicle plate, status, and date range.
            </p>
          </div>
          <div className="flex items-center gap-2">
            {hasFilters && (
              <button
                type="button"
                onClick={handleResetFilters}
                className="diorama-control inline-flex items-center gap-1.5 border border-diorama-border bg-diorama-surface px-3 py-2 text-xs font-bold text-diorama-ink-soft hover:bg-diorama-canvas hover:text-diorama-ink"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                <span>Reset</span>
              </button>
            )}
            <button
              type="button"
              disabled={exporting}
              onClick={handleExportCsv}
              className="diorama-dark-pill inline-flex items-center gap-2 px-4 py-2 text-xs font-bold hover:bg-diorama-ink-soft disabled:opacity-50"
            >
              <Download className="h-3.5 w-3.5 text-diorama-coral" />
              <span>{exporting ? 'Exporting...' : 'Export CSV'}</span>
            </button>
          </div>
        </div>

        {/* Clean Monochrome Summary Band */}
        <div className="diorama-tile mt-4 grid grid-cols-3 divide-x divide-diorama-divider border border-diorama-border bg-diorama-canvas text-xs">
          <div className="px-4 py-3">
            <div className="font-semibold text-diorama-muted">Matching Trips</div>
            <div className="diorama-mono mt-0.5 text-xl font-extrabold text-diorama-ink">
              {filtered.length}
            </div>
          </div>
          <div className="px-4 py-3">
            <div className="font-semibold text-diorama-muted">In Progress</div>
            <div className="diorama-mono mt-0.5 text-xl font-extrabold text-diorama-coral-ink">
              {activeCount}
            </div>
          </div>
          <div className="px-4 py-3">
            <div className="font-semibold text-diorama-muted">Delivered</div>
            <div className="diorama-mono mt-0.5 text-xl font-extrabold text-diorama-ink">
              {completedCount}
            </div>
          </div>
        </div>

        <div className="mt-4 grid gap-3 text-xs sm:grid-cols-2 lg:grid-cols-5">
          <label className="block font-bold text-diorama-ink-soft">
            Status
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value as '' | TripStatus)}
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
            >
              <option value="">All statuses</option>
              <option value="ASSIGNED">Assigned</option>
              <option value="IN_PROGRESS">In progress</option>
              <option value="COMPLETED">Completed</option>
              <option value="CANCELLED">Cancelled</option>
            </select>
          </label>

          <label className="block font-bold text-diorama-ink-soft">
            Driver (exact)
            <input
              type="text"
              list="report-driver-suggestions"
              placeholder="Username"
              value={driverUsername}
              onChange={(e) => setDriverUsername(e.target.value)}
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
            />
            <datalist id="report-driver-suggestions">
              {driverSuggestions.map((driver) => (
                <option key={driver} value={driver} />
              ))}
            </datalist>
          </label>

          <label className="block font-bold text-diorama-ink-soft">
            Vehicle Plate (exact)
            <input
              type="text"
              list="report-plate-suggestions"
              placeholder="B 9101 FLW"
              value={vehiclePlate}
              onChange={(e) => setVehiclePlate(e.target.value)}
              className="diorama-control diorama-mono mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
            />
            <datalist id="report-plate-suggestions">
              {plateSuggestions.map((plate) => (
                <option key={plate} value={plate} />
              ))}
            </datalist>
          </label>

          <label className="block font-bold text-diorama-ink-soft">
            Started From
            <input
              type="datetime-local"
              value={from}
              onChange={(e) => setFrom(e.target.value)}
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
            />
          </label>

          <label className="block font-bold text-diorama-ink-soft">
            Started To
            <input
              type="datetime-local"
              value={to}
              onChange={(e) => setTo(e.target.value)}
              className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
            />
          </label>
        </div>
      </div>

      {tripsQuery.isError && (
        <div
          role="alert"
          className="diorama-tile flex flex-wrap items-center justify-between gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-4 py-3 text-xs text-diorama-danger"
        >
          <span className="font-semibold">Unable to load trips for report preview.</span>
          <button
            type="button"
            onClick={() => void tripsQuery.refetch()}
            className="rounded-full bg-diorama-danger px-3 py-1 font-bold text-diorama-surface"
          >
            Retry
          </button>
        </div>
      )}

      <div className="diorama-card overflow-hidden">
        <div className="diorama-mono border-b border-diorama-divider bg-diorama-canvas px-4 py-2.5 text-xs font-bold text-diorama-muted">
          Preview: {filtered.length} matching trip{filtered.length === 1 ? '' : 's'}
        </div>
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-diorama-border bg-diorama-canvas font-bold uppercase tracking-wider text-diorama-muted">
              <tr>
                <th className="px-3 py-3">Code</th>
                <th className="px-3 py-3">Route</th>
                <th className="px-3 py-3">Driver</th>
                <th className="px-3 py-3">Plate</th>
                <th className="px-3 py-3">Status</th>
                <th className="px-3 py-3">Started</th>
                <th className="px-3 py-3">Completed</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-diorama-divider">
              {tripsQuery.isLoading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-diorama-muted">
                    Loading trips…
                  </td>
                </tr>
              ) : filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-diorama-muted">
                    No matching trips.
                  </td>
                </tr>
              ) : (
                filtered.map((trip) => (
                  <tr key={trip.id} className="hover:bg-diorama-canvas/70">
                    <td className="diorama-mono max-w-[140px] px-3 py-3 font-bold text-diorama-ink">
                      <div className="truncate" title={trip.code}>
                        {trip.code}
                      </div>
                    </td>
                    <td className="max-w-[200px] px-3 py-3 text-diorama-ink-soft">
                      <div className="truncate" title={`${trip.origin} → ${trip.destination}`}>
                        {trip.origin} → {trip.destination}
                      </div>
                    </td>
                    <td className="whitespace-nowrap px-3 py-3 font-semibold text-diorama-ink">
                      {trip.driverUsername}
                    </td>
                    <td className="diorama-mono whitespace-nowrap px-3 py-3 font-semibold text-diorama-ink-soft">
                      {trip.vehiclePlate}
                    </td>
                    <td className="whitespace-nowrap px-3 py-3">
                      <TripStatusBadge status={trip.status} />
                    </td>
                    <td
                      className="diorama-mono whitespace-nowrap px-3 py-3 text-diorama-muted"
                      title={formatTimestamp(trip.startedAt)}
                    >
                      {formatShortDateTime(trip.startedAt)}
                    </td>
                    <td
                      className="diorama-mono whitespace-nowrap px-3 py-3 text-diorama-muted"
                      title={formatTimestamp(trip.completedAt)}
                    >
                      {formatShortDateTime(trip.completedAt)}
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
