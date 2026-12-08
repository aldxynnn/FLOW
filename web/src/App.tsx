import { useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { getMe } from './api/auth';
import { ErrorBoundary } from './components/common/ErrorBoundary';
import { ToastStack } from './components/common/ToastStack';
import { AppShell } from './components/layout/AppShell';
import { AiDispatcherPalette } from './features/ai/AiDispatcherPalette';
import { AuditLogsPage } from './features/audit/AuditLogsPage';
import { LoginPage } from './features/auth/LoginPage';
import { DriverLivePage } from './features/bridge/DriverLivePage';
import { OverviewPage } from './features/overview/OverviewPage';
import { ProfilePage } from './features/profile/ProfilePage';
import { ReportsPage } from './features/reports/ReportsPage';
import { PublicTrackingPage } from './features/tracking/PublicTrackingPage';
import { TripsPage } from './features/trips/TripsPage';
import { UsersPage } from './features/users/UsersPage';
import { VehiclesPage } from './features/vehicles/VehiclesPage';
import { EngineeringXrayDrawer } from './features/xray/EngineeringXrayDrawer';
import { useOpsWebSocket } from './realtime/useOpsWebSocket';
import { useAuthStore } from './stores/authStore';
import { useOpsStore } from './stores/opsStore';

function extractPublicTrackingToken(pathname: string): string | null {
  const match = pathname.match(/^\/track\/([^/]+)\/?$/);
  const raw = match?.[1];
  return raw ? decodeURIComponent(raw) : null;
}

function extractDriverLiveToken(pathname: string): string | null {
  const match = pathname.match(/^\/driver-live\/([^/]+)\/?$/);
  const raw = match?.[1];
  return raw ? decodeURIComponent(raw) : null;
}

function AuthenticatedWorkspace() {
  const queryClient = useQueryClient();
  const activeView = useOpsStore((s) => s.activeView);
  const { reconnectNow } = useOpsWebSocket();

  const handleRefreshAll = () => {
    void queryClient.invalidateQueries();
  };

  return (
    <ErrorBoundary
      fallbackTitle="Operations console encountered an error"
      fallbackMessage="Reload the workspace to restore live telemetry and dispatch controls."
      onReset={handleRefreshAll}
    >
      <AppShell onRefreshAll={handleRefreshAll} onReconnectWs={reconnectNow}>
        <ErrorBoundary key={activeView} onReset={handleRefreshAll}>
          {activeView === 'overview' && <OverviewPage />}
          {activeView === 'trips' && <TripsPage />}
          {activeView === 'vehicles' && <VehiclesPage />}
          {activeView === 'reports' && <ReportsPage />}
          {activeView === 'audit' && <AuditLogsPage />}
          {activeView === 'users' && <UsersPage />}
          {activeView === 'profile' && <ProfilePage />}
        </ErrorBoundary>
      </AppShell>
      <AiDispatcherPalette />
      <EngineeringXrayDrawer />
    </ErrorBoundary>
  );
}

export function App() {
  const [publicTrackToken, setPublicTrackToken] = useState<string | null>(() =>
    extractPublicTrackingToken(window.location.pathname)
  );
  const [driverLiveToken, setDriverLiveToken] = useState<string | null>(() =>
    extractDriverLiveToken(window.location.pathname)
  );
  const accessToken = useAuthStore((s) => s.accessToken);
  const user = useAuthStore((s) => s.user);
  const setUser = useAuthStore((s) => s.setUser);
  const clearSession = useAuthStore((s) => s.clearSession);

  useEffect(() => {
    const onPopState = () => {
      setPublicTrackToken(extractPublicTrackingToken(window.location.pathname));
      setDriverLiveToken(extractDriverLiveToken(window.location.pathname));
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    if (publicTrackToken || driverLiveToken || !accessToken) return;
    let cancelled = false;
    getMe()
      .then((me) => {
        if (!cancelled) {
          setUser(me);
        }
      })
      .catch(() => {
        if (!cancelled) {
          clearSession();
        }
      });
    return () => {
      cancelled = true;
    };
  }, [publicTrackToken, driverLiveToken, accessToken, setUser, clearSession]);

  if (driverLiveToken) {
    return (
      <ErrorBoundary
        fallbackTitle="Driver Live Bridge encountered an error"
        fallbackMessage="Reload this page to reconnect live GPS and camera POD capture."
      >
        <DriverLivePage token={driverLiveToken} />
      </ErrorBoundary>
    );
  }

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
