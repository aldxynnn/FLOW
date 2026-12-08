import { useEffect, useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import {
  Activity,
  AlertTriangle,
  DoorOpen,
  Flame,
  Play,
  Radio,
  ShieldAlert,
  Square,
  Trash2,
  Truck,
  X
} from 'lucide-react';
import {
  clearHazards,
  injectHazard,
  startSimulator,
  stopSimulator,
  triggerBreakdown,
  triggerDeadzone,
  triggerDoorBreach,
  triggerThermalSpike
} from '../../api/ops';
import type { HazardType } from '../../api/types';
import { formatTimestamp } from '../../lib/format';
import { canOperateSimulator } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

interface HazardPreset {
  id: string;
  label: string;
  type: HazardType;
  latitude: number;
  longitude: number;
  radiusMeters: number;
}

const DEFAULT_HAZARD_PRESET: HazardPreset = {
  id: 'cikampek-flood',
  label: 'Tol Jakarta–Cikampek KM 47 Flood',
  type: 'FLOOD',
  latitude: -6.355,
  longitude: 107.305,
  radiusMeters: 9_000
};

const HAZARD_PRESETS: HazardPreset[] = [
  DEFAULT_HAZARD_PRESET,
  {
    id: 'padalarang-block',
    label: 'Padalarang–Bandung Roadblock',
    type: 'ROADBLOCK',
    latitude: -6.845,
    longitude: 107.492,
    radiusMeters: 7_500
  },
  {
    id: 'semarang-flood',
    label: 'Pantura Semarang Coastal Flood',
    type: 'FLOOD',
    latitude: -6.9667,
    longitude: 110.4167,
    radiusMeters: 8_500
  }
];

export function SimulationChaosDrawer() {
  const user = useAuthStore((s) => s.user);
  const canOperate = canOperateSimulator(user?.role);

  const open = useOpsStore((s) => s.chaosDrawerOpen);
  const setOpen = useOpsStore((s) => s.setChaosDrawerOpen);
  const running = useOpsStore((s) => s.simulatorRunning);
  const tickNumber = useOpsStore((s) => s.simulatorTickNumber);
  const simVehicles = useOpsStore((s) => s.simVehicles);
  const activeHazards = useOpsStore((s) => s.activeHazards);
  const stats = useOpsStore((s) => s.simulatorStats);
  const chaosEvents = useOpsStore((s) => s.chaosEvents);
  const applySimulatorTick = useOpsStore((s) => s.applySimulatorTick);
  const setSelectedSimVehicleId = useOpsStore((s) => s.setSelectedSimVehicleId);
  const pushColdChainAlert = useOpsStore((s) => s.pushColdChainAlert);
  const focusMapOn = useOpsStore((s) => s.focusMapOn);
  const addToast = useOpsStore((s) => s.addToast);

  const [vehicleCount, setVehicleCount] = useState(30);
  const [selectedPresetId, setSelectedPresetId] = useState(DEFAULT_HAZARD_PRESET.id);
  const [targetVehicleId, setTargetVehicleId] = useState('');

  const activeSimVehicles = simVehicles.filter(
    (v) => v.status === 'ACTIVE' || v.status === 'REROUTED'
  );

  const startMutation = useMutation({
    mutationFn: () => startSimulator(vehicleCount),
    onSuccess: (state) => {
      applySimulatorTick(state);
      addToast(`Digital Twin started with ${state.vehicleCount} vehicles`, 'success');
    },
    onError: (err: Error) => addToast(err.message || 'Failed to start simulator', 'error')
  });

  const stopMutation = useMutation({
    mutationFn: () => stopSimulator(),
    onSuccess: (state) => {
      applySimulatorTick(state);
      addToast('Digital Twin simulator stopped', 'info');
    },
    onError: (err: Error) => addToast(err.message || 'Failed to stop simulator', 'error')
  });

  const hazardMutation = useMutation({
    mutationFn: () => {
      const preset =
        HAZARD_PRESETS.find((p) => p.id === selectedPresetId) ?? DEFAULT_HAZARD_PRESET;
      return injectHazard({
        label: preset.label,
        type: preset.type,
        latitude: preset.latitude,
        longitude: preset.longitude,
        radiusMeters: preset.radiusMeters
      });
    },
    onError: (err: Error) => addToast(err.message || 'Failed to inject hazard', 'error')
  });

  const clearHazardsMutation = useMutation({
    mutationFn: () => clearHazards(),
    onSuccess: (state) => {
      applySimulatorTick(state);
      addToast('Cleared all active hazard zones', 'info');
    },
    onError: (err: Error) => addToast(err.message || 'Failed to clear hazards', 'error')
  });

  const breakdownMutation = useMutation({
    mutationFn: () =>
      triggerBreakdown({
        vehicleId: targetVehicleId || undefined,
        reason: 'Simulated ECU / engine cooling fault'
      }),
    onSuccess: (res) => {
      setSelectedSimVehicleId(res.rescueVehicleId);
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to trigger breakdown rescue', 'error')
  });

  const deadzoneMutation = useMutation({
    mutationFn: () =>
      triggerDeadzone({
        vehicleId: targetVehicleId || undefined,
        durationSeconds: 15
      }),
    onSuccess: (res) => {
      setSelectedSimVehicleId(res.vehicleId);
      addToast(
        `${res.vehicleId} entered 15s GPS deadzone — buffering offline pings`,
        'warning'
      );
    },
    onError: (err: Error) => addToast(err.message || 'Failed to simulate deadzone', 'error')
  });

  const thermalSpikeMutation = useMutation({
    mutationFn: () =>
      triggerThermalSpike({
        vehicleId: targetVehicleId || undefined,
        targetTempCelsius: 11.4
      }),
    onSuccess: (alert) => {
      pushColdChainAlert(alert);
      setSelectedSimVehicleId(alert.subjectId);
      focusMapOn(alert.latitude, alert.longitude, alert.vehiclePlate, 12.5);
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to simulate thermal spike', 'error')
  });

  const doorBreachMutation = useMutation({
    mutationFn: () =>
      triggerDoorBreach({
        vehicleId: targetVehicleId || undefined
      }),
    onSuccess: (alert) => {
      pushColdChainAlert(alert);
      setSelectedSimVehicleId(alert.subjectId);
      focusMapOn(alert.latitude, alert.longitude, alert.vehiclePlate, 12.5);
    },
    onError: (err: Error) =>
      addToast(err.message || 'Failed to simulate door breach', 'error')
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
      aria-label="Simulation and Chaos Controls"
      onClick={(e) => {
        if (e.target === e.currentTarget) setOpen(false);
      }}
    >
      <div className="flex h-full w-full max-w-md flex-col border-l border-flow-border bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-flow-border px-5 py-4">
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-sm font-bold text-flow-ink">Simulation &amp; Chaos</h2>
              <span
                className={`rounded-full px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide ${
                  running
                    ? 'bg-flow-green-soft text-flow-green-dark'
                    : 'bg-flow-surface text-flow-muted border border-flow-border'
                }`}
              >
                {running ? 'Live Twin' : 'Standby'}
              </span>
            </div>
            <p className="mt-0.5 text-[11px] text-flow-muted">
              Java corridor digital twin &amp; autonomous recovery testing
            </p>
          </div>
          <button
            type="button"
            onClick={() => setOpen(false)}
            aria-label="Close simulation drawer"
            className="rounded-lg p-1.5 text-flow-muted hover:bg-flow-surface hover:text-flow-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="flex-1 space-y-5 overflow-y-auto p-5">
          {!canOperate && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800">
              Read-only view. Admin or Dispatcher role is required to operate the simulator
              and chaos injector.
            </div>
          )}

          {/* 1. Digital Twin Fleet Simulator */}
          <section className="space-y-3 rounded-xl border border-flow-border bg-flow-surface p-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-bold text-flow-ink">
                <Activity className="h-4 w-4 text-flow-green" />
                Digital Twin Fleet
              </div>
              <span className="text-[11px] text-flow-muted tabular-nums">
                Tick #{tickNumber} • {stats?.batchesFlushed ?? 0} batches
              </span>
            </div>

            <div className="flex items-center justify-between gap-2">
              <label
                htmlFor="sim-vehicle-count"
                className="text-xs font-medium text-flow-ink-soft"
              >
                Active vehicles
              </label>
              <div className="flex gap-1">
                {[20, 30, 40, 50].map((count) => (
                  <button
                    key={count}
                    id={count === vehicleCount ? 'sim-vehicle-count' : undefined}
                    type="button"
                    disabled={!canOperate || running}
                    onClick={() => setVehicleCount(count)}
                    className={`rounded-lg px-2.5 py-1 text-xs font-semibold tabular-nums transition ${
                      vehicleCount === count
                        ? 'bg-flow-ink text-white'
                        : 'border border-flow-border bg-white text-flow-ink-soft hover:bg-flow-surface disabled:opacity-50'
                    }`}
                  >
                    {count}
                  </button>
                ))}
              </div>
            </div>

            <div className="flex gap-2">
              {!running ? (
                <button
                  type="button"
                  disabled={!canOperate || startMutation.isPending}
                  onClick={() => startMutation.mutate()}
                  className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-xl bg-flow-green px-3 py-2 text-xs font-semibold text-white hover:bg-flow-green-dark disabled:opacity-50"
                >
                  <Play className="h-3.5 w-3.5" />
                  {startMutation.isPending ? 'Starting…' : 'Start Digital Twin'}
                </button>
              ) : (
                <button
                  type="button"
                  disabled={!canOperate || stopMutation.isPending}
                  onClick={() => stopMutation.mutate()}
                  className="inline-flex flex-1 items-center justify-center gap-1.5 rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-100 disabled:opacity-50"
                >
                  <Square className="h-3.5 w-3.5" />
                  {stopMutation.isPending ? 'Stopping…' : 'Stop Simulator'}
                </button>
              )}
            </div>

            {stats && (
              <div className="grid grid-cols-4 gap-2 pt-1 text-center">
                <div className="rounded-lg border border-flow-border-soft bg-white py-2">
                  <div className="text-[10px] text-flow-muted">Active</div>
                  <div className="text-sm font-bold text-flow-green tabular-nums">
                    {stats.activeVehicles}
                  </div>
                </div>
                <div className="rounded-lg border border-flow-border-soft bg-white py-2">
                  <div className="text-[10px] text-flow-muted">Cold</div>
                  <div className="text-sm font-bold text-sky-700 tabular-nums">
                    {stats.coldChainVehicles}
                  </div>
                </div>
                <div className="rounded-lg border border-flow-border-soft bg-white py-2">
                  <div className="text-[10px] text-flow-muted">Rerouted</div>
                  <div className="text-sm font-bold text-amber-700 tabular-nums">
                    {stats.reroutedVehicles}
                  </div>
                </div>
                <div className="rounded-lg border border-flow-border-soft bg-white py-2">
                  <div className="text-[10px] text-flow-muted">Rescue</div>
                  <div className="text-sm font-bold text-blue-700 tabular-nums">
                    {stats.rescueVehicles}
                  </div>
                </div>
              </div>
            )}
          </section>

          {/* 2. Hazard Zone Injector */}
          <section className="space-y-3 rounded-xl border border-flow-border bg-white p-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-bold text-flow-ink">
                <AlertTriangle className="h-4 w-4 text-red-600" />
                Hazard Zone &amp; Detour Reroute
              </div>
              {activeHazards.length > 0 && (
                <button
                  type="button"
                  disabled={!canOperate || clearHazardsMutation.isPending}
                  onClick={() => clearHazardsMutation.mutate()}
                  className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-muted hover:text-red-700"
                >
                  <Trash2 className="h-3 w-3" /> Clear ({activeHazards.length})
                </button>
              )}
            </div>

            <select
              aria-label="Select hazard corridor preset"
              value={selectedPresetId}
              onChange={(e) => setSelectedPresetId(e.target.value)}
              disabled={!canOperate}
              className="w-full rounded-lg border border-flow-border bg-flow-surface px-3 py-2 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
            >
              {HAZARD_PRESETS.map((preset) => (
                <option key={preset.id} value={preset.id}>
                  [{preset.type}] {preset.label}
                </option>
              ))}
            </select>

            <button
              type="button"
              disabled={!canOperate || hazardMutation.isPending}
              onClick={() => hazardMutation.mutate()}
              className="w-full rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-xs font-semibold text-red-700 transition hover:bg-red-100 disabled:opacity-50"
            >
              {hazardMutation.isPending
                ? 'Computing Detours…'
                : 'Inject Hazard & Reroute Affected Trips'}
            </button>
          </section>

          {/* 3. Autonomous Rescue & GPS Deadzone */}
          <section className="space-y-3 rounded-xl border border-flow-border bg-white p-4">
            <div className="flex items-center gap-2 text-xs font-bold text-flow-ink">
              <ShieldAlert className="h-4 w-4 text-amber-600" />
              Vehicle Fault &amp; Deadzone Tests
            </div>

            <select
              aria-label="Target simulated vehicle"
              value={targetVehicleId}
              onChange={(e) => setTargetVehicleId(e.target.value)}
              disabled={!canOperate}
              className="w-full rounded-lg border border-flow-border bg-flow-surface px-3 py-2 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
            >
              <option value="">Auto-select active vehicle</option>
              {activeSimVehicles.slice(0, 20).map((v) => (
                <option key={v.id} value={v.id}>
                  {v.id} ({v.vehiclePlate}) — {v.cargoType === 'COLD_CHAIN' ? 'Cold' : 'Std'}
                </option>
              ))}
            </select>

            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                disabled={!canOperate || breakdownMutation.isPending}
                onClick={() => breakdownMutation.mutate()}
                className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-amber-300 bg-amber-50 px-2.5 py-2 text-xs font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50"
              >
                <Truck className="h-3.5 w-3.5" />
                {breakdownMutation.isPending ? 'Dispatching…' : 'Breakdown Rescue'}
              </button>

              <button
                type="button"
                disabled={!canOperate || deadzoneMutation.isPending}
                onClick={() => deadzoneMutation.mutate()}
                className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-flow-border bg-flow-surface px-2.5 py-2 text-xs font-semibold text-flow-ink hover:bg-slate-100 disabled:opacity-50"
              >
                <Radio className="h-3.5 w-3.5" />
                {deadzoneMutation.isPending ? 'Buffering…' : '15s Deadzone'}
              </button>

              <button
                type="button"
                disabled={!canOperate || thermalSpikeMutation.isPending}
                onClick={() => thermalSpikeMutation.mutate()}
                className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-sky-200 bg-sky-50 px-2.5 py-2 text-xs font-semibold text-sky-900 hover:bg-sky-100 disabled:opacity-50"
              >
                <Flame className="h-3.5 w-3.5 text-amber-600" />
                {thermalSpikeMutation.isPending ? 'Spiking…' : 'Thermal Spike'}
              </button>

              <button
                type="button"
                disabled={!canOperate || doorBreachMutation.isPending}
                onClick={() => doorBreachMutation.mutate()}
                className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-red-200 bg-red-50 px-2.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-100 disabled:opacity-50"
              >
                <DoorOpen className="h-3.5 w-3.5" />
                {doorBreachMutation.isPending ? 'Breaching…' : 'Door Breach'}
              </button>
            </div>
          </section>

          {/* 4. Tactical Event Feed */}
          <section className="space-y-2">
            <h3 className="text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              Tactical Chaos Log
            </h3>
            {chaosEvents.length === 0 ? (
              <div className="rounded-xl border border-dashed border-flow-border p-4 text-center text-xs text-flow-muted">
                No chaos events triggered yet. Start the simulator and test a hazard,
                breakdown, or deadzone.
              </div>
            ) : (
              <div className="space-y-2">
                {chaosEvents.map((ev) => {
                  const borderTone =
                    ev.type === 'RESCUE_DISPATCHED'
                      ? 'border-l-red-600'
                      : ev.type === 'HAZARD_REROUTE'
                        ? 'border-l-amber-600'
                        : 'border-l-flow-green';
                  return (
                    <div
                      key={ev.id}
                      className={`rounded-lg border border-flow-border border-l-4 ${borderTone} bg-flow-surface p-3 text-xs`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-bold text-flow-ink">{ev.title}</span>
                        <span className="text-[10px] text-flow-muted tabular-nums">
                          {formatTimestamp(ev.timestamp)}
                        </span>
                      </div>
                      <p className="mt-1 text-[11px] text-flow-ink-soft">{ev.detail}</p>
                    </div>
                  );
                })}
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  );
}
