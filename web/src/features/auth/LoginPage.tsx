import { type FormEvent, useState } from 'react';
import { ArrowRight, Eye, EyeOff, Loader2 } from 'lucide-react';
import { login } from '../../api/auth';
import { ApiClientError } from '../../api/client';
import { FlowBrandMark } from '../../components/diorama/CargoIllustrations';
import { IsometricCorridorStage } from '../../components/diorama/IsometricCorridorStage';
import { useAuthStore } from '../../stores/authStore';

export function LoginPage() {
  const setSession = useAuthStore((s) => s.setSession);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const isDemoMode = import.meta.env.VITE_DEMO_MODE === 'true';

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
        setError('Unable to reach the server. Please check your connection and try again.');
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
    <main className="min-h-dvh w-full bg-diorama-canvas lg:grid lg:grid-cols-12">
      {/* Left Interactive Spatial Showcase (7 cols desktop) */}
      <section className="relative flex flex-col justify-between border-b border-diorama-border bg-diorama-canvas px-6 py-6 text-diorama-ink lg:col-span-7 lg:border-b-0 lg:border-r lg:px-12 lg:py-10">
        <header className="flex items-center justify-between gap-3">
          <div className="diorama-pill inline-flex items-center gap-2.5 px-3.5 py-2">
            <FlowBrandMark className="h-7 w-7" />
            <div className="flex items-baseline gap-2">
              <span className="text-sm font-extrabold tracking-tight text-diorama-ink">
                FLOW
              </span>
              <span className="text-xs font-medium text-diorama-muted">
                Fleet Operations
              </span>
            </div>
          </div>

          <span className="diorama-mono hidden rounded-full border border-diorama-border bg-diorama-surface px-3 py-1 text-xs font-semibold text-diorama-ink-soft sm:inline-flex">
            Web + Android
          </span>
        </header>

        <div className="my-8 hidden max-w-2xl space-y-6 lg:block">
          <div>
            <h1 className="text-4xl font-extrabold leading-[1.08] tracking-tight text-diorama-ink xl:text-5xl">
              Spatial fleet dispatch, built for real roads.
            </h1>
            <p className="mt-3 max-w-xl text-sm leading-relaxed text-diorama-ink-soft">
              Pin exact warehouse coordinates, follow vehicles on a 3D or 2D live map, monitor
              PostGIS geofences, and verify proof of delivery in one place.
            </p>
          </div>

          <IsometricCorridorStage />
        </div>

        <footer className="hidden items-center justify-between border-t border-diorama-border pt-4 text-xs text-diorama-muted lg:flex">
          <span>Spring Boot · PostGIS · React · MapLibre 3D · Jetpack Compose</span>
          <span className="diorama-mono font-semibold text-diorama-ink-soft">v2.3.0</span>
        </footer>
      </section>

      {/* Right Authentication Panel (5 cols desktop) */}
      <section className="flex min-h-[calc(100dvh-84px)] flex-col justify-start bg-diorama-surface px-6 pb-10 pt-10 sm:px-12 lg:col-span-5 lg:min-h-dvh lg:justify-center lg:px-14 lg:py-10">
        <div className="mx-auto w-full max-w-[380px]">
          <div>
            <span className="diorama-mono text-xs font-bold uppercase tracking-wider text-diorama-coral-ink">
              Operations Console
            </span>
            <h2 className="mt-1 text-3xl font-extrabold tracking-tight text-diorama-ink">
              Sign in
            </h2>
            <p className="mt-1.5 text-sm text-diorama-muted">
              Enter your account credentials to open the live fleet workspace.
            </p>
          </div>

          <form onSubmit={handleSubmit} className="mt-7 space-y-4">
            <div>
              <label
                htmlFor="username"
                className="block text-xs font-bold uppercase tracking-wide text-diorama-ink-soft"
              >
                Username
              </label>
              <input
                id="username"
                name="username"
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                autoComplete="username"
                placeholder="Enter your username"
                required
                className="diorama-control mt-1.5 h-11 w-full border border-diorama-border bg-diorama-canvas px-3.5 text-sm text-diorama-ink placeholder:text-diorama-muted"
              />
            </div>

            <div>
              <label
                htmlFor="password"
                className="block text-xs font-bold uppercase tracking-wide text-diorama-ink-soft"
              >
                Password
              </label>
              <div className="relative mt-1.5">
                <input
                  id="password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete="current-password"
                  placeholder="Enter your password"
                  required
                  className="diorama-control h-11 w-full border border-diorama-border bg-diorama-canvas pl-3.5 pr-11 text-sm text-diorama-ink placeholder:text-diorama-muted"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute inset-y-0 right-0 flex items-center px-3 text-diorama-muted hover:text-diorama-ink"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" />
                  ) : (
                    <Eye className="h-4 w-4" />
                  )}
                </button>
              </div>
            </div>

            {error && (
              <div
                role="alert"
                className="diorama-tile border border-diorama-danger/30 bg-diorama-danger-soft px-3.5 py-2.5 text-xs font-semibold text-diorama-danger"
              >
                {error}
              </div>
            )}

            <button
              type="submit"
              disabled={submitting}
              className="diorama-dark-pill flex h-11 w-full items-center justify-center gap-2 px-5 text-sm font-bold hover:bg-diorama-ink-soft disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
              <span>{submitting ? 'Signing in...' : 'Sign in'}</span>
              {!submitting && <ArrowRight className="h-4 w-4 text-diorama-coral" />}
            </button>
          </form>

          {isDemoMode && (
            <div className="mt-8">
              <div className="flex items-center gap-3">
                <div className="h-px flex-1 bg-diorama-divider" />
                <span className="text-xs font-bold uppercase tracking-wide text-diorama-muted">
                  Demo accounts
                </span>
                <div className="h-px flex-1 bg-diorama-divider" />
              </div>

              <div className="mt-4 grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_dispatcher')}
                  className="diorama-tile flex flex-col items-start border border-diorama-border bg-diorama-canvas px-3.5 py-3 text-left hover:border-diorama-coral hover:bg-diorama-apricot disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-sm font-bold text-diorama-ink">Dispatcher</span>
                  <span className="mt-0.5 text-xs text-diorama-muted">
                    Trips &amp; live dispatch
                  </span>
                </button>

                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_admin')}
                  className="diorama-tile flex flex-col items-start border border-diorama-border bg-diorama-canvas px-3.5 py-3 text-left hover:border-diorama-coral hover:bg-diorama-apricot disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-sm font-bold text-diorama-ink">Admin</span>
                  <span className="mt-0.5 text-xs text-diorama-muted">
                    Full console access
                  </span>
                </button>
              </div>

              <p className="mt-4 text-center text-xs text-diorama-muted">
                First request may take ~30–60s while the free-tier server wakes from idle.
              </p>
            </div>
          )}
        </div>
      </section>
    </main>
  );
}
