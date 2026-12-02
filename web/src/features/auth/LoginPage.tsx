import { type FormEvent, useState } from 'react';
import { login } from '../../api/auth';
import { ApiClientError } from '../../api/client';
import { useAuthStore } from '../../stores/authStore';

export function LoginPage() {
  const setSession = useAuthStore((s) => s.setSession);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const response = await login({ username: username.trim(), password });
      setSession(response.accessToken, response.refreshToken, {
        username: response.username,
        role: response.role
      });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else {
        setError('Unable to sign in. Please check your credentials.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const fillDemoCredentials = (demoUsername: string) => {
    setUsername(demoUsername);
    setPassword('FlowDemo!2026');
    setError(null);
  };

  return (
    <main className="flex min-h-screen items-center justify-center bg-flow-bg p-4">
      <div className="grid w-full max-w-4xl overflow-hidden rounded-3xl border border-flow-border bg-white shadow-xl md:grid-cols-2">
        <section className="flex flex-col justify-between bg-flow-ink p-8 text-white">
          <div className="flex items-center gap-3">
            <img
              src="/assets/flow_logo.png"
              alt="FLOW"
              className="h-10 w-10 rounded-xl bg-white/10 p-1 object-contain"
            />
            <div>
              <div className="text-base font-bold tracking-wider">FLOW</div>
              <div className="text-xs text-emerald-200/80">Fleet &amp; Operations</div>
            </div>
          </div>

          <div className="my-10 space-y-3">
            <span className="inline-block rounded-full bg-white/10 px-3 py-1 text-[11px] font-semibold tracking-wider text-emerald-200">
              OPERATIONS WORKSPACE
            </span>
            <h1 className="text-3xl font-bold leading-tight">
              Keep the fleet moving.
            </h1>
            <p className="text-sm text-emerald-100/80">
              Plan trips, monitor live GPS execution, inspect proof of delivery, and manage vehicle maintenance from one focused console.
            </p>
          </div>

          <div className="space-y-2 text-xs text-emerald-100/75">
            <div>01 • Real-time WebSocket dispatch &amp; stale GPS detection</div>
            <div>02 • Route playback &amp; verified Proof of Delivery</div>
            <div>03 • Role-based operational control &amp; audit trail</div>
          </div>
        </section>

        <section className="flex flex-col justify-center p-8">
          <span className="text-xs font-bold tracking-wider text-flow-green">
            SECURE SIGN IN
          </span>
          <h2 className="mt-1 text-2xl font-bold text-flow-ink">Welcome back</h2>
          <p className="mt-1 text-sm text-flow-muted">
            Use your FLOW account to access the operational console.
          </p>

          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <label className="block text-xs font-semibold text-flow-ink-soft">
                Username
                <input
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  autoComplete="username"
                  required
                  className="mt-1.5 w-full rounded-xl border border-flow-border bg-flow-surface px-3.5 py-2.5 text-sm text-flow-ink focus:border-flow-green focus:outline-none"
                />
              </label>
            </div>

            <div>
              <label className="block text-xs font-semibold text-flow-ink-soft">
                Password
                <input
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete="current-password"
                  required
                  className="mt-1.5 w-full rounded-xl border border-flow-border bg-flow-surface px-3.5 py-2.5 text-sm text-flow-ink focus:border-flow-green focus:outline-none"
                />
              </label>
            </div>

            {error && (
              <div className="rounded-xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs font-medium text-red-800">
                {error}
              </div>
            )}

            <button
              type="submit"
              disabled={submitting}
              className="w-full rounded-xl bg-flow-green px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-flow-green-dark disabled:opacity-60"
            >
              {submitting ? 'Signing in...' : 'Sign in'}
            </button>
          </form>

          <div className="mt-6 rounded-2xl border border-flow-border bg-flow-surface/60 p-4">
            <div className="text-[11px] font-bold uppercase tracking-wider text-flow-ink-soft">
              Quick Demo Login
            </div>
            <div className="mt-2.5 grid grid-cols-2 gap-2.5">
              <button
                type="button"
                disabled={submitting}
                onClick={() => fillDemoCredentials('demo_dispatcher')}
                className="rounded-xl border border-flow-border bg-white px-3 py-2 text-xs font-semibold text-flow-ink transition hover:border-flow-green hover:text-flow-green disabled:opacity-60"
              >
                Demo Dispatcher
              </button>
              <button
                type="button"
                disabled={submitting}
                onClick={() => fillDemoCredentials('demo_admin')}
                className="rounded-xl border border-flow-border bg-white px-3 py-2 text-xs font-semibold text-flow-ink transition hover:border-flow-green hover:text-flow-green disabled:opacity-60"
              >
                Demo Admin
              </button>
            </div>
            <p className="mt-2.5 text-[11px] leading-relaxed text-flow-muted">
              Free-tier server may take ~30–60s to wake up from idle on first sign-in.
            </p>
          </div>
        </section>
      </div>
    </main>
  );
}
