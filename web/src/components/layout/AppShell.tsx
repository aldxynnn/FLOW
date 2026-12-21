import type { ReactNode } from 'react';
import {
  Bell,
  FileBarChart2,
  LogOut,
  Map as MapIcon,
  Pentagon,
  Plus,
  RefreshCw,
  Route,
  ShieldCheck,
  Truck,
  UserCircle,
  Users
} from 'lucide-react';
import { logout } from '../../api/auth';
import {
  canCreateTrip,
  canDispatch,
  canManageUsers,
  canViewAuditLogs,
  canViewReports,
  canViewVehicles
} from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { type NavView, useOpsStore } from '../../stores/opsStore';
import { ConnectionBadge } from '../common/ConnectionBadge';
import { IssueAlertBanner } from '../common/IssueAlertBanner';
import { FlowBrandMark } from '../diorama/CargoIllustrations';

interface AppShellProps {
  onRefreshAll: () => void;
  onReconnectWs: () => void;
  onOpenQuickDispatch?: () => void;
  children: ReactNode;
}

export function AppShell({
  onRefreshAll,
  onReconnectWs,
  onOpenQuickDispatch,
  children
}: AppShellProps) {
  const user = useAuthStore((s) => s.user);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const clearSession = useAuthStore((s) => s.clearSession);

  const activeView = useOpsStore((s) => s.activeView);
  const setActiveView = useOpsStore((s) => s.setActiveView);
  const wsStatus = useOpsStore((s) => s.wsStatus);
  const wsRetryCount = useOpsStore((s) => s.wsRetryCount);
  const issueAlerts = useOpsStore((s) => s.issueAlerts);
  const dismissIssueAlert = useOpsStore((s) => s.dismissIssueAlert);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const setGeofenceDrawerOpen = useOpsStore((s) => s.setGeofenceDrawerOpen);
  const geofences = useOpsStore((s) => s.geofences);
  const resetOpsState = useOpsStore((s) => s.resetOpsState);

  const isMapView = activeView === 'overview';
  const dispatchAllowed = canCreateTrip(user?.role);
  const geofenceVisible = canDispatch(user?.role);
  const activeGeofenceCount = geofences.filter((g) => g.active).length;

  const navItems: { id: NavView; label: string; icon: ReactNode; visible: boolean }[] = [
    {
      id: 'overview',
      label: 'Overview',
      icon: <MapIcon className="h-4 w-4" />,
      visible: true
    },
    {
      id: 'trips',
      label: 'Trips',
      icon: <Route className="h-4 w-4" />,
      visible: true
    },
    {
      id: 'vehicles',
      label: 'Vehicles',
      icon: <Truck className="h-4 w-4" />,
      visible: canViewVehicles(user?.role)
    },
    {
      id: 'reports',
      label: 'Reports',
      icon: <FileBarChart2 className="h-4 w-4" />,
      visible: canViewReports(user?.role)
    },
    {
      id: 'audit',
      label: 'Audit Log',
      icon: <ShieldCheck className="h-4 w-4" />,
      visible: canViewAuditLogs(user?.role)
    },
    {
      id: 'users',
      label: 'People',
      icon: <Users className="h-4 w-4" />,
      visible: canManageUsers(user?.role)
    },
    {
      id: 'profile',
      label: 'Profile',
      icon: <UserCircle className="h-4 w-4" />,
      visible: true
    }
  ];

  const activeNavLabel =
    navItems.find((item) => item.id === activeView)?.label ??
    activeView.replace('-', ' ');

  const handleLogout = async () => {
    try {
      await logout({ refreshToken: refreshToken ?? undefined });
    } catch {
      // Ignore network errors on logout
    } finally {
      clearSession();
      resetOpsState();
    }
  };

  return (
    <div className="min-h-dvh bg-diorama-canvas text-diorama-ink">
      {/* Top Floating Cargo Diorama Header */}
      <header
        className={
          isMapView
            ? 'pointer-events-none fixed inset-x-0 top-0 z-30 flex items-center justify-between gap-2 px-4 pt-3'
            : 'sticky top-0 z-30 flex flex-wrap items-center justify-between gap-3 border-b border-diorama-border bg-diorama-surface/95 px-4 py-3 backdrop-blur-md md:pl-20 md:pr-6'
        }
      >
        {/* Top-left FLOW Brand Pill */}
        <div className="diorama-pill pointer-events-auto flex items-center gap-2.5 px-3 py-1.5">
          <FlowBrandMark className="h-8 w-8 text-sm" />
          <div className="leading-tight">
            <div className="flex items-center gap-1.5">
              <span className="text-sm font-extrabold tracking-tight text-diorama-ink">
                FLOW
              </span>
              <span className="text-xs font-semibold text-diorama-muted">·</span>
              <span className="text-xs font-bold text-diorama-coral-ink">
                {activeNavLabel}
              </span>
            </div>
            <div className="diorama-mono text-xs text-diorama-muted">
              {user?.username ?? 'operator'}
            </div>
          </div>
        </div>

        {/* Top-right Telemetry Status + Dispatch CTA */}
        <div className="pointer-events-auto flex flex-wrap items-center gap-2">
          {issueAlerts.length > 0 && (
            <button
              type="button"
              onClick={() => {
                const first = issueAlerts[0];
                if (first) {
                  setActiveView('trips');
                  openTripDrawer(first.tripId, 'issues');
                }
              }}
              className="diorama-mono inline-flex items-center gap-1.5 rounded-full border border-diorama-danger/30 bg-diorama-danger-soft px-3 py-1.5 text-xs font-bold text-diorama-danger hover:opacity-90"
            >
              <Bell className="h-3.5 w-3.5" />
              {issueAlerts.length} Alert{issueAlerts.length > 1 ? 's' : ''}
            </button>
          )}

          <div className="diorama-pill hidden items-center gap-1.5 px-2 py-1 sm:flex">
            <ConnectionBadge
              status={wsStatus}
              retryCount={wsRetryCount}
              onReconnect={onReconnectWs}
            />
            <button
              type="button"
              onClick={onRefreshAll}
              title="Refresh operational data"
              aria-label="Refresh operational data"
              className="rounded-full p-1.5 text-diorama-ink-soft hover:bg-diorama-canvas hover:text-diorama-ink"
            >
              <RefreshCw className="h-3.5 w-3.5" />
            </button>
          </div>

          {geofenceVisible && (
            <button
              type="button"
              onClick={() => {
                if (activeView !== 'overview') {
                  setActiveView('overview');
                }
                setGeofenceDrawerOpen(true);
              }}
              className="diorama-pill inline-flex items-center gap-1.5 border border-diorama-border bg-diorama-apricot px-3 py-2 text-xs font-bold text-diorama-coral-ink hover:bg-diorama-apricot-deep"
            >
              <Pentagon className="h-3.5 w-3.5" />
              <span>
                Geofences
                {activeGeofenceCount > 0 ? ` (${activeGeofenceCount})` : ''}
              </span>
            </button>
          )}

          {dispatchAllowed && (
            <button
              type="button"
              onClick={() => {
                if (onOpenQuickDispatch) {
                  onOpenQuickDispatch();
                } else {
                  setActiveView('trips');
                }
              }}
              className="diorama-dark-pill inline-flex items-center gap-2 px-3.5 py-2 text-xs font-bold hover:bg-diorama-ink-soft"
            >
              <span className="flex h-5 w-5 items-center justify-center rounded-full bg-diorama-coral text-diorama-surface">
                <Plus className="h-3.5 w-3.5" />
              </span>
              <span>Dispatch</span>
            </button>
          )}
        </div>
      </header>

      {/* Minimal Left Floating Ceramic Dock (Desktop) / Compact Floating Bar (Mobile) */}
      <nav
        aria-label="Primary navigation"
        className="diorama-float fixed bottom-3 left-3 right-3 z-30 flex items-center justify-around gap-1 p-1.5 md:bottom-auto md:left-4 md:right-auto md:top-20 md:flex-col md:justify-start md:p-2"
      >
        {navItems
          .filter((item) => item.visible)
          .map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                aria-label={item.label}
                aria-current={active ? 'page' : undefined}
                title={item.label}
                onClick={() => setActiveView(item.id)}
                className={`diorama-tile flex h-10 w-10 items-center justify-center ${
                  active
                    ? 'bg-diorama-coral text-diorama-surface shadow-sm'
                    : 'text-diorama-ink-soft hover:bg-diorama-apricot hover:text-diorama-ink'
                }`}
              >
                {item.icon}
                <span className="sr-only">{item.label}</span>
              </button>
            );
          })}

        <div className="hidden h-px w-7 bg-diorama-divider md:my-1 md:block" />

        <button
          type="button"
          onClick={handleLogout}
          aria-label="Sign out"
          title="Sign out"
          className="diorama-tile hidden h-10 w-10 items-center justify-center text-diorama-muted hover:bg-diorama-danger-soft hover:text-diorama-danger md:flex"
        >
          <LogOut className="h-4 w-4" />
          <span className="sr-only">Sign out</span>
        </button>
      </nav>

      {/* Main Content Surface */}
      <main
        className={
          isMapView
            ? 'relative min-h-dvh w-full'
            : 'mx-auto max-w-7xl space-y-5 px-4 pb-24 pt-5 md:pb-10 md:pl-22 md:pr-6'
        }
      >
        {issueAlerts.length > 0 && (
          <div
            className={
              isMapView
                ? 'pointer-events-auto fixed left-20 right-4 top-20 z-20 max-w-xl'
                : ''
            }
          >
            <IssueAlertBanner
              alerts={issueAlerts}
              onInspect={(tripId) => {
                setActiveView('trips');
                openTripDrawer(tripId, 'issues');
              }}
              onDismiss={dismissIssueAlert}
            />
          </div>
        )}
        {children}
      </main>
    </div>
  );
}
