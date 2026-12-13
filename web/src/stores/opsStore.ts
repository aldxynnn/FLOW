import { create } from 'zustand';
import type {
  ColdChainAlertEvent,
  GeofenceEventResponse,
  GeofenceResponse,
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
  geofences: GeofenceResponse[];
  geofenceEvents: GeofenceEventResponse[];
  geofenceDrawerOpen: boolean;
  drawingGeofenceMode: boolean;
  coldChainAlerts: ColdChainAlertEvent[];
  mapFocusTarget: MapFocusTarget | null;
  setWsStatus: (status: WsConnectionStatus, retryCount?: number) => void;
  markEventReceived: () => void;
  setActiveView: (view: NavView) => void;
  openTripDrawer: (tripId: number, tab?: TripDrawerTab) => void;
  closeTripDrawer: () => void;
  pushIssueAlert: (issue: TripIssueResponse) => void;
  syncIssueAlert: (issue: TripIssueResponse) => void;
  dismissIssueAlert: (issueId: number) => void;
  clearIssueAlerts: () => void;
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
  geofences: [],
  geofenceEvents: [],
  geofenceDrawerOpen: false,
  drawingGeofenceMode: false,
  coldChainAlerts: [],
  mapFocusTarget: null,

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

  setGeofenceDrawerOpen: (geofenceDrawerOpen) => set({ geofenceDrawerOpen }),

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
      geofences: [],
      geofenceEvents: [],
      geofenceDrawerOpen: false,
      drawingGeofenceMode: false,
      coldChainAlerts: [],
      mapFocusTarget: null
    })
}));
