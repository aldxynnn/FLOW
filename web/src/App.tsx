import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { getMe } from './api/auth';
import { ApiClientError } from './api/client';
import { listDrivers } from './api/drivers';
import { listVehicles } from './api/vehicles';
import { ErrorBoundary } from './components/common/ErrorBoundary';
import { ToastStack } from './components/common/ToastStack';
import { AppShell } from './components/layout/AppShell';
import { AuditLogsPage } from './features/audit/AuditLogsPage';
import { LoginPage } from './features/auth/LoginPage';
import { OverviewPage } from './features/overview/OverviewPage';
import { ProfilePage } from './features/profile/ProfilePage';
import { ReportsPage } from './features/reports/ReportsPage';
import { PublicTrackingPage } from './features/tracking/PublicTrackingPage';
import { CreateTripModal } from './features/trips/CreateTripModal';
import { TripsPage } from './features/trips/TripsPage';
import { UsersPage } from './features/users/UsersPage';
import { VehiclesPage } from './features/vehicles/VehiclesPage';
import { canCreateTrip } from './lib/rbac';
import { useOpsWebSocket } from './realtime/useOpsWebSocket';
import { useAuthStore } from './stores/authStore';
import { useOpsStore } from './stores/opsStore';

function extractPublicTrackingToken(pathname: string): string | null {
  const match = pathname.match(/^\/track\/([^/]+)\/?$/);
  const raw = match?.[1];
  return raw ? decodeURIComponent(raw) : null;
}

function AuthenticatedWorkspace() {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const activeView = useOpsStore((s) => s.activeView);
  const geofences = useOpsStore((s) => s.geofences);
  const { reconnectNow } = useOpsWebSocket();
  const [quickDispatchOpen, setQuickDispatchOpen] = useState(false);

  const canQuickDispatch = canCreateTrip(user?.role);

  const vehiclesQuery = useQuery({
    queryKey: ['vehicles'],
    queryFn: listVehicles,
    enabled: quickDispatchOpen && canQuickDispatch
  });

  const driversQuery = useQuery({
    queryKey: ['drivers'],
    queryFn: listDrivers,
    enabled: quickDispatchOpen && canQuickDispatch
  });

  const handleRefreshAll = () => {
    void queryClient.invalidateQueries();
  };

  return (
    <ErrorBoundary
      fallbackTitle="Operations console encountered an error"
      fallbackMessage="Reload the workspace to restore live telemetry and dispatch controls."
      onReset={handleRefreshAll}
    >
      <AppShell
        onRefreshAll={handleRefreshAll}
        onReconnectWs={reconnectNow}
        onOpenQuickDispatch={
          canQuickDispatch ? () => setQuickDispatchOpen(true) : undefined
        }
      >
        <ErrorBoundary key={activeView} onReset={handleRefreshAll}>
          {activeView === 'overview' && (
            <OverviewPage
              onOpenQuickDispatch={
                canQuickDispatch ? () => setQuickDispatchOpen(true) : undefined
              }
            />
          )}
          {activeView === 'trips' && <TripsPage />}
          {activeView === 'vehicles' && <VehiclesPage />}
          {activeView === 'reports' && <ReportsPage />}
          {activeView === 'audit' && <AuditLogsPage />}
          {activeView === 'users' && <UsersPage />}
          {activeView === 'profile' && <ProfilePage />}
        </ErrorBoundary>
      </AppShell>

      {canQuickDispatch && (
        <CreateTripModal
          open={quickDispatchOpen}
          onClose={() => setQuickDispatchOpen(false)}
          vehicles={vehiclesQuery.data ?? []}
          drivers={driversQuery.data ?? []}
          geofences={geofences}
        />
      )}
    </ErrorBoundary>
  );
}

export function App() {
  const [publicTrackToken, setPublicTrackToken] = useState<string | null>(() =>
    extractPublicTrackingToken(window.location.pathname)
  );
  const accessToken = useAuthStore((s) => s.accessToken);
  const user = useAuthStore((s) => s.user);
  const setUser = useAuthStore((s) => s.setUser);
  const clearSession = useAuthStore((s) => s.clearSession);

  const queryClient = useQueryClient();
  const prevAccessTokenRef = useRef<string | null>(accessToken);

  useEffect(() => {
    if (prevAccessTokenRef.current && !accessToken) {
      queryClient.clear();
    }
    prevAccessTokenRef.current = accessToken;
  }, [accessToken, queryClient]);

  useEffect(() => {
    const onPopState = () => {
      setPublicTrackToken(extractPublicTrackingToken(window.location.pathname));
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    if (publicTrackToken || !accessToken) return;
    let cancelled = false;
    getMe()
      .then((me) => {
        if (!cancelled) {
          setUser(me);
        }
      })
      .catch((err) => {
        if (
          !cancelled &&
          err instanceof ApiClientError &&
          (err.status === 401 || err.status === 403)
        ) {
          clearSession();
        }
      });
    return () => {
      cancelled = true;
    };
  }, [publicTrackToken, accessToken, setUser, clearSession]);

  if (publicTrackToken) {
    return (
      <ErrorBoundary
        fallbackTitle="Customer tracking view encountered an error"
        fallbackMessage="Reload this page to retry loading live shipment tracking."
      >
        <PublicTrackingPage token={publicTrackToken} />
      </ErrorBoundary>
    );
  }

  return (
    <>
      {accessToken && user ? <AuthenticatedWorkspace /> : <LoginPage />}
      <ToastStack />
    </>
  );
}

export default App;
