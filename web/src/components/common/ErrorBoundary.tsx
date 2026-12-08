import { Component, type ErrorInfo, type ReactNode } from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';

interface ErrorBoundaryProps {
  children: ReactNode;
  fallbackTitle?: string;
  fallbackMessage?: string;
  compact?: boolean;
  onReset?: () => void;
  fallback?: ReactNode | ((error: Error, reset: () => void) => ReactNode);
}

interface ErrorBoundaryState {
  error: Error | null;
}

export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { error: null };

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return { error };
  }

  componentDidCatch(error: Error, info: ErrorInfo): void {
    // Keep diagnostics concise and non-fatal in production consoles.
    if (import.meta.env.DEV) {
      console.error('[FLOW ErrorBoundary]', error, info.componentStack);
    }
  }

  private readonly handleReset = () => {
    this.setState({ error: null });
    this.props.onReset?.();
  };

  render(): ReactNode {
    const { error } = this.state;
    if (!error) {
      return this.props.children;
    }

    if (typeof this.props.fallback === 'function') {
      return this.props.fallback(error, this.handleReset);
    }
    if (this.props.fallback) {
      return this.props.fallback;
    }

    const title = this.props.fallbackTitle ?? 'Panel temporarily unavailable';
    const message =
      this.props.fallbackMessage ??
      'A rendering error occurred in this module. Other operations remain active.';

    return (
      <div
        role="alert"
        className={`flex flex-col items-center justify-center rounded-xl border border-slate-200 bg-slate-50 text-center ${
          this.props.compact ? 'p-5' : 'min-h-[260px] p-8'
        }`}
      >
        <div className="flex h-10 w-10 items-center justify-center rounded-full border border-amber-200 bg-amber-50 text-amber-700">
          <AlertTriangle className="h-5 w-5" />
        </div>
        <h3 className="mt-3 text-sm font-semibold text-slate-900">{title}</h3>
        <p className="mt-1 max-w-md text-xs text-slate-600">{message}</p>
        <button
          type="button"
          onClick={this.handleReset}
          className="mt-4 inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-800 transition-colors hover:bg-slate-100"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          Retry view
        </button>
      </div>
    );
  }
}
