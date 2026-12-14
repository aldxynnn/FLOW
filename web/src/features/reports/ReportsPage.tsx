import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Download } from 'lucide-react';
import { exportTripsCsv, listTrips } from '../../api/trips';
import type { TripStatus } from '../../api/types';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { formatTimestamp, triggerBlobDownload } from '../../lib/format';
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
      <div className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-bold text-flow-ink">Trip Reports &amp; CSV Export</h2>
            <p className="text-xs text-flow-muted">
              Filter operational trips by exact driver, vehicle plate, status, and start window.
            </p>
          </div>
          <button
            type="button"
            disabled={exporting}
            onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 rounded-xl bg-flow-green px-4 py-2 text-xs font-semibold text-white hover:bg-flow-green-dark disabled:opacity-50"
          >
            <Download className="h-4 w-4" />
            {exporting ? 'Exporting...' : 'Export CSV'}
          </button>
        </div>

        <div className="mt-4 grid gap-3 text-xs sm:grid-cols-2 lg:grid-cols-5">
          <label className="block font-semibold text-flow-ink-soft">
            Status
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value as '' | TripStatus)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            >
              <option value="">All Statuses</option>
              <option value="ASSIGNED">ASSIGNED</option>
              <option value="IN_PROGRESS">IN_PROGRESS</option>
              <option value="COMPLETED">COMPLETED</option>
              <option value="CANCELLED">CANCELLED</option>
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
            Vehicle Plate (exact)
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
            Started From
            <input
              type="datetime-local"
              value={from}
              onChange={(e) => setFrom(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            />
          </label>

          <label className="block font-semibold text-flow-ink-soft">
            Started To
            <input
              type="datetime-local"
              value={to}
              onChange={(e) => setTo(e.target.value)}
              className="mt-1 w-full rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
            />
          </label>
        </div>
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
        <div className="border-b border-flow-border-soft bg-flow-surface px-4 py-2.5 text-xs font-semibold text-flow-muted tabular-nums">
          Preview: {filtered.length} matching trip{filtered.length === 1 ? '' : 's'}
        </div>
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Origin → Destination</th>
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
                    <td className="px-4 py-3 font-bold text-flow-ink">{trip.code}</td>
                    <td className="px-4 py-3 text-flow-ink-soft">
                      {trip.origin} → {trip.destination}
                    </td>
                    <td className="px-4 py-3">{trip.driverUsername}</td>
                    <td className="px-4 py-3">{trip.vehiclePlate}</td>
                    <td className="px-4 py-3">
                      <TripStatusBadge status={trip.status} />
                    </td>
                    <td className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums">
                      {formatTimestamp(trip.startedAt)}
                    </td>
                    <td className="whitespace-nowrap px-4 py-3 text-flow-muted tabular-nums">
                      {formatTimestamp(trip.completedAt)}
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
