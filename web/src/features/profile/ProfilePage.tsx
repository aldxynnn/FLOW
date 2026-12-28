import { demoMode } from '../../demo/mode';
import { LogOut, ShieldCheck, ArrowRight } from 'lucide-react';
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
    <section className="profile-layout">
      <div className="profile-pass">
        <p className="waybill-stripe">Flow · {user?.role.replace('_', ' ')}</p>
        <h2>{user?.username}</h2>
        <p>{demoMode ? 'Sample workspace' : 'Fleet workspace'}</p>
      </div>
      <div className="rounded-2xl border border-flow-border bg-white p-6">
        <h2 className="flex items-center gap-2">
          <ShieldCheck size={19} />
          {demoMode ? 'Dispatcher demo' : 'Signed in on this device'}
        </h2>
        <p className="mt-3 text-sm leading-relaxed text-flow-muted">
          {demoMode
            ? 'This workspace uses sample trips. Your changes stay in this tab and reset when you reload.'
            : 'If you share this device, sign out when your shift ends. You can also sign out on every device linked to this account.'}
        </p>
        {demoMode ? (
          <a className="signal-button mt-6" href="/login">
            Sign in to FLOW <ArrowRight size={16} />
          </a>
        ) : (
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
        )}
      </div>
    </section>
  );
}
