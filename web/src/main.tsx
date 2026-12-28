import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import App from './App';
import { useAuthStore } from './stores/authStore';
import { useOpsStore } from './stores/opsStore';
import './index.css';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      refetchOnWindowFocus: false,
      retry: 1
    }
  }
});

// Invalidate cached fleet data on logout, session expiry and account or role changes.
useAuthStore.subscribe(({ user }, previous) => {
  if (!previous.user) return;
  if (user?.username !== previous.user.username || user?.role !== previous.user.role) {
    queryClient.clear();
    useOpsStore.getState().resetOpsState();
  }
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <App />
    </QueryClientProvider>
  </StrictMode>
);
