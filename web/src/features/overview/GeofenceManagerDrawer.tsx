import { useEffect } from 'react';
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
  HUB: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  COLD_STORAGE: 'bg-sky-50 text-sky-800 border-sky-200',
  WAREHOUSE: 'bg-slate-100 text-slate-800 border-slate-200',
  RESTRICTED: 'bg-red-50 text-red-700 border-red-200'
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
      addToast('Geofence deleted', 'info');
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to delete geofence', 'error')
  });

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, setOpen]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-40 flex justify-end bg-slate-900/25 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-label="PostGIS Geofence Manager"
      onClick={(e) => {
        if (e.target === e.currentTarget) setOpen(false);
      }}
    >
      <div className="flex h-full w-full max-w-md flex-col border-l border-flow-border bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-flow-border px-5 py-4">
          <div>
            <div className="flex items-center gap-2">
              <Pentagon className="h-4 w-4 text-flow-green" />
              <h2 className="text-sm font-bold text-flow-ink">PostGIS Geofences</h2>
              <span className="rounded-full bg-flow-surface px-2 py-0.5 text-[10px] font-bold text-flow-muted border border-flow-border tabular-nums">
                {geofences.filter((g) => g.active).length}/{geofences.length} active
              </span>
            </div>
            <p className="mt-0.5 text-[11px] text-flow-muted">
              SRID 4326 spatial zones &amp; live dwell-time telemetry
            </p>
          </div>
          <button
            type="button"
            onClick={() => setOpen(false)}
            aria-label="Close geofence drawer"
            className="rounded-lg p-1.5 text-flow-muted hover:bg-flow-surface hover:text-flow-ink"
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
              className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-flow-green px-3.5 py-2.5 text-xs font-semibold text-white transition hover:bg-flow-green-dark"
            >
              <Pentagon className="h-3.5 w-3.5" />
              {drawingMode ? 'Resume Drawing on Map' : 'Draw New Polygon on Map'}
            </button>
          ) : (
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800">
              Read-only view. Admin or Fleet Manager role is required to create or toggle
              geofences.
            </div>
          )}

          {/* Configured Geofences */}
          <section className="space-y-2.5">
            <h3 className="text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              Spatial Zones
            </h3>
            {geofences.length === 0 ? (
              <div className="rounded-xl border border-dashed border-flow-border p-4 text-center text-xs text-flow-muted">
                No geofences configured yet.
              </div>
            ) : (
              geofences.map((gf) => (
                <div
                  key={gf.id}
                  className={`rounded-xl border border-flow-border p-3 ${
                    gf.active ? 'bg-flow-surface' : 'bg-slate-50 opacity-70'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="text-xs font-bold text-flow-ink">{gf.name}</div>
                      <div className="mt-1 flex items-center gap-1.5">
                        <span
                          className={`rounded border px-1.5 py-0.5 text-[10px] font-bold uppercase ${
                            ZONE_BADGE_STYLES[gf.zoneType]
                          }`}
                        >
                          {gf.zoneType.replace('_', ' ')}
                        </span>
                        <span className="text-[10px] text-flow-muted tabular-nums">
                          {gf.centerLat.toFixed(3)}, {gf.centerLng.toFixed(3)}
                        </span>
                      </div>
                    </div>

                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        title="Focus on map"
                        onClick={() => {
                          focusMapOn(gf.centerLat, gf.centerLng, gf.name, 12);
                          setOpen(false);
                        }}
                        className="rounded-lg border border-flow-border bg-white p-1.5 text-flow-muted hover:border-flow-green hover:text-flow-green-dark"
                      >
                        <Crosshair className="h-3.5 w-3.5" />
                      </button>
                      {canManage && (
                        <>
                          <button
                            type="button"
                            title={gf.active ? 'Disable geofence' : 'Enable geofence'}
                            disabled={toggleMutation.isPending}
                            onClick={() =>
                              toggleMutation.mutate({ id: gf.id, active: !gf.active })
                            }
                            className={`rounded-lg border p-1.5 ${
                              gf.active
                                ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                                : 'border-flow-border bg-white text-flow-muted hover:text-flow-ink'
                            }`}
                          >
                            <Power className="h-3.5 w-3.5" />
                          </button>
                          <button
                            type="button"
                            title="Delete geofence"
                            disabled={deleteMutation.isPending}
                            onClick={() => deleteMutation.mutate(gf.id)}
                            className="rounded-lg border border-flow-border bg-white p-1.5 text-flow-muted hover:border-red-200 hover:text-red-700"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                </div>
              ))
            )}
          </section>

          {/* Recent Geofence Events */}
          <section className="space-y-2">
            <h3 className="text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              Live Enter / Exit &amp; Dwell Log
            </h3>
            {geofenceEvents.length === 0 ? (
              <div className="rounded-xl border border-dashed border-flow-border p-4 text-center text-xs text-flow-muted">
                No geofence crossings recorded yet. Stream GPS telemetry from the Android
                driver app to observe live ENTER/EXIT events.
              </div>
            ) : (
              <div className="space-y-2">
                {geofenceEvents.slice(0, 15).map((ev, idx) => (
                  <div
                    key={`${ev.id}-${ev.occurredAt}-${idx}`}
                    className="rounded-lg border border-flow-border bg-white p-2.5 text-xs"
                  >
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-1.5">
                        <MapPin className="h-3 w-3 text-flow-green" />
                        <span className="font-bold text-flow-ink">
                          {ev.vehiclePlate ?? ev.subjectId}
                        </span>
                        <span
                          className={`rounded px-1.5 py-0.5 text-[10px] font-bold ${
                            ev.eventType === 'ENTER'
                              ? 'bg-emerald-50 text-emerald-800'
                              : 'bg-amber-50 text-amber-800'
                          }`}
                        >
                          {ev.eventType}
                        </span>
                      </div>
                      <span className="text-[10px] text-flow-muted tabular-nums">
                        {formatTimestamp(ev.occurredAt)}
                      </span>
                    </div>
                    <div className="mt-1 flex items-center justify-between text-[11px] text-flow-ink-soft">
                      <span>{ev.geofenceName}</span>
                      {ev.eventType === 'EXIT' && typeof ev.dwellSeconds === 'number' && (
                        <span className="font-semibold text-flow-ink tabular-nums">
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
