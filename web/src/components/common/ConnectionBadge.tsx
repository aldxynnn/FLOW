import { RefreshCw } from 'lucide-react';
import type { WsConnectionStatus } from '../../stores/opsStore';

interface ConnectionBadgeProps {
  status: WsConnectionStatus;
  retryCount?: number;
  onReconnect?: () => void;
}

export function ConnectionBadge({
  status,
  retryCount = 0,
  onReconnect
}: ConnectionBadgeProps) {
  const styles: Record<WsConnectionStatus, string> = {
    online: 'border-emerald-200 bg-emerald-50 text-emerald-800',
    reconnecting: 'border-amber-200 bg-amber-50 text-amber-800',
    offline: 'border-red-200 bg-red-50 text-red-800'
  };

  const dotStyles: Record<WsConnectionStatus, string> = {
    online: 'bg-emerald-500 animate-pulse',
    reconnecting: 'bg-amber-500 animate-pulse',
    offline: 'bg-red-500'
  };

  const label =
    status === 'online'
      ? 'Live'
      : status === 'reconnecting'
        ? `Reconnecting${retryCount > 0 ? ` (#${retryCount})` : ''}`
        : 'Offline';

  return (
    <div
      className={`inline-flex items-center gap-2 rounded-full border px-3 py-1 text-xs font-semibold tabular-nums ${styles[status]}`}
      data-testid="connection-badge"
    >
      <span className={`h-2 w-2 rounded-full ${dotStyles[status]}`} />
      <span>{label}</span>
      {status !== 'online' && onReconnect && (
        <button
          type="button"
          onClick={onReconnect}
          title="Reconnect WebSocket"
          className="ml-0.5 rounded-full p-0.5 hover:bg-black/5"
        >
          <RefreshCw className="h-3 w-3" />
        </button>
      )}
    </div>
  );
}
