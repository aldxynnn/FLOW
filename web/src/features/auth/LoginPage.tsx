import { type FormEvent, useState } from 'react';
import { Eye, EyeOff, Loader2 } from 'lucide-react';
import { login } from '../../api/auth';
import { ApiClientError } from '../../api/client';
import {
  FlowBrandMark,
  IsometricPortCrane,
  IsometricTruck,
  IsometricWarehouseHub
} from '../../components/diorama/CargoIllustrations';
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
    <main className="min-h-dvh w-full bg-diorama-canvas lg:grid lg:grid-cols-12">
      {/* Left Cargo Diorama Stage (7 cols desktop) */}
      <section className="relative flex flex-col justify-between overflow-hidden border-b border-diorama-border bg-diorama-apricot px-6 py-6 text-diorama-ink lg:col-span-7 lg:border-b-0 lg:border-r lg:px-14 lg:py-12">
        {/* Subtle architectural diorama grid lines */}
        <svg
          aria-hidden="true"
          viewBox="0 0 960 900"
          preserveAspectRatio="xMidYMid slice"
          className="pointer-events-none absolute inset-0 hidden h-full w-full lg:block"
        >
          <g stroke="var(--color-diorama-coral)" strokeOpacity="0.09" strokeWidth="1">
            <line x1="160" y1="0" x2="160" y2="900" />
            <line x1="320" y1="0" x2="320" y2="900" />
            <line x1="480" y1="0" x2="480" y2="900" />
            <line x1="640" y1="0" x2="640" y2="900" />
            <line x1="800" y1="0" x2="800" y2="900" />
            <line x1="0" y1="180" x2="960" y2="180" />
            <line x1="0" y1="360" x2="960" y2="360" />
            <line x1="0" y1="540" x2="960" y2="540" />
            <line x1="0" y1="720" x2="960" y2="720" />
          </g>
          <path
            d="M 110 590 C 260 470, 460 450, 790 270"
            fill="none"
            stroke="var(--color-diorama-coral)"
            strokeOpacity="0.28"
            strokeWidth="3"
            strokeDasharray="6 6"
          />
          <path
            d="M 110 590 C 260 470, 410 455, 560 390"
            fill="none"
            stroke="var(--color-diorama-coral)"
            strokeOpacity="0.85"
            strokeWidth="4"
            strokeLinecap="round"
          />
        </svg>

        {/* Top Brand Pill */}
        <header className="relative z-10 flex items-center justify-between gap-3">
          <div className="diorama-pill inline-flex items-center gap-2.5 px-3.5 py-1.5">
            <FlowBrandMark className="h-8 w-8 text-sm" />
            <div className="flex items-baseline gap-2">
              <span className="text-sm font-extrabold tracking-tight text-diorama-ink">
                FLOW
              </span>
              <span className="text-xs font-medium text-diorama-muted">
                Cargo Diorama v3.0
              </span>
            </div>
          </div>
          <span className="diorama-mono hidden rounded-full bg-diorama-surface px-3 py-1 text-xs font-semibold text-diorama-ink-soft sm:inline-flex">
            -6.2475° S · 106.8768° E
          </span>
        </header>

        {/* Interactive Diorama Preview Card on Desktop */}
        <div className="relative z-10 my-10 hidden lg:block">
          <div className="diorama-float relative max-w-xl p-6">
            <div className="pointer-events-none absolute -top-10 right-6">
              <IsometricTruck className="h-20 w-32" variant="truck" />
            </div>

            <div className="diorama-mono inline-flex items-center gap-2 rounded-full bg-diorama-apricot px-3 py-1 text-xs font-bold text-diorama-coral-ink">
              <span className="h-2 w-2 rounded-full bg-diorama-mint" />
              CORRIDOR LIVE · JKT–CKR
            </div>

            <h1 className="mt-4 max-w-md text-4xl font-extrabold leading-tight tracking-tight text-diorama-ink">
              Fleet operations, in real time.
            </h1>
            <p className="mt-3 max-w-md text-sm leading-relaxed text-diorama-ink-soft">
              Monitor live 3D freight corridors, audit SHA-256 dispatch trails, and verify
              proof of delivery from a single tactile console.
            </p>

            {/* Mini Living Corridor Strip */}
            <div className="diorama-tile mt-6 flex items-center gap-3 border border-diorama-border bg-diorama-canvas px-4 py-3">
              <IsometricPortCrane className="h-8 w-8 shrink-0" />
              <div className="min-w-0">
                <div className="text-xs font-bold text-diorama-ink">Tanjung Priok</div>
                <div className="diorama-mono text-xs text-diorama-muted">Departed</div>
              </div>
              <div className="h-1.5 flex-1 overflow-hidden rounded-full bg-diorama-border">
                <div className="h-full w-2/3 rounded-full bg-diorama-coral" />
              </div>
              <div className="min-w-0 text-right">
                <div className="text-xs font-bold text-diorama-ink">Cikarang Hub</div>
                <div className="diorama-mono text-xs font-bold text-diorama-coral-ink">
                  ETA 25m
                </div>
              </div>
              <IsometricWarehouseHub className="h-8 w-8 shrink-0" />
            </div>
          </div>
        </div>

        <footer className="diorama-mono relative z-10 hidden flex-wrap items-center gap-x-5 gap-y-2 border-t border-diorama-border pt-5 text-xs text-diorama-ink-soft lg:flex">
          <span>3D MapLibre Corridor</span>
          <span aria-hidden="true">·</span>
          <span>PostGIS Geofences</span>
          <span aria-hidden="true">·</span>
          <span>Offline-First Android FIFO</span>
        </footer>
      </section>

      {/* Right Authentication Panel (5 cols desktop, Ceramic White) */}
      <section className="flex min-h-[calc(100dvh-84px)] flex-col justify-center bg-diorama-surface px-6 py-10 sm:px-12 lg:col-span-5 lg:min-h-dvh lg:px-16">
        <div className="mx-auto w-full max-w-[380px]">
          <div>
            <h2 className="text-2xl font-extrabold tracking-tight text-diorama-ink">
              Sign in
            </h2>
            <p className="mt-2 text-sm text-diorama-muted">
              Enter your organization credentials to access the dispatch console.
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
              className="diorama-dark-pill flex h-12 w-full items-center justify-center gap-2 px-5 text-sm font-bold hover:bg-diorama-ink-soft disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
              <span>{submitting ? 'Signing in...' : 'Sign in'}</span>
            </button>
          </form>

          {isDemoMode && (
            <div className="mt-8">
              <div className="flex items-center gap-3">
                <div className="h-px flex-1 bg-diorama-divider" />
                <span className="text-xs font-bold uppercase tracking-wide text-diorama-muted">
                  Demo access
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
                  <span className="text-sm font-bold text-diorama-ink">
                    Dispatcher
                  </span>
                  <span className="mt-0.5 text-xs text-diorama-muted">
                    Trips &amp; dispatch
                  </span>
                </button>

                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_admin')}
                  className="diorama-tile flex flex-col items-start border border-diorama-border bg-diorama-canvas px-3.5 py-3 text-left hover:border-diorama-coral hover:bg-diorama-apricot disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-sm font-bold text-diorama-ink">
                    Admin
                  </span>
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
