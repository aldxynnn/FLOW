import { demoMode } from '../../demo/mode';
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

  if (demoMode) {
    return (
      <section className="max-w-xl rounded-2xl border border-flow-border bg-white p-7">
        <h2 className="text-xl font-bold">Dispatcher demo</h2>
        <p className="my-4 text-sm text-flow-muted">This workspace uses sample trips. Changes stay in this tab and reset when you reload.</p>
        <a className="signal-button" href="/login">Sign in to FLOW</a>
      </section>
    );
  }
  return (
    <div className="max-w-lg rounded-2xl border border-flow-border bg-white p-6 shadow-xs">
      <div className="flex items-center gap-3">
        <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-flow-green-soft text-flow-green-dark">
          <ShieldCheck className="h-6 w-6" />
        </div>
        <div>
          <h2 className="text-base font-bold text-flow-ink">{user?.username}</h2>
          <p className="text-xs font-semibold text-flow-green">{user?.role}</p>
        </div>
      </div>

      <p className="mt-4 text-xs text-flow-muted">
        Your session uses short-lived JWT access tokens with automatic refresh token rotation.
      </p>

      <div className="mt-6 flex flex-wrap gap-2.5">
        <button
          type="button"
          onClick={() => void handleLogout(false)}
          className="inline-flex items-center gap-1.5 rounded-xl border border-flow-border bg-white px-4 py-2 text-xs font-semibold text-flow-ink hover:bg-flow-surface"
        >
          <LogOut className="h-3.5 w-3.5" />
          Sign out this device
        </button>

        <button
          type="button"
          onClick={() => void handleLogout(true)}
          className="inline-flex items-center gap-1.5 rounded-xl bg-red-600 px-4 py-2 text-xs font-semibold text-white hover:bg-red-700"
        >
          <LogOut className="h-3.5 w-3.5" />
          Sign out all devices
        </button>
      </div>
    </div>
  );
}
