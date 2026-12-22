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
  const [railTooltip, setRailTooltip] = useState<{ label: string; top: number } | null>(null);

  const showRailTooltip = (label: string, element: HTMLElement) => {
    const rect = element.getBoundingClientRect();
    setRailTooltip({ label, top: rect.top + rect.height / 2 });
  };

  const hideRailTooltip = () => setRailTooltip(null);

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
    hideRailTooltip();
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
      {/* Slim Architectural Obsidian Rail (72px desktop/tablet — frees 152px for the 3D spatial map) */}
      <aside className="fixed inset-y-0 left-0 z-30 hidden w-[72px] flex-col items-center justify-between border-r border-diorama-rail-border bg-diorama-rail py-3 text-diorama-surface md:flex">
        {/* Top Brand Emblem */}
        <button
          type="button"
          onClick={() => {
            hideRailTooltip();
            setActiveView('overview');
          }}
          onMouseEnter={(e) => showRailTooltip('FLOW · Overview', e.currentTarget)}
          onMouseLeave={hideRailTooltip}
          onFocus={(e) => showRailTooltip('FLOW · Overview', e.currentTarget)}
          onBlur={hideRailTooltip}
          aria-label="FLOW Home"
          className="diorama-tile flex h-11 w-11 items-center justify-center bg-diorama-rail-surface hover:bg-diorama-rail-border"
        >
          <FlowBrandMark inverted className="h-7 w-7" />
        </button>

        {/* Primary Icon Navigation with Coral Active Rail Indicator & Instant Floating Tooltips */}
        <nav
          aria-label="Primary navigation"
          className="my-3 flex flex-1 flex-col items-center gap-1.5 overflow-y-auto px-2 py-1"
        >
          {visibleNavItems.map((item) => {
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                aria-label={item.label}
                aria-current={active ? 'page' : undefined}
                onClick={() => {
                  hideRailTooltip();
                  setActiveView(item.id);
                }}
                onMouseEnter={(e) => showRailTooltip(item.label, e.currentTarget)}
                onMouseLeave={hideRailTooltip}
                onFocus={(e) => showRailTooltip(item.label, e.currentTarget)}
                onBlur={hideRailTooltip}
                className={`group diorama-tile relative flex h-11 w-11 items-center justify-center ${
                  active
                    ? 'bg-diorama-rail-surface text-diorama-surface'
                    : 'text-diorama-rail-muted hover:bg-diorama-rail-surface/70 hover:text-diorama-surface'
                }`}
              >
                {active && (
                  <span
                    aria-hidden="true"
                    className="absolute -left-2 h-5 w-1 rounded-full bg-diorama-coral"
                  />
                )}
                <span className={active ? 'text-diorama-coral' : undefined}>{item.icon}</span>
                <span className="sr-only">{item.label}</span>
              </button>
            );
          })}
        </nav>

        {/* Bottom Operator Badge + Sign out */}
        <div className="flex flex-col items-center gap-2 border-t border-diorama-rail-border pt-3">
          <button
            type="button"
            onClick={() => {
              hideRailTooltip();
              setActiveView('profile');
            }}
            onMouseEnter={(e) =>
              showRailTooltip(
                `${user?.username ?? 'Account'} · ${user?.role?.replace('_', ' ') ?? 'Operator'}`,
                e.currentTarget
              )
            }
            onMouseLeave={hideRailTooltip}
            onFocus={(e) =>
              showRailTooltip(
                `${user?.username ?? 'Account'} · ${user?.role?.replace('_', ' ') ?? 'Operator'}`,
                e.currentTarget
              )
            }
            onBlur={hideRailTooltip}
            aria-label="Open operator profile"
            className="diorama-mono flex h-9 w-9 items-center justify-center rounded-full border border-diorama-rail-border bg-diorama-rail-surface text-xs font-extrabold uppercase tracking-wide text-diorama-surface hover:border-diorama-coral"
          >
            {(user?.username ?? 'OP').slice(0, 2)}
          </button>
          <button
            type="button"
            onClick={handleLogout}
            onMouseEnter={(e) => showRailTooltip('Sign out', e.currentTarget)}
            onMouseLeave={hideRailTooltip}
            onFocus={(e) => showRailTooltip('Sign out', e.currentTarget)}
            onBlur={hideRailTooltip}
            aria-label="Sign out"
            className="diorama-control flex h-9 w-9 items-center justify-center text-diorama-rail-muted hover:bg-diorama-danger/20 hover:text-diorama-danger-soft"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </aside>

      {/* Non-clipping floating tooltip pill for the slim Obsidian navigation rail */}
      {railTooltip && (
        <div
          role="tooltip"
          data-testid="rail-nav-tooltip"
          style={{ top: `${railTooltip.top}px` }}
          className="pointer-events-none fixed left-[80px] z-50 hidden -translate-y-1/2 items-center md:flex"
        >
          <span
            aria-hidden="true"
            className="-mr-1 h-2 w-2 rotate-45 border-b border-l border-diorama-rail-border bg-diorama-ink"
          />
          <span className="diorama-control whitespace-nowrap border border-diorama-rail-border bg-diorama-ink px-2.5 py-1.5 text-xs font-bold text-diorama-surface shadow-lg">
            {railTooltip.label}
          </span>
        </div>
      )}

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
      <div className="flex min-h-dvh flex-col md:pl-[72px]">
        <header className="sticky top-0 z-20 flex h-14 shrink-0 items-center justify-between gap-3 border-b border-diorama-border bg-diorama-surface/92 px-4 backdrop-blur-md lg:px-6">
          {/* Left: Mobile logo + Active Section Title + Command Trigger */}
          <div className="flex min-w-0 items-center gap-3">
            <FlowBrandMark className="h-7 w-7 md:hidden" />
            <div className="flex min-w-0 items-center gap-2">
              <span className="hidden text-xs font-extrabold tracking-tight text-diorama-muted sm:inline">
                FLOW
              </span>
              <span className="hidden text-diorama-border sm:inline">/</span>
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
