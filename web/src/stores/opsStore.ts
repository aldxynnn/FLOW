import { create } from 'zustand';
import type {
  HazardZone,
  SimulatorStats,
  SimulatorTickEvent,
  SimVehicleSnapshot,
  TripIssueResponse
} from '../api/types';

export type WsConnectionStatus = 'online' | 'reconnecting' | 'offline';

export type NavView =
  | 'overview'
  | 'trips'
  | 'vehicles'
  | 'reports'
  | 'audit'
  | 'users'
  | 'profile';

export type TripDrawerTab = 'route' | 'pod' | 'issues';

export interface ToastItem {
  id: string;
  message: string;
  tone: 'info' | 'success' | 'warning' | 'error';
}

export interface ChaosFeedItem {
  id: string;
  type: 'HAZARD_REROUTE' | 'RESCUE_DISPATCHED' | 'DEADZONE_SYNCED';
  title: string;
  detail: string;
  timestamp: string;
}

export interface OpsState {
  wsStatus: WsConnectionStatus;
  wsRetryCount: number;
  lastEventAt: number | null;
  activeView: NavView;
  selectedTripId: number | null;
  selectedTripTab: TripDrawerTab;
  issueAlerts: TripIssueResponse[];
  toasts: ToastItem[];
  simulatorRunning: boolean;
  simulatorTickNumber: number;
  simVehicles: SimVehicleSnapshot[];
  activeHazards: HazardZone[];
  simulatorStats: SimulatorStats | null;
  chaosEvents: ChaosFeedItem[];
  selectedSimVehicleId: string | null;
  chaosDrawerOpen: boolean;
  setWsStatus: (status: WsConnectionStatus, retryCount?: number) => void;
  markEventReceived: () => void;
  setActiveView: (view: NavView) => void;
  openTripDrawer: (tripId: number, tab?: TripDrawerTab) => void;
  closeTripDrawer: () => void;
  pushIssueAlert: (issue: TripIssueResponse) => void;
  syncIssueAlert: (issue: TripIssueResponse) => void;
  dismissIssueAlert: (issueId: number) => void;
  clearIssueAlerts: () => void;
  applySimulatorTick: (tick: Pick<SimulatorTickEvent, 'running' | 'tickNumber' | 'vehicles' | 'hazards' | 'stats'>) => void;
  pushChaosEvent: (event: Omit<ChaosFeedItem, 'id'>) => void;
  setSelectedSimVehicleId: (id: string | null) => void;
  setChaosDrawerOpen: (open: boolean) => void;
  addToast: (message: string, tone?: ToastItem['tone']) => void;
  removeToast: (id: string) => void;
  resetOpsState: () => void;
}

export const useOpsStore = create<OpsState>((set) => ({
  wsStatus: 'offline',
  wsRetryCount: 0,
  lastEventAt: null,
  activeView: 'overview',
  selectedTripId: null,
  selectedTripTab: 'route',
  issueAlerts: [],
  toasts: [],
  simulatorRunning: false,
  simulatorTickNumber: 0,
  simVehicles: [],
  activeHazards: [],
  simulatorStats: null,
  chaosEvents: [],
  selectedSimVehicleId: null,
  chaosDrawerOpen: false,

  setWsStatus: (wsStatus, retryCount) =>
    set((state) => ({
      wsStatus,
      wsRetryCount: retryCount ?? state.wsRetryCount
    })),

  markEventReceived: () => set({ lastEventAt: Date.now() }),

  setActiveView: (activeView) => set({ activeView }),

  openTripDrawer: (tripId, tab = 'route') =>
    set({ selectedTripId: tripId, selectedTripTab: tab }),

  closeTripDrawer: () => set({ selectedTripId: null }),

  pushIssueAlert: (issue) =>
    set((state) => {
      if (issue.status === 'RESOLVED') return state;
      const filtered = state.issueAlerts.filter((item) => item.id !== issue.id);
      return { issueAlerts: [issue, ...filtered].slice(0, 10) };
    }),

  syncIssueAlert: (issue) =>
    set((state) => {
      if (issue.status === 'RESOLVED') {
        return {
          issueAlerts: state.issueAlerts.filter((item) => item.id !== issue.id)
        };
      }
      const exists = state.issueAlerts.some((item) => item.id === issue.id);
      if (!exists) return state;
      return {
        issueAlerts: state.issueAlerts.map((item) =>
          item.id === issue.id ? issue : item
        )
      };
    }),

  dismissIssueAlert: (issueId) =>
    set((state) => ({
      issueAlerts: state.issueAlerts.filter((item) => item.id !== issueId)
    })),

  clearIssueAlerts: () => set({ issueAlerts: [] }),

  applySimulatorTick: (tick) =>
    set({
      simulatorRunning: Boolean(tick.running),
      simulatorTickNumber: tick.tickNumber ?? 0,
      simVehicles: Array.isArray(tick.vehicles) ? tick.vehicles : [],
      activeHazards: Array.isArray(tick.hazards) ? tick.hazards : [],
      simulatorStats: tick.stats ?? null
    }),

  pushChaosEvent: (event) =>
    set((state) => ({
      chaosEvents: [
        {
          ...event,
          id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
        },
        ...state.chaosEvents
      ].slice(0, 15)
    })),

  setSelectedSimVehicleId: (selectedSimVehicleId) => set({ selectedSimVehicleId }),

  setChaosDrawerOpen: (chaosDrawerOpen) => set({ chaosDrawerOpen }),

  addToast: (message, tone = 'info') => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
    set((state) => ({
      toasts: [...state.toasts.slice(-4), { id, message, tone }]
    }));
    setTimeout(() => {
      set((state) => ({
        toasts: state.toasts.filter((t) => t.id !== id)
      }));
    }, 3600);
  },

  removeToast: (id) =>
    set((state) => ({
      toasts: state.toasts.filter((t) => t.id !== id)
    })),

  resetOpsState: () =>
    set({
      wsStatus: 'offline',
      wsRetryCount: 0,
      lastEventAt: null,
      activeView: 'overview',
      selectedTripId: null,
      selectedTripTab: 'route',
      issueAlerts: [],
      toasts: [],
      simulatorRunning: false,
      simulatorTickNumber: 0,
      simVehicles: [],
      activeHazards: [],
      simulatorStats: null,
      chaosEvents: [],
      selectedSimVehicleId: null,
      chaosDrawerOpen: false
    })
}));
