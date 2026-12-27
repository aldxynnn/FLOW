import { useLayoutEffect } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ErrorBoundary } from './components/common/ErrorBoundary';
import { AppShell } from './components/layout/AppShell';
import { AuditLogsPage } from './features/audit/AuditLogsPage';
import { OverviewPage } from './features/overview/OverviewPage';
import { ProfilePage } from './features/profile/ProfilePage';
import { ReportsPage } from './features/reports/ReportsPage';
import { TripsPage } from './features/trips/TripsPage';
import { UsersPage } from './features/users/UsersPage';
import { VehiclesPage } from './features/vehicles/VehiclesPage';
import { useOpsWebSocket } from './realtime/useOpsWebSocket';
import { useOpsStore } from './stores/opsStore';

export default function AuthenticatedWorkspace() {
  const queryClient = useQueryClient();
  const activeView = useOpsStore((s) => s.activeView);
  const { reconnectNow } = useOpsWebSocket();

  useLayoutEffect(() => {
    window.scrollTo({ top: 0, behavior: 'instant' });
  }, [activeView]);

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
    </ErrorBoundary>
  );
}
