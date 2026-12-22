import { useQueryClient } from '@tanstack/react-query';
import { Check, KeyRound, LogOut, ShieldCheck, X } from 'lucide-react';
import { logout } from '../../api/auth';
import {
  canCreateTrip,
  canManageGeofences,
  canManageUsers,
  canManageVehicles,
  canViewAuditLogs,
  canViewReports
} from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

export function ProfilePage() {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const refreshToken = useAuthStore((s) => s.refreshToken);
  const clearSession = useAuthStore((s) => s.clearSession);
  const resetOpsState = useOpsStore((s) => s.resetOpsState);

  const handleLogout = async (allDevices: boolean) => {
    try {
      await logout({
        refreshToken: refreshToken ?? undefined,
        allDevices
      });
    } catch {
      // Ignore error and clear local state
    } finally {
      queryClient.clear();
      clearSession();
      resetOpsState();
    }
  };

  const permissions = [
    { label: 'Create & dispatch trips', allowed: canCreateTrip(user?.role) },
    { label: 'Manage fleet vehicles & maintenance', allowed: canManageVehicles(user?.role) },
    { label: 'Create & edit warehouse geofences', allowed: canManageGeofences(user?.role) },
    { label: 'Export trip CSV reports', allowed: canViewReports(user?.role) },
    { label: 'View & verify activity audit log', allowed: canViewAuditLogs(user?.role) },
    { label: 'Manage user accounts & roles', allowed: canManageUsers(user?.role) }
  ];

  return (
    <div className="space-y-5">
      <div className="border-b border-diorama-border pb-4">
        <h1 className="text-2xl font-extrabold tracking-tight text-diorama-ink">
          Account &amp; Security
        </h1>
        <p className="mt-0.5 text-xs text-diorama-muted">
          Review your role permissions and manage your active authentication sessions.
        </p>
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        {/* Identity & Session Controls */}
        <section className="diorama-card flex flex-col justify-between p-6">
          <div>
            <div className="flex items-center gap-4">
              <div className="flex h-12 w-12 items-center justify-center rounded-full bg-diorama-ink text-sm font-extrabold uppercase tracking-wide text-diorama-surface">
                {(user?.username ?? 'OP').slice(0, 2)}
              </div>
              <div>
                <h2 className="text-lg font-extrabold text-diorama-ink">
                  {user?.username}
                </h2>
                <p className="diorama-mono text-xs font-bold text-diorama-coral-ink">
                  {user?.role?.replace('_', ' ')}
                </p>
              </div>
            </div>

            <div className="diorama-tile mt-5 space-y-2.5 border border-diorama-divider bg-diorama-canvas p-4 text-xs">
              <div className="flex items-center gap-2 font-bold text-diorama-ink">
                <KeyRound className="h-3.5 w-3.5 text-diorama-coral" />
                <span>Session Security</span>
              </div>
              <p className="leading-relaxed text-diorama-ink-soft">
                Your session refreshes automatically for security. Signing out all devices
                immediately ends active sessions across every browser and mobile device.
              </p>
            </div>
          </div>

          <div className="mt-6 flex flex-wrap gap-2.5 border-t border-diorama-divider pt-4">
            <button
              type="button"
              onClick={() => void handleLogout(false)}
              className="diorama-control inline-flex items-center gap-1.5 border border-diorama-border bg-diorama-surface px-4 py-2 text-xs font-bold text-diorama-ink hover:bg-diorama-canvas"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>Sign out this device</span>
            </button>

            <button
              type="button"
              onClick={() => void handleLogout(true)}
              className="diorama-control inline-flex items-center gap-1.5 bg-diorama-danger px-4 py-2 text-xs font-bold text-diorama-surface hover:opacity-90"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span>Sign out all devices</span>
            </button>
          </div>
        </section>

        {/* Role Capabilities */}
        <section className="diorama-card p-6">
          <div className="flex items-center gap-2.5">
            <div className="diorama-control flex h-9 w-9 items-center justify-center bg-diorama-canvas text-diorama-ink">
              <ShieldCheck className="h-4 w-4 text-diorama-coral" />
            </div>
            <div>
              <h2 className="text-base font-extrabold text-diorama-ink">
                Role Permissions
              </h2>
              <p className="text-xs text-diorama-muted">
                Permissions assigned to your account role
              </p>
            </div>
          </div>

          <ul className="mt-5 divide-y divide-diorama-divider border-t border-diorama-divider text-xs">
            {permissions.map((perm) => (
              <li
                key={perm.label}
                className="flex items-center justify-between gap-3 py-3"
              >
                <span className="font-medium text-diorama-ink-soft">{perm.label}</span>
                {perm.allowed ? (
                  <span className="inline-flex items-center gap-1 font-bold text-diorama-mint-ink">
                    <Check className="h-3.5 w-3.5" />
                    <span>Allowed</span>
                  </span>
                ) : (
                  <span className="inline-flex items-center gap-1 font-semibold text-diorama-muted">
                    <X className="h-3.5 w-3.5" />
                    <span>Restricted</span>
                  </span>
                )}
              </li>
            ))}
          </ul>
        </section>
      </div>
    </div>
  );
}
