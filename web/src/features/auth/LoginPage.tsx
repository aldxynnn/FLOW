import { ThemeToggle } from '../../components/common/ThemeToggle';
import { ArrowLeft, ArrowRight } from 'lucide-react';
import { Wordmark } from '../../components/common/Wordmark';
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

  const demoPassword = import.meta.env.VITE_DEMO_PASSWORD ?? '';
  const isDemoMode = import.meta.env.VITE_DEMO_MODE === 'true' && Boolean(demoPassword.trim());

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
    setPassword(demoPassword);
    setError(null);
  };

  return (
    <main className="grid min-h-dvh grid-rows-[clamp(150px,27svh,310px)_1fr] bg-white lg:grid-rows-1 lg:grid-cols-[1.16fr_1fr]">
      <section className="relative flex flex-col justify-between bg-[#191b1e] bg-[url('/assets/flow-hub.webp')] bg-cover bg-center p-6 text-white lg:p-[4vw]">
        <div className="absolute inset-0 bg-linear-to-t from-[#131519] via-[#161719]/5 to-[#131519]/70" />
        <a className="relative w-fit" href="/" aria-label="FLOW home">
          <Wordmark />
        </a>
        <div className="relative hidden lg:block">
          <p className="mb-4 font-mono text-xs tracking-[.14em] text-[var(--freight)] uppercase">
            Operations console
          </p>
          <p className="text-5xl font-extrabold tracking-[-.05em] xl:text-6xl">
            Freight in motion.
          </p>
        </div>
      </section>
      <section className="my-auto px-6 py-8 sm:px-12 lg:py-14">
        <div className="mx-auto w-full max-w-[390px]">
          <div className="mb-7 flex items-center justify-between gap-3">
            <a
              className=" inline-flex items-center gap-2 text-xs font-bold text-flow-muted hover:text-flow-accent"
              href="/"
            >
              <ArrowLeft size={15} /> Back to FLOW
            </a>
            <ThemeToggle />
          </div>
          <h1 className="text-4xl font-extrabold tracking-[-.05em] text-flow-ink">Sign in</h1>
          <p className="mt-2 text-sm text-flow-muted">Sign in with your fleet account.</p>

          <form onSubmit={handleSubmit} className="mt-8 space-y-5">
            <div>
              <label
                htmlFor="username"
                className="block text-[13px] font-medium text-flow-ink-soft"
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
                className="mt-1.5 h-11 w-full rounded-lg border border-flow-border bg-white px-3.5 text-sm text-flow-ink placeholder:text-flow-muted transition-colors focus:border-[#bd410c] focus:outline-none focus:ring-2 focus:ring-[#bd410c]/20"
              />
            </div>

            <div>
              <label
                htmlFor="password"
                className="block text-[13px] font-medium text-flow-ink-soft"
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
                  className="h-11 w-full rounded-lg border border-flow-border bg-white pl-3.5 pr-10 text-sm text-flow-ink placeholder:text-flow-muted transition-colors focus:border-[#bd410c] focus:outline-none focus:ring-2 focus:ring-[#bd410c]/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute inset-y-0 right-0 flex items-center px-3 text-flow-muted transition-colors hover:text-slate-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-[#bd410c]/30"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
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
              className="login-submit flex h-11 w-full items-center justify-center gap-2 rounded-lg bg-[#191b1e] px-4 text-sm font-bold text-white transition-colors hover:bg-[#383b3e] focus:outline-none focus:ring-2 focus:ring-[#bd410c]/30 focus:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
              <span>{submitting ? 'Signing in...' : 'Sign in'}</span>
            </button>
          </form>
          <a
            className="mt-5 flex w-full items-center justify-center gap-2 text-sm font-bold text-flow-accent"
            href="/demo"
          >
            Try the demo without an account <ArrowRight size={16} />
          </a>

          {isDemoMode && (
            <div className="mt-8">
              <div className="flex items-center gap-3">
                <div className="h-px flex-1 bg-slate-200" />
                <span className="text-xs font-medium text-flow-muted">Demo access</span>
                <div className="h-px flex-1 bg-slate-200" />
              </div>

              <div className="mt-4 grid grid-cols-2 gap-3">
                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_dispatcher')}
                  className="flex flex-col items-start rounded-lg border border-flow-border bg-white px-3.5 py-2.5 text-left transition-colors hover:border-slate-300 hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-[#bd410c]/20 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-[13px] font-medium text-slate-900">Dispatcher</span>
                  <span className="mt-0.5 text-[11px] text-flow-muted">Trips &amp; dispatch</span>
                </button>

                <button
                  type="button"
                  disabled={submitting}
                  onClick={() => fillDemoCredentials('demo_admin')}
                  className="flex flex-col items-start rounded-lg border border-flow-border bg-white px-3.5 py-2.5 text-left transition-colors hover:border-slate-300 hover:bg-slate-50 focus:outline-none focus:ring-2 focus:ring-[#bd410c]/20 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  <span className="text-[13px] font-medium text-slate-900">Admin</span>
                  <span className="mt-0.5 text-[11px] text-flow-muted">Full console access</span>
                </button>
              </div>

              <p className="mt-4 text-center text-xs text-flow-muted">
                The first sign-in may take up to a minute.
              </p>
            </div>
          )}
        </div>
      </section>
    </main>
  );
}
