import { RefreshCw, Wifi, WifiOff } from 'lucide-react';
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
    online: 'border-diorama-mint/30 bg-diorama-mint-soft text-diorama-mint-ink',
    reconnecting: 'border-diorama-amber/30 bg-diorama-amber-soft text-diorama-amber',
    offline: 'border-diorama-danger/30 bg-diorama-danger-soft text-diorama-danger'
  };

  const label =
    status === 'online'
      ? 'Live'
      : status === 'reconnecting'
        ? `Reconnecting${retryCount > 0 ? ` (#${retryCount})` : ''}`
        : 'Offline';

  return (
    <div
      className={`diorama-mono inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold ${styles[status]}`}
      data-testid="connection-badge"
    >
      {status === 'online' ? (
        <Wifi className="h-3.5 w-3.5" aria-hidden="true" />
      ) : status === 'reconnecting' ? (
        <RefreshCw className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
      ) : (
        <WifiOff className="h-3.5 w-3.5" aria-hidden="true" />
      )}
      <span>{label}</span>
      {status !== 'online' && onReconnect && (
        <button
          type="button"
          onClick={onReconnect}
          title="Reconnect WebSocket"
          aria-label="Reconnect WebSocket"
          className="ml-0.5 rounded-full p-0.5 hover:bg-diorama-ink/10"
        >
          <RefreshCw className="h-3 w-3" />
        </button>
      )}
    </div>
  );
}
