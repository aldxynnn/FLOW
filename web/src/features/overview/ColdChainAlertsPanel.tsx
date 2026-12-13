import { useMutation } from '@tanstack/react-query';
import { Check, Crosshair, ShieldAlert, Snowflake, Thermometer } from 'lucide-react';
import { acknowledgeColdChainAlert } from '../../api/ops';
import type { ColdChainAlertEvent } from '../../api/types';
import { formatTimestamp } from '../../lib/format';
import { useOpsStore } from '../../stores/opsStore';

export function ColdChainAlertsPanel() {
  const alerts = useOpsStore((s) => s.coldChainAlerts);
  const markColdChainAlertAck = useOpsStore((s) => s.markColdChainAlertAck);
  const focusMapOn = useOpsStore((s) => s.focusMapOn);
  const addToast = useOpsStore((s) => s.addToast);

  const ackMutation = useMutation({
    mutationFn: (alertId: string) => acknowledgeColdChainAlert(alertId),
    onSuccess: (updated) => {
      markColdChainAlertAck(updated.id);
    },
    onError: (err: Error) => addToast(err.message || 'Failed to acknowledge alert', 'error')
  });

  const handleFocusTruck = (alert: ColdChainAlertEvent) => {
    focusMapOn(alert.latitude, alert.longitude, alert.vehiclePlate, 13);
  };

  const unacknowledgedCount = alerts.filter((a) => !a.acknowledged).length;

  return (
    <section
      aria-label="Cold-Chain and Security Alerts"
      className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Snowflake className="h-4 w-4 text-sky-600" />
          <h2 className="text-sm font-bold text-flow-ink">
            Cold-Chain &amp; Cargo Security Alerts
          </h2>
          {unacknowledgedCount > 0 && (
            <span className="rounded-full bg-red-100 px-2 py-0.5 text-[10px] font-bold text-red-700 tabular-nums">
              {unacknowledgedCount} active
            </span>
          )}
        </div>
      </div>

      <div className="mt-3 space-y-2.5">
        {alerts.length === 0 ? (
          <div className="rounded-xl border border-dashed border-flow-border bg-flow-surface px-4 py-5 text-center text-xs text-flow-muted">
            All refrigerated units within 2.0°C–8.0°C compliance band and cargo doors sealed
            outside authorized hubs.
          </div>
        ) : (
          alerts.slice(0, 8).map((alert) => {
            const isTheft = alert.type === 'CARGO_THEFT_RISK';
            const borderAccent = isTheft
              ? 'border-l-red-600'
              : alert.severity === 'CRITICAL'
                ? 'border-l-amber-600'
                : 'border-l-sky-600';

            return (
              <div
                key={alert.id}
                className={`rounded-xl border border-flow-border border-l-4 ${borderAccent} ${
                  alert.acknowledged ? 'bg-flow-surface/60 opacity-75' : 'bg-flow-surface'
                } p-3`}
              >
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div className="flex items-center gap-1.5">
                    {isTheft ? (
                      <ShieldAlert className="h-4 w-4 shrink-0 text-red-600" />
                    ) : (
                      <Thermometer className="h-4 w-4 shrink-0 text-sky-700" />
                    )}
                    <span className="text-xs font-bold text-flow-ink">
                      {isTheft ? 'CARGO THEFT RISK' : 'THERMAL EXCURSION'}
                    </span>
                    <span
                      className={`rounded px-1.5 py-0.5 text-[10px] font-bold uppercase ${
                        alert.severity === 'CRITICAL'
                          ? 'bg-red-100 text-red-700'
                          : 'bg-amber-100 text-amber-800'
                      }`}
                    >
                      {alert.severity}
                    </span>
                  </div>
                  <span className="text-[10px] text-flow-muted tabular-nums">
                    {formatTimestamp(alert.occurredAt)}
                  </span>
                </div>

                <p className="mt-1.5 text-xs text-flow-ink-soft">{alert.message}</p>

                <div className="mt-2 flex flex-wrap items-center gap-3 text-[11px] text-flow-muted tabular-nums">
                  <span className="font-semibold text-flow-ink">
                    {alert.vehiclePlate} ({alert.subjectId})
                  </span>
                  {typeof alert.cargoTempCelsius === 'number' && (
                    <span className="font-semibold text-sky-800">
                      Temp: {alert.cargoTempCelsius.toFixed(1)}°C
                    </span>
                  )}
                  {typeof alert.timeToSpoilageMinutes === 'number' && (
                    <span className="font-semibold text-red-700">
                      Spoilage ETA: {alert.timeToSpoilageMinutes} min
                    </span>
                  )}
                  {typeof alert.fuelPercent === 'number' && (
                    <span>Fuel: {alert.fuelPercent.toFixed(0)}%</span>
                  )}
                </div>

                {alert.recommendedColdStorage && (
                  <div className="mt-2 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-sky-200 bg-sky-50/70 px-2.5 py-1.5 text-[11px] text-sky-900">
                    <span>
                      Nearest Cold Storage:{' '}
                      <strong className="font-semibold">
                        {alert.recommendedColdStorage.name}
                      </strong>{' '}
                      <span className="tabular-nums">
                        ({alert.recommendedColdStorage.distanceKm} km)
                      </span>
                    </span>
                    <button
                      type="button"
                      onClick={() =>
                        focusMapOn(
                          alert.recommendedColdStorage!.centerLat,
                          alert.recommendedColdStorage!.centerLng,
                          alert.recommendedColdStorage!.name,
                          12
                        )
                      }
                      className="font-semibold text-sky-700 hover:underline"
                    >
                      View Hub
                    </button>
                  </div>
                )}

                <div className="mt-2.5 flex flex-wrap items-center justify-end gap-2 border-t border-flow-border-soft pt-2">
                  <button
                    type="button"
                    onClick={() => handleFocusTruck(alert)}
                    className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-[11px] font-semibold text-flow-ink hover:border-flow-green hover:text-flow-green-dark"
                  >
                    <Crosshair className="h-3 w-3" />
                    Focus Truck
                  </button>
                  {!alert.acknowledged && (
                    <button
                      type="button"
                      disabled={ackMutation.isPending}
                      onClick={() => ackMutation.mutate(alert.id)}
                      className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2.5 py-1 text-[11px] font-medium text-flow-muted hover:text-flow-ink"
                    >
                      <Check className="h-3 w-3" />
                      Acknowledge
                    </button>
                  )}
                </div>
              </div>
            );
          })
        )}
      </div>
    </section>
  );
}
