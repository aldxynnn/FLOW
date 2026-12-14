import { type FormEvent, useState } from 'react';
import { Eye, EyeOff, Loader2 } from 'lucide-react';
import { login } from '../../api/auth';
import { ApiClientError } from '../../api/client';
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
    <main className="min-h-screen w-full bg-white lg:grid lg:grid-cols-12">
      {/* Left Brand & Telemetry Panel (7 cols desktop, compact header on mobile) */}
      <section className="relative flex flex-col justify-between overflow-hidden border-b border-[#E2E8F0] bg-[#EEF3F0] px-6 py-4 text-[#0F172A] lg:col-span-7 lg:border-b-0 lg:border-r lg:border-[#E2E8F0] lg:px-14 lg:py-12">
        {/* Minimalist vector coordinate grid, contour lines & route waypoints */}
        <svg
          aria-hidden="true"
          viewBox="0 0 960 900"
          preserveAspectRatio="xMidYMid slice"
          className="pointer-events-none absolute inset-0 hidden h-full w-full lg:block"
        >
          {/* Coordinate grid hairlines */}
          <g stroke="#0B7A55" strokeOpacity="0.08" strokeWidth="1">
            <line x1="160" y1="0" x2="160" y2="900" />
            <line x1="320" y1="0" x2="320" y2="900" />
            <line x1="480" y1="0" x2="480" y2="900" />
            <line x1="640" y1="0" x2="640" y2="900" />
            <line x1="800" y1="0" x2="800" y2="900" />
            <line x1="0" y1="150" x2="960" y2="150" />
            <line x1="0" y1="300" x2="960" y2="300" />
            <line x1="0" y1="450" x2="960" y2="450" />
            <line x1="0" y1="600" x2="960" y2="600" />
            <line x1="0" y1="750" x2="960" y2="750" />
          </g>

          {/* Subtle topographic contour lines */}
          <g fill="none" stroke="#0B7A55" strokeOpacity="0.14" strokeWidth="1">
            <path d="M -40 260 C 120 220, 260 310, 440 245 C 620 180, 760 215, 990 140" />
            <path d="M -40 340 C 150 295, 290 390, 480 320 C 660 255, 790 290, 990 225" />
            <path d="M -40 430 C 180 385, 340 475, 530 400 C 710 330, 825 370, 990 315" />
            <path d="M 110 920 C 210 740, 390 660, 580 615 C 745 575, 860 510, 990 420" />
          </g>

          {/* Precision telemetry corridor route */}
          <path
            d="M 148 530 L 320 432 L 528 362 L 736 228"
            fill="none"
            stroke="#0B7A55"
            strokeOpacity="0.15"
            strokeWidth="1.5"
            strokeDasharray="4 4"
          />
          <path
            d="M 148 530 L 320 432 L 528 362"
            fill="none"
            stroke="#0B7A55"
            strokeOpacity="0.22"
            strokeWidth="1.5"
          />

          {/* Three crisp waypoint markers */}
          <g>
            <circle cx="148" cy="530" r="8" fill="none" stroke="#0B7A55" strokeOpacity="0.24" strokeWidth="1" />
            <circle cx="148" cy="530" r="2.75" fill="#0B7A55" fillOpacity="0.45" />

            <circle cx="528" cy="362" r="9" fill="none" stroke="#0B7A55" strokeOpacity="0.32" strokeWidth="1" />
            <circle cx="528" cy="362" r="3" fill="#0B7A55" fillOpacity="0.65" />

            <circle cx="736" cy="228" r="8" fill="none" stroke="#0B7A55" strokeOpacity="0.22" strokeWidth="1" />
            <circle cx="736" cy="228" r="2.5" fill="#0B7A55" fillOpacity="0.4" />
          </g>

          {/* Subtle coordinate reference labels */}
          <g fill="#0B7A55" fillOpacity="0.32" fontFamily="ui-monospace, SFMono-Regular, Menlo, monospace" fontSize="10">
            <text x="544" y="356">-6.1754° S, 106.8272° E</text>
            <text x="752" y="222">-6.9175° S, 107.6191° E</text>
          </g>
        </svg>

        {/* Top Brand Wordmark */}
        <header className="relative z-10 flex items-center gap-3">
          <img
            src="/assets/flow_logo.png"
            alt="FLOW"
            className="h-8 w-8 object-contain lg:h-9 lg:w-9"
          />
          <div className="flex items-baseline gap-2.5">
            <span className="text-[15px] font-semibold tracking-[0.12em] text-[#0F172A]">
              FLOW
            </span>
            <span className="text-xs font-normal text-[#475569]">
              Fleet Operations
            </span>
          </div>
        </header>

        {/* Editorial Headline & Architecture Bar (Desktop) */}
        <div className="relative z-10 hidden lg:block">
          <div className="max-w-lg pb-12">
            <h1 className="text-4xl font-semibold leading-[1.1] tracking-[-0.03em] text-[#0F172A] xl:text-[44px]">
              Fleet operations, in real time.
            </h1>
            <p className="mt-4 max-w-md text-[15px] leading-relaxed text-[#475569]">
              Dispatch vehicles, track live GPS telemetry, and verify proof of delivery from a single operational console.
            </p>
          </div>

          <footer className="flex flex-wrap items-center gap-x-6 gap-y-2 border-t border-[#E2E8F0] pt-6 font-mono text-xs tracking-tight text-[#475569]">
            <span>WebSocket Telemetry</span>
            <span aria-hidden="true" className="text-slate-400">
              ·
            </span>
            <span>Role-Based Access</span>
            <span aria-hidden="true" className="text-slate-400">
              ·
            </span>
            <span>Offline-First Android</span>
          </footer>
        </div>
      </section>

      {/* Right Authentication Panel (5 cols desktop, pure white, spacious) */}
      <section className="flex min-h-[calc(100vh-64px)] flex-col justify-center bg-white px-6 py-12 sm:px-12 lg:col-span-5 lg:min-h-screen lg:px-16">
        <div className="mx-auto w-full max-w-[380px]">
          <div>
            <h2 className="text-2xl font-semibold tracking-[-0.02em] text-slate-950">
              Sign in
            </h2>
            <p className="mt-2 text-sm text-slate-500">
              Enter your organization credentials to access the console.
            </p>
          </div>

          <form onSubmit={handleSubmit} className="mt-8 space-y-5">
            <div>
              <label
                htmlFor="username"
                className="block text-[13px] font-medium text-slate-700"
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
                className="mt-1.5 h-11 w-full rounded-lg border border-slate-200 bg-white px-3.5 text-sm text-slate-950 placeholder:text-slate-400 transition-colors focus:border-[#0B7A55] focus:outline-none focus:ring-2 focus:ring-[#0B7A55]/20"
              />
            </div>

            <div>
              <label
                htmlFor="password"
                className="block text-[13px] font-medium text-slate-700"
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
                  className="h-11 w-full rounded-lg border border-slate-200 bg-white pl-3.5 pr-10 text-sm text-slate-950 placeholder:text-slate-400 transition-colors focus:border-[#0B7A55] focus:outline-none focus:ring-2 focus:ring-[#0B7A55]/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute inset-y-0 right-0 flex items-center px-3 text-slate-400 transition-colors hover:text-slate-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#0B7A55]/30"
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
                className="rounded-lg border border-red-200 bg-red-50/80 px-3.5 py-2.5 text-xs font-medium text-red-700"
              >
                {error}
              </div>
            )}

            <button
              type="submit"
              disabled={submitting}
              className="flex h-11 w-full items-center justify-center gap-2 rounded-lg bg-[#0B7A55] px-4 text-sm font-medium text-white transition-colors hover:bg-[#096345] focus:outline-none focus:ring-2 focus:ring-[#0B7A55]/30 focus:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
              <span>{submitting ? 'Signing in...' : 'Sign in'}</span>
            </button>
          </form>

          {isDemoMode && (
            <div className="mt-8">
              <div className="flex items-center gap-3">
                <div className="h-px flex-1 bg-slate-200" />
                <span className="text-xs font-medium text-slate-400">
                  Demo access
                </span>
                <div className="h-px flex-1 bg-slate-200" />
              </div>

              <div className="mt-4 grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_dispatcher')}
                  className="flex flex-col items-start rounded-lg border border-slate-200 bg-white px-3.5 py-2.5 text-left transition-colors hover:border-slate-300 hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-[#0B7A55]/20 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-[13px] font-medium text-slate-900">
                    Dispatcher
                  </span>
                  <span className="mt-0.5 text-[11px] text-slate-400">
                    Trips &amp; dispatch
                  </span>
                </button>

                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_admin')}
                  className="flex flex-col items-start rounded-lg border border-slate-200 bg-white px-3.5 py-2.5 text-left transition-colors hover:border-slate-300 hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-[#0B7A55]/20 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-[13px] font-medium text-slate-900">
                    Admin
                  </span>
                  <span className="mt-0.5 text-[11px] text-slate-400">
                    Full console access
                  </span>
                </button>
              </div>

              <p className="mt-4 text-center text-xs text-slate-400">
                First request may take ~30–60s while the free-tier server wakes from idle.
              </p>
            </div>
          )}
        </div>
      </section>
    </main>
  );
}
