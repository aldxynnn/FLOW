import { X } from 'lucide-react';
import { useOpsStore } from '../../stores/opsStore';

export function ToastStack() {
  const toasts = useOpsStore((s) => s.toasts);
  const removeToast = useOpsStore((s) => s.removeToast);

  if (toasts.length === 0) return null;

  const toneStyle = {
    info: 'border-diorama-border bg-diorama-surface text-diorama-ink',
    success: 'border-diorama-mint/40 bg-diorama-mint-soft text-diorama-mint-ink',
    warning: 'border-diorama-amber/40 bg-diorama-amber-soft text-diorama-amber',
    error: 'border-diorama-danger/40 bg-diorama-danger-soft text-diorama-danger'
  };

  return (
    <div
      aria-live="polite"
      className="pointer-events-none fixed bottom-4 right-4 z-50 flex max-w-sm flex-col gap-2"
    >
      {toasts.map((t) => (
        <div
          key={t.id}
          role="status"
          className={`diorama-tile pointer-events-auto flex items-center justify-between gap-3 border px-4 py-2.5 text-xs font-semibold shadow-md ${toneStyle[t.tone]}`}
        >
          <span>{t.message}</span>
          <button
            type="button"
            onClick={() => removeToast(t.id)}
            aria-label="Close notification"
            className="rounded-full p-1 hover:bg-diorama-ink/10"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
      ))}
    </div>
  );
}
