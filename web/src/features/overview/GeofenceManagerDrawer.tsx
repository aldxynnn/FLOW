import { useEffect, useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import {
  Crosshair,
  MapPin,
  Pentagon,
  Power,
  Trash2,
  X
} from 'lucide-react';
import { deleteGeofence, toggleGeofence } from '../../api/geofences';
import type { GeofenceZoneType } from '../../api/types';
import { formatTimestamp } from '../../lib/format';
import { canManageGeofences } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

const ZONE_BADGE_STYLES: Record<GeofenceZoneType, string> = {
  HUB: 'bg-diorama-apricot text-diorama-coral-ink border-diorama-apricot-deep',
  COLD_STORAGE: 'bg-diorama-canvas text-diorama-ink border-diorama-border',
  WAREHOUSE: 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30',
  RESTRICTED: 'bg-diorama-danger-soft text-diorama-danger border-diorama-danger/30'
};

export function GeofenceManagerDrawer() {
  const user = useAuthStore((s) => s.user);
  const canManage = canManageGeofences(user?.role);

  const open = useOpsStore((s) => s.geofenceDrawerOpen);
  const setOpen = useOpsStore((s) => s.setGeofenceDrawerOpen);
  const geofences = useOpsStore((s) => s.geofences);
  const geofenceEvents = useOpsStore((s) => s.geofenceEvents);
  const drawingMode = useOpsStore((s) => s.drawingGeofenceMode);
  const setDrawingMode = useOpsStore((s) => s.setDrawingGeofenceMode);
  const upsertGeofence = useOpsStore((s) => s.upsertGeofence);
  const removeGeofence = useOpsStore((s) => s.removeGeofence);
  const focusMapOn = useOpsStore((s) => s.focusMapOn);
  const addToast = useOpsStore((s) => s.addToast);
  const [confirmDeleteId, setConfirmDeleteId] = useState<number | null>(null);

  const toggleMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) =>
      toggleGeofence(id, active),
    onSuccess: (updated) => {
      upsertGeofence(updated);
      addToast(
        `${updated.name} ${updated.active ? 'enabled' : 'disabled'}`,
        'info'
      );
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to toggle geofence', 'error')
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteGeofence(id),
    onSuccess: (_data, id) => {
      removeGeofence(id);
      setConfirmDeleteId(null);
      addToast('Geofence deleted', 'info');
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to delete geofence', 'error')
  });

  useEffect(() => {
    if (!open) {
      setConfirmDeleteId(null);
      return;
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, setOpen]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-40 flex justify-end bg-diorama-ink/35 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-label="Geofence Manager"
      onClick={(e) => {
        if (e.target === e.currentTarget) setOpen(false);
      }}
    >
      <div className="flex h-full w-full max-w-md flex-col border-l border-diorama-border bg-diorama-surface shadow-lg">
        <div className="flex items-center justify-between border-b border-diorama-border px-5 py-4">
          <div>
            <div className="flex items-center gap-2">
              <Pentagon className="h-4 w-4 text-diorama-coral" />
              <h2 className="text-base font-extrabold text-diorama-ink">Geofences</h2>
              <span className="diorama-mono rounded-full border border-diorama-border bg-diorama-canvas px-2.5 py-0.5 text-xs font-bold text-diorama-muted">
                {geofences.filter((g) => g.active).length}/{geofences.length}
              </span>
            </div>
            <p className="mt-0.5 text-xs text-diorama-muted">
              Draw warehouse or hub boundaries to log vehicle entries and exits
            </p>
          </div>
          <button
            type="button"
            onClick={() => setOpen(false)}
            aria-label="Close geofence drawer"
            className="rounded-full p-2 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-5 overflow-y-auto p-5">
          {canManage ? (
            <button
              type="button"
              onClick={() => {
                setDrawingMode(!drawingMode);
                setOpen(false);
              }}
              className="diorama-dark-pill inline-flex w-full items-center justify-center gap-2 px-4 py-2.5 text-xs font-bold hover:bg-diorama-ink-soft"
            >
              <Pentagon className="h-3.5 w-3.5 text-diorama-coral" />
              {drawingMode ? 'Resume Drawing on Map' : 'Draw New Polygon on Map'}
            </button>
          ) : (
            <div className="diorama-tile border border-diorama-amber/30 bg-diorama-amber-soft px-3.5 py-2.5 text-xs text-diorama-amber">
              Read-only view. Admin or Fleet Manager role is required to create or toggle
              geofences.
            </div>
          )}

          <section className="space-y-2.5">
            <h3 className="text-xs font-bold uppercase tracking-wider text-diorama-muted">
              Saved Zones
            </h3>
            {geofences.length === 0 ? (
              <div className="diorama-tile border border-dashed border-diorama-border p-4 text-center text-xs text-diorama-muted">
                No geofences configured yet.
              </div>
            ) : (
              geofences.map((gf) => (
                <div
                  key={gf.id}
                  className={`diorama-tile border border-diorama-border p-3.5 ${
                    gf.active ? 'bg-diorama-canvas' : 'bg-diorama-surface opacity-70'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="text-sm font-bold text-diorama-ink">{gf.name}</div>
                      <div className="mt-1.5 flex flex-wrap items-center gap-2">
                        <span
                          className={`rounded-full border px-2 py-0.5 text-xs font-bold uppercase tracking-wide ${
                            ZONE_BADGE_STYLES[gf.zoneType]
                          }`}
                        >
                          {gf.zoneType.replace('_', ' ')}
                        </span>
                        <span className="diorama-mono text-xs text-diorama-muted">
                          {gf.centerLat.toFixed(3)}, {gf.centerLng.toFixed(3)}
                        </span>
                      </div>
                    </div>

                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        title="Focus on map"
                        aria-label={`Focus ${gf.name} on map`}
                        onClick={() => {
                          focusMapOn(gf.centerLat, gf.centerLng, gf.name, 13.5);
                          setOpen(false);
                        }}
                        className="diorama-control border border-diorama-border bg-diorama-surface p-1.5 text-diorama-muted hover:border-diorama-coral hover:text-diorama-coral-ink"
                      >
                        <Crosshair className="h-3.5 w-3.5" />
                      </button>
                      {canManage && (
                        <>
                          <button
                            type="button"
                            title={gf.active ? 'Disable geofence' : 'Enable geofence'}
                            aria-label={gf.active ? `Disable ${gf.name}` : `Enable ${gf.name}`}
                            disabled={toggleMutation.isPending}
                            onClick={() =>
                              toggleMutation.mutate({ id: gf.id, active: !gf.active })
                            }
                            className={`diorama-control border p-1.5 ${
                              gf.active
                                ? 'border-diorama-mint/30 bg-diorama-mint-soft text-diorama-mint-ink'
                                : 'border-diorama-border bg-diorama-surface text-diorama-muted'
                            }`}
                          >
                            <Power className="h-3.5 w-3.5" />
                          </button>
                          {confirmDeleteId === gf.id ? (
                            <div className="flex items-center gap-1">
                              <button
                                type="button"
                                disabled={deleteMutation.isPending}
                                onClick={() => deleteMutation.mutate(gf.id)}
                                className="diorama-control bg-diorama-danger px-2 py-1 text-xs font-bold text-diorama-surface hover:opacity-90 disabled:opacity-50"
                              >
                                Delete
                              </button>
                              <button
                                type="button"
                                onClick={() => setConfirmDeleteId(null)}
                                className="diorama-control border border-diorama-border bg-diorama-surface px-2 py-1 text-xs font-semibold text-diorama-muted hover:text-diorama-ink"
                              >
                                Keep
                              </button>
                            </div>
                          ) : (
                            <button
                              type="button"
                              title="Delete geofence"
                              aria-label={`Delete ${gf.name}`}
                              disabled={deleteMutation.isPending}
                              onClick={() => setConfirmDeleteId(gf.id)}
                              className="diorama-control border border-diorama-border bg-diorama-surface p-1.5 text-diorama-muted hover:border-diorama-danger hover:text-diorama-danger"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </>
                      )}
                    </div>
                  </div>
                </div>
              ))
            )}
          </section>

          <section className="space-y-2.5">
            <h3 className="text-xs font-bold uppercase tracking-wider text-diorama-muted">
              Live Enter / Exit &amp; Dwell Log
            </h3>
            {geofenceEvents.length === 0 ? (
              <div className="diorama-tile border border-dashed border-diorama-border p-4 text-center text-xs text-diorama-muted">
                No zone crossings recorded yet. Entry and exit logs appear automatically as
                vehicles cross active zones.
              </div>
            ) : (
              <div className="space-y-2">
                {geofenceEvents.slice(0, 15).map((ev, idx) => (
                  <div
                    key={`${ev.id}-${ev.occurredAt}-${idx}`}
                    className="diorama-tile border border-diorama-border bg-diorama-surface p-3 text-xs"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-1.5">
                        <MapPin className="h-3.5 w-3.5 text-diorama-coral" />
                        <span className="diorama-mono font-bold text-diorama-ink">
                          {ev.vehiclePlate ?? ev.subjectId}
                        </span>
                        <span
                          className={`rounded-full px-2 py-0.5 text-xs font-bold ${
                            ev.eventType === 'ENTER'
                              ? 'bg-diorama-mint-soft text-diorama-mint-ink'
                              : 'bg-diorama-amber-soft text-diorama-amber'
                          }`}
                        >
                          {ev.eventType}
                        </span>
                      </div>
                      <span className="diorama-mono text-xs text-diorama-muted">
                        {formatTimestamp(ev.occurredAt)}
                      </span>
                    </div>
                    <div className="mt-1 flex items-center justify-between text-xs text-diorama-ink-soft">
                      <span>{ev.geofenceName}</span>
                      {ev.eventType === 'EXIT' && typeof ev.dwellSeconds === 'number' && (
                        <span className="diorama-mono font-semibold text-diorama-ink">
                          Dwell: {ev.dwellSeconds}s
                        </span>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}
