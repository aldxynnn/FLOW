import { lazy, Suspense, useEffect, useState } from 'react';
import { demoMode } from './demo/mode';
import { getMe } from './api/auth';
import { ApiClientError } from './api/client';
import { ErrorBoundary } from './components/common/ErrorBoundary';
import { ToastStack } from './components/common/ToastStack';
import { LoginPage } from './features/auth/LoginPage';
import { useAuthStore } from './stores/authStore';

const AuthenticatedWorkspace = lazy(() => import('./Workspace'));
const Tour = lazy(() => import('./features/tour/Tour'));
const PublicTrackingPage = lazy(() =>
  import('./features/tracking/PublicTrackingPage').then((m) => ({ default: m.PublicTrackingPage }))
);

function extractPublicTrackingToken(pathname: string): string | null {
  const match = pathname.match(/^\/track\/([^/]+)\/?$/);
  const raw = match?.[1] ?? pathname.match(/^\/demo\/track\/(\d+)\/?$/)?.[1];
  if (!raw) return null;
  try {
    return decodeURIComponent(raw);
  } catch {
    return raw;
  }
}

export function App() {
  // Public links take priority over both the demo and a signed-in session.
  const [publicTrackToken, setPublicTrackToken] = useState<string | null>(() =>
    extractPublicTrackingToken(window.location.pathname)
  );
  const accessToken = useAuthStore((s) => s.accessToken);
  const user = useAuthStore((s) => s.user);
  const setUser = useAuthStore((s) => s.setUser);
  const clearSession = useAuthStore((s) => s.clearSession);

  useEffect(() => {
    const onPopState = () => {
      setPublicTrackToken(extractPublicTrackingToken(window.location.pathname));
    };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    if (publicTrackToken || !accessToken) return;
    let cancelled = false;
    getMe()
      .then((me) => {
        if (!cancelled) {
          setUser(me);
        }
      })
      .catch((err) => {
        if (
          !cancelled &&
          err instanceof ApiClientError &&
          (err.status === 401 || err.status === 403)
        ) {
          clearSession();
        }
      });
    return () => {
      cancelled = true;
    };
  }, [publicTrackToken, accessToken, setUser, clearSession]);

  if (publicTrackToken) {
    return (
      <ErrorBoundary
        fallbackTitle="Customer tracking view encountered an error"
        fallbackMessage="Reload this page to retry loading live shipment tracking."
      >
        <Suspense
          fallback={
            <div role="status" className="p-8">
              Loading shipment…
            </div>
          }
        >
          <PublicTrackingPage token={publicTrackToken} />
        </Suspense>
      </ErrorBoundary>
    );
  }

  return (
    <>
      <Suspense
        fallback={
          <div
            role="status"
            className="grid min-h-screen place-items-center bg-[#081713] text-white"
          >
            Loading FLOW…
          </div>
        }
      >
        {(accessToken && user) || demoMode ? (
          <AuthenticatedWorkspace />
        ) : window.location.pathname.replace(/\/$/, '') === '/login' ? (
          <LoginPage />
        ) : (
          <Tour />
        )}
      </Suspense>
      <ToastStack />
    </>
  );
}

export default App;
