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

  const dispatchAllowed = canCreateTrip(user?.role);
  const geofenceVisible = canDispatch(user?.role);
  const activeGeofenceCount = geofences.filter((g) => g.active).length;

  const navItems: { id: NavView; label: string; icon: ReactNode; visible: boolean }[] = [
    {
      id: 'overview',
      label: 'Overview',
      icon: <MapIcon className="h-4 w-4 shrink-0" />,
      visible: true
    },
    {
      id: 'trips',
      label: 'Trips',
      icon: <Route className="h-4 w-4 shrink-0" />,
      visible: true
    },
    {
      id: 'vehicles',
      label: 'Vehicles',
      icon: <Truck className="h-4 w-4 shrink-0" />,
      visible: canViewVehicles(user?.role)
    },
    {
      id: 'reports',
      label: 'Reports',
      icon: <FileBarChart2 className="h-4 w-4 shrink-0" />,
      visible: canViewReports(user?.role)
    },
    {
      id: 'audit',
      label: 'Audit Log',
      icon: <ShieldCheck className="h-4 w-4 shrink-0" />,
      visible: canViewAuditLogs(user?.role)
    },
    {
      id: 'users',
      label: 'People',
      icon: <Users className="h-4 w-4 shrink-0" />,
      visible: canManageUsers(user?.role)
    },
    {
      id: 'profile',
      label: 'Profile',
      icon: <UserCircle className="h-4 w-4 shrink-0" />,
      visible: true
    }
  ];

  const visibleNavItems = navItems.filter((item) => item.visible);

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
      {/* Desktop Left Sidebar (lg: 224px labeled workspace nav; md: 68px icon rail) */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden border-r border-diorama-border bg-diorama-surface md:flex md:w-[68px] md:flex-col lg:w-56">
        <div className="flex h-14 items-center gap-2.5 border-b border-diorama-divider px-4">
          <FlowBrandMark className="h-8 w-8" />
          <div className="hidden min-w-0 lg:block">
            <div className="text-sm font-extrabold tracking-tight text-diorama-ink">
              FLOW
            </div>
            <div className="truncate text-xs text-diorama-muted">
              Fleet Operations
            </div>
          </div>
        </div>

        <nav
          aria-label="Primary navigation"
          className="flex-1 space-y-1 overflow-y-auto p-2.5"
        >
          {visibleNavItems.map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                aria-label={item.label}
                aria-current={active ? 'page' : undefined}
                title={item.label}
                onClick={() => setActiveView(item.id)}
                className={`diorama-control flex w-full items-center justify-center gap-3 px-3 py-2.5 text-sm font-semibold lg:justify-start ${
                  active
                    ? 'bg-diorama-apricot text-diorama-ink'
                    : 'text-diorama-ink-soft hover:bg-diorama-canvas hover:text-diorama-ink'
                }`}
              >
                <span className={active ? 'text-diorama-coral' : 'text-diorama-muted'}>
                  {item.icon}
                </span>
                <span className="hidden truncate lg:inline">{item.label}</span>
              </button>
            );
          })}
        </nav>

        <div className="border-t border-diorama-divider p-2.5">
          <div className="hidden items-center justify-between gap-2 px-2.5 pb-2 lg:flex">
            <div className="min-w-0">
              <div className="truncate text-xs font-bold text-diorama-ink">
                {user?.username ?? 'operator'}
              </div>
              <div className="diorama-mono truncate text-xs text-diorama-muted">
                {user?.role?.replace('_', ' ') ?? ''}
              </div>
            </div>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            aria-label="Sign out"
            title="Sign out"
            className="diorama-control flex w-full items-center justify-center gap-2.5 px-3 py-2 text-xs font-semibold text-diorama-muted hover:bg-diorama-danger-soft hover:text-diorama-danger lg:justify-start"
          >
            <LogOut className="h-4 w-4 shrink-0" />
            <span className="hidden lg:inline">Sign out</span>
          </button>
        </div>
      </aside>

      {/* Mobile Bottom Navigation Bar */}
      <nav
        aria-label="Mobile navigation"
        className="fixed inset-x-0 bottom-0 z-30 flex items-center justify-around border-t border-diorama-border bg-diorama-surface/95 px-2 py-1.5 backdrop-blur-md md:hidden"
      >
        {visibleNavItems.map((item) => {
          const active = activeView === item.id;
          return (
            <button
              key={item.id}
              type="button"
              aria-label={item.label}
              aria-current={active ? 'page' : undefined}
              onClick={() => setActiveView(item.id)}
              className={`diorama-control flex flex-1 flex-col items-center justify-center gap-0.5 py-1.5 text-xs font-semibold ${
                active ? 'text-diorama-coral-ink' : 'text-diorama-muted'
              }`}
            >
              {item.icon}
              <span className="max-w-[60px] truncate text-xs leading-tight">
                {item.label}
              </span>
            </button>
          );
        })}
      </nav>

      {/* Workspace Column (Top Bar + Content) — zero fixed overlaps at any breakpoint */}
      <div className="flex min-h-dvh flex-col md:pl-[68px] lg:pl-56">
        <header className="sticky top-0 z-20 flex h-14 shrink-0 items-center justify-between gap-3 border-b border-diorama-border bg-diorama-surface/95 px-4 backdrop-blur-md lg:px-6">
          {/* Left: Mobile brand + Active section heading */}
          <div className="flex min-w-0 items-center gap-2.5">
            <FlowBrandMark className="h-7 w-7 md:hidden" />
            <span className="truncate text-sm font-extrabold tracking-tight text-diorama-ink">
              {activeNavLabel}
            </span>
          </div>

          {/* Right: Live status, Refresh, Geofences, Dispatch */}
          <div className="flex shrink-0 items-center gap-2">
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
                className="diorama-mono inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border border-diorama-danger/30 bg-diorama-danger-soft px-2.5 py-1 text-xs font-bold text-diorama-danger hover:opacity-90"
              >
                <Bell className="h-3.5 w-3.5 shrink-0" />
                <span>
                  {issueAlerts.length} Alert{issueAlerts.length > 1 ? 's' : ''}
                </span>
              </button>
            )}

            <div className="hidden items-center gap-1 sm:flex">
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
                className="diorama-control p-2 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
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
                className="diorama-control inline-flex items-center gap-1.5 whitespace-nowrap border border-diorama-border bg-diorama-surface px-3 py-1.5 text-xs font-bold text-diorama-ink hover:border-diorama-ink-soft hover:bg-diorama-canvas"
              >
                <Pentagon className="h-3.5 w-3.5 shrink-0 text-diorama-coral" />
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
                className="diorama-dark-pill inline-flex items-center gap-1.5 whitespace-nowrap px-3.5 py-1.5 text-xs font-bold hover:bg-diorama-ink-soft"
              >
                <Plus className="h-3.5 w-3.5 shrink-0 text-diorama-coral" />
                <span>Dispatch</span>
              </button>
            )}
          </div>
        </header>

        <main className="mx-auto w-full max-w-[1400px] flex-1 space-y-5 px-4 pb-24 pt-5 md:pb-10 lg:px-6">
          {issueAlerts.length > 0 && (
            <IssueAlertBanner
              alerts={issueAlerts}
              onInspect={(tripId) => {
                setActiveView('trips');
                openTripDrawer(tripId, 'issues');
              }}
              onDismiss={dismissIssueAlert}
            />
          )}
          <div key={activeView} className="flow-page-enter">
            {children}
          </div>
        </main>
      </div>
    </div>
  );
}
