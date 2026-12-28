import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ArrowUpRight, Search, X } from 'lucide-react';
import { listTrips } from '../../api/trips';
import { useOpsStore } from '../../stores/opsStore';
import { TripStatusBadge } from '../common/StatusBadge';

export function QuickFind() {
  const dialog = useRef<HTMLDialogElement>(null);
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState('');
  const trips = useQuery({ queryKey: ['trips'], queryFn: listTrips, enabled: open });
  const query = search.trim().toLowerCase();
  const matches = (open && trips.data ? trips.data : []).filter((t) =>
    [t.code, t.origin, t.destination, t.vehiclePlate, t.driverUsername].some((value) =>
      value.toLowerCase().includes(query)
    )
  );
  function show() {
    dialog.current?.showModal();
    setOpen(true);
  }

  useEffect(() => {
    function shortcut(e: KeyboardEvent) {
      if (
        (e.ctrlKey || e.metaKey) &&
        e.key.toLowerCase() === 'k' &&
        !document.querySelector('[role="dialog"], dialog[open]')
      ) {
        e.preventDefault();
        show();
      }
    }
    window.addEventListener('keydown', shortcut);
    return () => window.removeEventListener('keydown', shortcut);
  }, []);

  function inspect(id: number) {
    dialog.current?.close();
    const ops = useOpsStore.getState();
    ops.setActiveView('trips');
    ops.openTripDrawer(id);
  }

  return (
    <>
      <button className="quick-find" aria-label="Find a trip" onClick={show}>
        <Search size={16} /> <span>Find a trip</span>
        <kbd>Ctrl K</kbd>
      </button>
      <dialog
        ref={dialog}
        className="quick-results"
        aria-label="Find a trip"
        onClose={() => {
          setOpen(false);
          setSearch('');
        }}
      >
        <div className="flex items-center gap-3 border-b border-flow-border p-4">
          <Search size={18} className="text-flow-muted" />
          <input
            aria-label="Search trips"
            className="min-w-0 flex-1 text-sm"
            autoFocus
            placeholder="Trip, driver, plate or destination"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && matches[0]) inspect(matches[0].id);
            }}
          />
          <button aria-label="Close search" onClick={() => dialog.current?.close()}>
            <X size={18} />
          </button>
        </div>
        <div className="max-h-[54dvh] overflow-y-auto p-2">
          {trips.isLoading || trips.isError || !matches.length ? (
            <p className="p-5 text-sm text-flow-muted" role="status">
              {trips.isLoading
                ? 'Loading trips…'
                : trips.isError
                  ? 'Trips unavailable. Refresh the console and try again.'
                  : 'No matching trips.'}
            </p>
          ) : (
            matches.slice(0, 30).map((t) => (
              <button
                className="flex w-full items-center justify-between gap-3 rounded-xl p-3 text-left text-sm hover:bg-flow-surface focus:bg-flow-signal-soft"
                key={t.id}
                onClick={() => inspect(t.id)}
              >
                <span className="min-w-0">
                  <strong>{t.code}</strong> <span className="text-xs">{t.vehiclePlate}</span>
                  <span className="block truncate text-xs text-flow-muted mt-1">
                    {t.origin} → {t.destination}
                  </span>
                </span>
                <TripStatusBadge status={t.status} />
                <ArrowUpRight size={17} />
              </button>
            ))
          )}
        </div>
        {matches.length > 30 && (
          <p className="p-3 text-xs text-flow-muted">
            Showing 30 of {matches.length} trips. Type to narrow the results.
          </p>
        )}
      </dialog>
    </>
  );
}
