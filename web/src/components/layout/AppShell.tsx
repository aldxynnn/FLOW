import { useEffect, useState, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  Bell,
  Command,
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
import { CommandPaletteModal } from './CommandPaletteModal';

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
  const queryClient = useQueryClient();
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

  const [paletteOpen, setPaletteOpen] = useState(false);

  const dispatchAllowed = canCreateTrip(user?.role);
  const geofenceVisible = canDispatch(user?.role);
  const activeGeofenceCount = geofences.filter((g) => g.active).length;

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault();
        setPaletteOpen((prev) => !prev);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  const navItems: { id: NavView; label: string; icon: ReactNode; visible: boolean }[] = [
    {
      id: 'overview',
      label: 'Overview',
      icon: <MapIcon className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
      visible: true
    },
    {
      id: 'trips',
      label: 'Trips',
      icon: <Route className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
      visible: true
    },
    {
      id: 'vehicles',
      label: 'Vehicles',
      icon: <Truck className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
      visible: canViewVehicles(user?.role)
    },
    {
      id: 'reports',
      label: 'Reports',
      icon: <FileBarChart2 className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
      visible: canViewReports(user?.role)
    },
    {
      id: 'audit',
      label: 'Audit Log',
      icon: <ShieldCheck className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
      visible: canViewAuditLogs(user?.role)
    },
    {
      id: 'users',
      label: 'People',
      icon: <Users className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
      visible: canManageUsers(user?.role)
    },
    {
      id: 'profile',
      label: 'Profile',
      icon: <UserCircle className="h-[18px] w-[18px] shrink-0" strokeWidth={1.75} />,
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
      queryClient.clear();
      clearSession();
      resetOpsState();
    }
  };

  return (
    <div className="min-h-dvh bg-diorama-canvas text-diorama-ink">
      {/* Calm Light Warm Ceramic Sidebar (216px desktop/tablet with always-visible labels) */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-[216px] flex-col justify-between border-r border-diorama-border bg-diorama-surface text-diorama-ink md:flex">
        {/* Top Brand Header */}
        <div className="flex h-14 shrink-0 items-center border-b border-diorama-divider px-4">
          <button
            type="button"
            onClick={() => setActiveView('overview')}
            aria-label="FLOW Home"
            className="diorama-control flex items-center gap-2.5 px-1 py-1 text-left hover:opacity-85"
          >
            <FlowBrandMark className="h-7 w-7 shrink-0" />
            <span className="flex items-baseline gap-1.5">
              <span className="text-sm font-extrabold tracking-tight text-diorama-ink">
                FLOW
              </span>
              <span className="text-xs font-medium text-diorama-muted">Fleet</span>
            </span>
          </button>
        </div>

        {/* Primary Navigation with Visible Labels */}
        <nav
          aria-label="Primary navigation"
          className="flex-1 space-y-1 overflow-y-auto px-3 py-3"
        >
          {visibleNavItems.map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                aria-current={active ? 'page' : undefined}
                onClick={() => setActiveView(item.id)}
                className={`diorama-control flex w-full items-center gap-2.5 px-3 py-2 text-left text-sm ${
                  active
                    ? 'bg-diorama-apricot font-bold text-diorama-ink'
                    : 'font-medium text-diorama-ink-soft hover:bg-diorama-canvas hover:text-diorama-ink'
                }`}
              >
                <span className={active ? 'text-diorama-coral' : 'text-diorama-muted'}>
                  {item.icon}
                </span>
                <span className="truncate">{item.label}</span>
              </button>
            );
          })}
        </nav>

        {/* Bottom Operator Footer */}
        <div className="flex items-center justify-between gap-2 border-t border-diorama-divider p-3">
          <button
            type="button"
            onClick={() => setActiveView('profile')}
            aria-label="Open operator profile"
            className="diorama-control flex min-w-0 flex-1 items-center gap-2.5 px-1.5 py-1 text-left hover:bg-diorama-canvas"
          >
            <span className="diorama-mono flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-diorama-border bg-diorama-canvas text-xs font-bold uppercase text-diorama-ink">
              {(user?.username ?? 'OP').slice(0, 2)}
            </span>
            <span className="min-w-0 flex-1">
              <span className="block truncate text-xs font-bold text-diorama-ink">
                {user?.username ?? 'Account'}
              </span>
              <span className="block truncate text-xs text-diorama-muted">
                {user?.role?.replace('_', ' ') ?? 'Operator'}
              </span>
            </span>
          </button>
          <button
            type="button"
            onClick={handleLogout}
            aria-label="Sign out"
            title="Sign out"
            className="diorama-control flex h-8 w-8 shrink-0 items-center justify-center text-diorama-muted hover:bg-diorama-danger-soft hover:text-diorama-danger"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </aside>

      {/* Mobile Bottom Navigation Dock */}
      <nav
        aria-label="Mobile navigation"
        className="fixed inset-x-0 bottom-0 z-30 flex items-center gap-1 overflow-x-auto border-t border-diorama-border bg-diorama-surface/95 px-2 py-1.5 backdrop-blur-md md:hidden"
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
              className={`diorama-control flex min-w-[60px] flex-1 flex-col items-center justify-center gap-0.5 px-1.5 py-1.5 text-xs font-semibold ${
                active ? 'bg-diorama-apricot text-diorama-coral-ink' : 'text-diorama-muted'
              }`}
            >
              {item.icon}
              <span className="whitespace-nowrap text-xs leading-tight">{item.label}</span>
            </button>
          );
        })}
      </nav>

      {/* Main Workspace Canvas (Slim Top Command Bar + Wide Content Stage) */}
      <div className="flex min-h-dvh flex-col md:pl-[216px]">
        <header className="sticky top-0 z-20 flex h-14 shrink-0 items-center justify-between gap-3 border-b border-diorama-border bg-diorama-surface/92 px-4 backdrop-blur-md lg:px-6">
          {/* Left: Mobile logo + Active Section Title + Command Trigger */}
          <div className="flex min-w-0 items-center gap-3">
            <FlowBrandMark className="h-7 w-7 md:hidden" />
            <div className="flex min-w-0 items-center gap-2">
              <span className="truncate text-sm font-extrabold tracking-tight text-diorama-ink">
                {activeNavLabel}
              </span>
            </div>

            <button
              type="button"
              onClick={() => setPaletteOpen(true)}
              title="Quick command palette (Ctrl+K)"
              className="diorama-control hidden items-center gap-2 border border-diorama-border bg-diorama-canvas px-2.5 py-1 text-xs text-diorama-muted hover:border-diorama-ink-soft hover:text-diorama-ink lg:inline-flex"
            >
              <Command className="h-3 w-3 text-diorama-coral" />
              <span>Quick jump…</span>
              <kbd className="diorama-control diorama-mono border border-diorama-border bg-diorama-surface px-1.5 py-0.5 text-xs font-semibold text-diorama-ink-soft">
                Ctrl K
              </kbd>
            </button>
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
                className="diorama-control inline-flex items-center gap-1.5 whitespace-nowrap border border-diorama-border bg-diorama-surface px-2.5 py-1.5 text-xs font-bold text-diorama-ink hover:border-diorama-ink-soft hover:bg-diorama-canvas sm:px-3"
              >
                <Pentagon className="h-3.5 w-3.5 shrink-0 text-diorama-coral" />
                <span>
                  Geofences
                  {activeGeofenceCount > 0 ? (
                    <span className="hidden sm:inline"> ({activeGeofenceCount})</span>
                  ) : null}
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
                className="diorama-dark-pill inline-flex items-center gap-1.5 whitespace-nowrap px-3 py-1.5 text-xs font-bold hover:bg-diorama-ink-soft sm:px-3.5"
              >
                <Plus className="h-3.5 w-3.5 shrink-0 text-diorama-coral" />
                <span>Dispatch</span>
              </button>
            )}
          </div>
        </header>

        <main
          className={`mx-auto w-full flex-1 space-y-5 px-4 pb-24 pt-4 md:pb-10 lg:px-6 ${
            activeView === 'overview' ? 'max-w-[1600px]' : 'max-w-[1440px]'
          }`}
        >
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

      <CommandPaletteModal
        open={paletteOpen}
        onClose={() => setPaletteOpen(false)}
        onOpenQuickDispatch={onOpenQuickDispatch}
      />
    </div>
  );
}
