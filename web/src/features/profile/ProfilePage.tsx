import { LogOut, ShieldCheck } from 'lucide-react';
import { logout } from '../../api/auth';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

export function ProfilePage() {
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
      clearSession();
      resetOpsState();
    }
  };

  return (
    <div className="diorama-card max-w-lg p-6">
      <div className="flex items-center gap-3.5">
        <div className="flex h-12 w-12 items-center justify-center rounded-full bg-diorama-apricot text-diorama-coral-ink">
          <ShieldCheck className="h-6 w-6" />
        </div>
        <div>
          <h1 className="text-lg font-extrabold text-diorama-ink">{user?.username}</h1>
          <p className="diorama-mono text-xs font-bold text-diorama-coral-ink">
            {user?.role}
          </p>
        </div>
      </div>

      <p className="diorama-tile mt-5 border border-diorama-divider bg-diorama-canvas p-3.5 text-xs text-diorama-ink-soft">
        Your session uses short-lived JWT access tokens with automatic refresh token rotation
        and WebSocket ticket exchange.
      </p>

      <div className="mt-6 flex flex-wrap gap-2.5">
        <button
          type="button"
          onClick={() => void handleLogout(false)}
          className="inline-flex items-center gap-1.5 rounded-full border border-diorama-border bg-diorama-surface px-4 py-2 text-xs font-bold text-diorama-ink hover:bg-diorama-canvas"
        >
          <LogOut className="h-3.5 w-3.5" />
          Sign out this device
        </button>

        <button
          type="button"
          onClick={() => void handleLogout(true)}
          className="inline-flex items-center gap-1.5 rounded-full bg-diorama-danger px-4 py-2 text-xs font-bold text-diorama-surface hover:opacity-90"
        >
          <LogOut className="h-3.5 w-3.5" />
          Sign out all devices
        </button>
      </div>
    </div>
  );
}
