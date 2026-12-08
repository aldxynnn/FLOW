import type { ReactNode } from 'react';
import {
  Activity,
  Bell,
  ClipboardList,
  Cpu,
  FileBarChart2,
  LayoutDashboard,
  LogOut,
  Mic,
  RefreshCw,
  Route,
  Truck,
  UserCircle,
  Users
} from 'lucide-react';
import { logout } from '../../api/auth';
import {
  canManageUsers,
  canOperateSimulator,
  canViewAuditLogs,
  canViewReports,
  canViewVehicles,
  canViewXray
} from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { type NavView, useOpsStore } from '../../stores/opsStore';
import { ConnectionBadge } from '../common/ConnectionBadge';
import { IssueAlertBanner } from '../common/IssueAlertBanner';

interface AppShellProps {
  onRefreshAll: () => void;
  onReconnectWs: () => void;
  children: ReactNode;
}

export function AppShell({
  onRefreshAll,
  onReconnectWs,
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
  const resetOpsState = useOpsStore((s) => s.resetOpsState);
  const setAiPaletteOpen = useOpsStore((s) => s.setAiPaletteOpen);
  const toggleXrayDrawer = useOpsStore((s) => s.toggleXrayDrawer);

  const navItems: { id: NavView; label: string; icon: ReactNode; visible: boolean }[] = [
    {
      id: 'overview',
      label: 'Overview',
      icon: <LayoutDashboard className="h-4 w-4" />,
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
      icon: <ClipboardList className="h-4 w-4" />,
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
    <div className="min-h-screen bg-flow-bg md:grid md:grid-cols-[240px_minmax(0,1fr)]">
      <aside className="flex flex-col border-b border-flow-border bg-white px-4 py-5 md:sticky md:top-0 md:h-screen md:border-b-0 md:border-r">
        <div className="flex items-center justify-between gap-2 px-1">
          <div className="flex items-center gap-3">
            <img
              src="/assets/flow_logo.png"
              alt="FLOW"
              className="h-9 w-9 rounded-xl object-contain"
            />
            <div>
              <div className="text-sm font-bold tracking-wider text-flow-ink">FLOW</div>
              <div className="text-[11px] text-flow-muted">Fleet &amp; Operations</div>
            </div>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            aria-label="Sign out"
            className="inline-flex items-center gap-1 rounded-lg border border-flow-border bg-white px-2.5 py-1.5 text-xs font-medium text-flow-ink-soft hover:bg-red-50 hover:text-flow-danger md:hidden"
          >
            <LogOut className="h-3.5 w-3.5" />
            <span>Sign out</span>
          </button>
        </div>

        <nav className="mt-6 flex flex-wrap gap-1 md:flex-col">
          {navItems
            .filter((item) => item.visible)
            .map((item) => {
              const active = activeView === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setActiveView(item.id)}
                  className={`flex items-center gap-2.5 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                    active
                      ? 'bg-flow-green-soft text-flow-green-dark'
                      : 'text-flow-muted hover:bg-flow-surface hover:text-flow-ink'
                  }`}
                >
                  {item.icon}
                  <span>{item.label}</span>
                </button>
              );
            })}
        </nav>

        <div className="mt-auto hidden pt-4 md:block">
          <div className="rounded-xl border border-flow-border-soft bg-flow-surface p-3">
            <div className="flex items-center justify-between text-xs">
              <span className="font-semibold text-flow-ink">{user?.username}</span>
              <span className="rounded bg-flow-green-soft px-1.5 py-0.5 text-[10px] font-bold text-flow-green-dark">
                {user?.role}
              </span>
            </div>
            <button
              type="button"
              onClick={handleLogout}
              className="mt-2.5 flex w-full items-center justify-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1.5 text-xs font-medium text-flow-ink-soft hover:bg-red-50 hover:text-flow-danger"
            >
              <LogOut className="h-3.5 w-3.5" />
              Sign out
            </button>
          </div>
        </div>
      </aside>

      <div className="flex min-w-0 flex-col">
        <header className="sticky top-0 z-20 flex flex-wrap items-center justify-between gap-2.5 border-b border-flow-border bg-white/95 px-5 py-3 backdrop-blur">
          <div className="flex items-center gap-2 text-sm font-semibold text-flow-ink">
            <Activity className="h-4 w-4 text-flow-green" />
            <span>{activeNavLabel}</span>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {canOperateSimulator(user?.role) && (
              <button
                type="button"
                onClick={() => setAiPaletteOpen(true)}
                title="Open Voice & AI Command Dispatcher (Ctrl+K)"
                className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs font-semibold text-flow-ink transition hover:border-flow-green hover:bg-flow-green-soft hover:text-flow-green-dark"
              >
                <Mic className="h-3.5 w-3.5 text-flow-green" />
                <span>AI Dispatch</span>
                <kbd className="hidden rounded border border-flow-border bg-white px-1 py-0.5 text-[10px] font-medium text-flow-muted sm:inline">
                  Ctrl+K
                </kbd>
              </button>
            )}

            {canViewXray(user?.role) && (
              <button
                type="button"
                onClick={toggleXrayDrawer}
                title="Toggle Engineering X-Ray Overlay (Ctrl+Shift+X)"
                className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-2.5 py-1.5 text-xs font-semibold text-flow-ink transition hover:border-slate-400 hover:bg-flow-surface"
              >
                <Cpu className="h-3.5 w-3.5 text-slate-700" />
                <span>X-Ray</span>
                <kbd className="hidden rounded border border-flow-border bg-flow-surface px-1 py-0.5 text-[10px] font-medium text-flow-muted lg:inline">
                  Ctrl+Shift+X
                </kbd>
              </button>
            )}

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
                className="inline-flex items-center gap-1.5 rounded-full border border-red-200 bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-700 tabular-nums hover:bg-red-100"
              >
                <Bell className="h-3.5 w-3.5" />
                {issueAlerts.length} Alert{issueAlerts.length > 1 ? 's' : ''}
              </button>
            )}

            <ConnectionBadge
              status={wsStatus}
              retryCount={wsRetryCount}
              onReconnect={onReconnectWs}
            />

            <button
              type="button"
              onClick={onRefreshAll}
              title="Refresh operational data"
              className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-white px-3 py-1.5 text-xs font-medium text-flow-ink-soft hover:bg-flow-surface"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Refresh</span>
            </button>
          </div>
        </header>

        <main className="flex-1 space-y-5 p-5">
          <IssueAlertBanner
            alerts={issueAlerts}
            onInspect={(tripId) => {
              setActiveView('trips');
              openTripDrawer(tripId, 'issues');
            }}
            onDismiss={dismissIssueAlert}
          />
          {children}
        </main>
      </div>
    </div>
  );
}
