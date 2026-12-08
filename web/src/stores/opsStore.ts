import { create } from 'zustand';
import type {
  AiDispatchCommandResponse,
  ColdChainAlertEvent,
  DriverBridgeSessionSnapshot,
  GeofenceEventResponse,
  GeofenceResponse,
  HazardZone,
  PodVerificationResponse,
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

export interface MapFocusTarget {
  latitude: number;
  longitude: number;
  zoom?: number;
  label?: string;
  ts: number;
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
  bridgeSessions: DriverBridgeSessionSnapshot[];
  pairPhoneModalOpen: boolean;
  recentPodAudits: PodVerificationResponse[];
  geofences: GeofenceResponse[];
  geofenceEvents: GeofenceEventResponse[];
  geofenceDrawerOpen: boolean;
  drawingGeofenceMode: boolean;
  coldChainAlerts: ColdChainAlertEvent[];
  mapFocusTarget: MapFocusTarget | null;
  aiPaletteOpen: boolean;
  aiDispatchHistory: AiDispatchCommandResponse[];
  highlightedVehicleIds: string[];
  highlightedHazardId: string | null;
  xrayDrawerOpen: boolean;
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
  setBridgeSessions: (sessions: DriverBridgeSessionSnapshot[]) => void;
  upsertBridgeSession: (session: DriverBridgeSessionSnapshot) => void;
  setPairPhoneModalOpen: (open: boolean) => void;
  pushPodAudit: (audit: PodVerificationResponse) => void;
  setRecentPodAudits: (audits: PodVerificationResponse[]) => void;
  setGeofences: (geofences: GeofenceResponse[]) => void;
  upsertGeofence: (geofence: GeofenceResponse) => void;
  removeGeofence: (id: number) => void;
  setGeofenceEvents: (events: GeofenceEventResponse[]) => void;
  pushGeofenceEvent: (event: GeofenceEventResponse) => void;
  setGeofenceDrawerOpen: (open: boolean) => void;
  setDrawingGeofenceMode: (drawing: boolean) => void;
  setColdChainAlerts: (alerts: ColdChainAlertEvent[]) => void;
  pushColdChainAlert: (alert: ColdChainAlertEvent) => void;
  markColdChainAlertAck: (alertId: string) => void;
  focusMapOn: (latitude: number, longitude: number, label?: string, zoom?: number) => void;
  setAiPaletteOpen: (open: boolean) => void;
  pushAiDispatchResult: (result: AiDispatchCommandResponse) => void;
  setMapHighlights: (vehicleIds: string[], hazardId: string | null) => void;
  clearMapHighlights: () => void;
  setXrayDrawerOpen: (open: boolean) => void;
  toggleXrayDrawer: () => void;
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
  bridgeSessions: [],
  pairPhoneModalOpen: false,
  recentPodAudits: [],
  geofences: [],
  geofenceEvents: [],
  geofenceDrawerOpen: false,
  drawingGeofenceMode: false,
  coldChainAlerts: [],
  mapFocusTarget: null,
  aiPaletteOpen: false,
  aiDispatchHistory: [],
  highlightedVehicleIds: [],
  highlightedHazardId: null,
  xrayDrawerOpen: false,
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

  setChaosDrawerOpen: (chaosDrawerOpen) =>
    set((state) => ({
      chaosDrawerOpen,
      geofenceDrawerOpen: chaosDrawerOpen ? false : state.geofenceDrawerOpen,
      xrayDrawerOpen: chaosDrawerOpen ? false : state.xrayDrawerOpen
    })),

  setBridgeSessions: (bridgeSessions) =>
    set({ bridgeSessions: Array.isArray(bridgeSessions) ? bridgeSessions : [] }),

  upsertBridgeSession: (session) =>
    set((state) => {
      const exists = state.bridgeSessions.some((s) => s.sessionId === session.sessionId);
      return {
        bridgeSessions: exists
          ? state.bridgeSessions.map((s) => (s.sessionId === session.sessionId ? session : s))
          : [session, ...state.bridgeSessions].slice(0, 12)
      };
    }),

  setPairPhoneModalOpen: (pairPhoneModalOpen) => set({ pairPhoneModalOpen }),

  pushPodAudit: (audit) =>
    set((state) => {
      const filtered = state.recentPodAudits.filter((item) => item.id !== audit.id);
      const updatedSessions = audit.bridgeSessionId
        ? state.bridgeSessions.map((s) =>
            s.sessionId === audit.bridgeSessionId
              ? { ...s, latestPodVerification: audit }
              : s
          )
        : state.bridgeSessions;
      return {
        recentPodAudits: [audit, ...filtered].slice(0, 12),
        bridgeSessions: updatedSessions
      };
    }),

  setRecentPodAudits: (recentPodAudits) =>
    set({ recentPodAudits: Array.isArray(recentPodAudits) ? recentPodAudits : [] }),

  setGeofences: (geofences) =>
    set({ geofences: Array.isArray(geofences) ? geofences : [] }),

  upsertGeofence: (geofence) =>
    set((state) => {
      const exists = state.geofences.some((g) => g.id === geofence.id);
      return {
        geofences: exists
          ? state.geofences.map((g) => (g.id === geofence.id ? geofence : g))
          : [...state.geofences, geofence]
      };
    }),

  removeGeofence: (id) =>
    set((state) => ({
      geofences: state.geofences.filter((g) => g.id !== id)
    })),

  setGeofenceEvents: (geofenceEvents) =>
    set({ geofenceEvents: Array.isArray(geofenceEvents) ? geofenceEvents : [] }),

  pushGeofenceEvent: (event) =>
    set((state) => {
      const filtered = state.geofenceEvents.filter(
        (item) => !(item.id > 0 && item.id === event.id)
      );
      return {
        geofenceEvents: [event, ...filtered].slice(0, 40)
      };
    }),

  setGeofenceDrawerOpen: (geofenceDrawerOpen) =>
    set((state) => ({
      geofenceDrawerOpen,
      chaosDrawerOpen: geofenceDrawerOpen ? false : state.chaosDrawerOpen,
      xrayDrawerOpen: geofenceDrawerOpen ? false : state.xrayDrawerOpen
    })),

  setDrawingGeofenceMode: (drawingGeofenceMode) => set({ drawingGeofenceMode }),

  setColdChainAlerts: (coldChainAlerts) =>
    set({ coldChainAlerts: Array.isArray(coldChainAlerts) ? coldChainAlerts : [] }),

  pushColdChainAlert: (alert) =>
    set((state) => {
      const filtered = state.coldChainAlerts.filter((item) => item.id !== alert.id);
      return {
        coldChainAlerts: [alert, ...filtered].slice(0, 30)
      };
    }),

  markColdChainAlertAck: (alertId) =>
    set((state) => ({
      coldChainAlerts: state.coldChainAlerts.map((item) =>
        item.id === alertId ? { ...item, acknowledged: true } : item
      )
    })),

  focusMapOn: (latitude, longitude, label, zoom = 12.5) =>
    set({
      mapFocusTarget: {
        latitude,
        longitude,
        zoom,
        label,
        ts: Date.now()
      }
    }),

  setAiPaletteOpen: (aiPaletteOpen) =>
    set((state) => ({
      aiPaletteOpen,
      chaosDrawerOpen: aiPaletteOpen ? false : state.chaosDrawerOpen,
      geofenceDrawerOpen: aiPaletteOpen ? false : state.geofenceDrawerOpen,
      xrayDrawerOpen: aiPaletteOpen ? false : state.xrayDrawerOpen
    })),

  pushAiDispatchResult: (result) =>
    set((state) => {
      const filtered = state.aiDispatchHistory.filter(
        (item) => item.commandId !== result.commandId
      );
      return {
        aiDispatchHistory: [result, ...filtered].slice(0, 12)
      };
    }),

  setMapHighlights: (vehicleIds, hazardId) =>
    set({
      highlightedVehicleIds: Array.isArray(vehicleIds) ? vehicleIds : [],
      highlightedHazardId: hazardId ?? null
    }),

  clearMapHighlights: () =>
    set({
      highlightedVehicleIds: [],
      highlightedHazardId: null
    }),

  setXrayDrawerOpen: (xrayDrawerOpen) =>
    set((state) => ({
      xrayDrawerOpen,
      chaosDrawerOpen: xrayDrawerOpen ? false : state.chaosDrawerOpen,
      geofenceDrawerOpen: xrayDrawerOpen ? false : state.geofenceDrawerOpen
    })),

  toggleXrayDrawer: () =>
    set((state) => {
      const next = !state.xrayDrawerOpen;
      return {
        xrayDrawerOpen: next,
        chaosDrawerOpen: next ? false : state.chaosDrawerOpen,
        geofenceDrawerOpen: next ? false : state.geofenceDrawerOpen
      };
    }),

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
      chaosDrawerOpen: false,
      bridgeSessions: [],
      pairPhoneModalOpen: false,
      recentPodAudits: [],
      geofences: [],
      geofenceEvents: [],
      geofenceDrawerOpen: false,
      drawingGeofenceMode: false,
      coldChainAlerts: [],
      mapFocusTarget: null,
      aiPaletteOpen: false,
      aiDispatchHistory: [],
      highlightedVehicleIds: [],
      highlightedHazardId: null,
      xrayDrawerOpen: false
    })
}));
