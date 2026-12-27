import { Wordmark } from '../common/Wordmark';
import { QuickFind } from './QuickFind';
import { demoMode } from '../../demo/mode';
import './workspace.css';
import type { ReactNode } from 'react';
import {
  Bell,
  ClipboardList,
  FileBarChart2,
  LayoutDashboard,
  LogOut,
  RefreshCw,
  Route,
  Truck,
  UserCircle,
  Users
} from 'lucide-react';
import { logout } from '../../api/auth';
import { canManageUsers, canViewAuditLogs, canViewReports, canViewVehicles } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { type NavView, useOpsStore } from '../../stores/opsStore';
import { ConnectionBadge } from '../common/ConnectionBadge';
import { IssueAlertBanner } from '../common/IssueAlertBanner';

interface AppShellProps {
  onRefreshAll: () => void;
  onReconnectWs: () => void;
  children: ReactNode;
}

export function AppShell({ onRefreshAll, onReconnectWs, children }: AppShellProps) {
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
    navItems.find((item) => item.id === activeView)?.label ?? activeView.replace('-', ' ');

  const handleLogout = async () => {
    if (demoMode) {
      window.location.assign('/');
      return;
    }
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
    <div className="ops">
      <aside className="ops-side">
        <div className="ops-logo">
          <button aria-label="FLOW overview" onClick={() => setActiveView('overview')}>
            <Wordmark />
          </button>
          <button className="compact-exit" onClick={handleLogout}>
            <LogOut size={15} />
            {demoMode ? 'Exit demo' : 'Sign out'}
          </button>
        </div>
        <p className="ops-caption">Workspace</p>
        <nav aria-label="Workspace">
          {navItems
            .filter((item) => item.visible)
            .map((item) => (
              <button
                key={item.id}
                onClick={() => setActiveView(item.id)}
                aria-current={activeView === item.id ? 'page' : undefined}
              >
                {item.icon} {item.label}
              </button>
            ))}
        </nav>
        <div className="ops-account">
          <div className="flex items-center gap-3">
            <span className="avatar">{user?.username.slice(0, 2).toUpperCase()}</span>
            <div className="min-w-0">
              <div className="text-xs font-bold truncate">{user?.username}</div>
              <div className="mt-1 font-mono text-[10px] text-[#aec6bd]">
                {user?.role.replace('_', ' ')}
              </div>
            </div>
          </div>
          <button onClick={handleLogout}>
            <LogOut size={15} />
            {demoMode ? 'Exit demo' : 'Sign out'}
          </button>
        </div>
      </aside>
      <div className="min-w-0">
        <header className="ops-header">
          <h1>{activeNavLabel}</h1>
          <div className="flex flex-wrap items-center gap-2">
            <QuickFind />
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

            {demoMode ? (
              <span className="demo-flag">Sample data</span>
            ) : (
              <ConnectionBadge
                status={wsStatus}
                retryCount={wsRetryCount}
                onReconnect={onReconnectWs}
              />
            )}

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

        <main className="ops-content space-y-5">
          <IssueAlertBanner
            alerts={issueAlerts}
            onInspect={(tripId) => {
              setActiveView('trips');
              openTripDrawer(tripId, 'issues');
            }}
            onDismiss={dismissIssueAlert}
          />
          <div key={activeView} className="ops-page">
            {children}
          </div>
        </main>
      </div>
    </div>
  );
}
