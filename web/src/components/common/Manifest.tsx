import { formatTimestamp } from '../../lib/format';

interface StatusSwitchProps<S extends string> {
  value: S;
  options: readonly S[];
  items: readonly { status: string }[];
  label: (value: S) => string;
  onChange: (value: S) => void;
}
export function StatusSwitch<S extends string>({
  value,
  options,
  items,
  label,
  onChange
}: StatusSwitchProps<S>) {
  return (
    <div className="status-switch" role="group" aria-label="Filter by status">
      {options.map((status) => (
        <button
          key={status}
          aria-pressed={value === status}
          aria-label={label(status)}
          onClick={() => onChange(status)}
        >
          <span>{label(status)}</span>
          <strong>
            {status === 'ALL'
              ? items.length
              : items.filter((item) => item.status === status).length}
          </strong>
        </button>
      ))}
    </div>
  );
}

export function DispatchTime({ value }: { value?: string | null }) {
  if (!value || !Number.isFinite(Date.parse(value))) return <>—</>;
  const date = new Date(value);
  return (
    <time dateTime={value} title={formatTimestamp(value)} className="dispatch-time">
      {date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })}
      <small>{date.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}</small>
    </time>
  );
}

export function Waypoints({ origin, destination }: { origin: string; destination: string }) {
  return (
    <div className="fleet-stops">
      <span>{origin}</span>
      <span>{destination}</span>
    </div>
  );
}
