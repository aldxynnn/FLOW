import { X } from 'lucide-react';
import { useOpsStore } from '../../stores/opsStore';

export function ToastStack() {
  const toasts = useOpsStore((s) => s.toasts);
  const removeToast = useOpsStore((s) => s.removeToast);

  if (toasts.length === 0) return null;

  const toneStyle = {
    info: 'border-flow-border bg-white text-flow-ink',
    success: 'border-emerald-200 bg-emerald-50 text-emerald-900',
    warning: 'border-amber-200 bg-amber-50 text-amber-900',
    error: 'border-red-200 bg-red-50 text-red-900'
  };

  return (
    <div
      aria-live="polite"
      className="pointer-events-none fixed bottom-4 right-4 z-[60] flex max-w-sm flex-col gap-2"
    >
      {toasts.map((t) => (
        <div
          key={t.id}
          role="status"
          className={`pointer-events-auto flex items-center justify-between gap-3 rounded-xl border px-3.5 py-2.5 text-xs font-medium shadow-lg ${toneStyle[t.tone]}`}
        >
          <span>{t.message}</span>
          <button
            type="button"
            onClick={() => removeToast(t.id)}
            aria-label="Close notification"
            className="rounded p-0.5 hover:bg-black/5"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      ))}
    </div>
  );
}
