import { useEffect, useMemo, useRef, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  FileBarChart2,
  Map as MapIcon,
  Pentagon,
  Plus,
  Route,
  Search,
  ShieldCheck,
  Truck,
  UserCircle,
  Users,
  X
} from 'lucide-react';
import type { TripResponse } from '../../api/types';
import {
  canCreateTrip,
  canDispatch,
  canManageUsers,
  canViewAuditLogs,
  canViewReports,
  canViewVehicles
} from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { type NavView, useOpsStore } from '../../stores/opsStore';

interface CommandPaletteModalProps {
  open: boolean;
  onClose: () => void;
  onOpenQuickDispatch?: () => void;
}

interface CommandItem {
  id: string;
  group: 'Navigate' | 'Actions' | 'Active Trips';
  label: string;
  hint: string;
  icon: typeof MapIcon;
  onSelect: () => void;
}

export function CommandPaletteModal({
  open,
  onClose,
  onOpenQuickDispatch
}: CommandPaletteModalProps) {
  const queryClient = useQueryClient();
  const user = useAuthStore((s) => s.user);
  const setActiveView = useOpsStore((s) => s.setActiveView);
  const setGeofenceDrawerOpen = useOpsStore((s) => s.setGeofenceDrawerOpen);
  const openTripDrawer = useOpsStore((s) => s.openTripDrawer);
  const [query, setQuery] = useState('');
  const [selectedIndex, setSelectedIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!open) return;
    setQuery('');
    setSelectedIndex(0);
    const id = window.setTimeout(() => inputRef.current?.focus(), 20);
    return () => window.clearTimeout(id);
  }, [open]);

  const commands = useMemo<CommandItem[]>(() => {
    const nav = (view: NavView, label: string, hint: string, icon: typeof MapIcon): CommandItem => ({
      id: `nav-${view}`,
      group: 'Navigate',
      label,
      hint,
      icon,
      onSelect: () => {
        setActiveView(view);
        onClose();
      }
    });

    const items: CommandItem[] = [
      nav('overview', 'Overview', '3D/2D live fleet map and active inspector', MapIcon),
      nav('trips', 'Trips', 'Dispatch, reassign drivers, inspect GPS & POD', Route)
    ];

    if (canViewVehicles(user?.role)) {
      items.push(nav('vehicles', 'Vehicles', 'Fleet units and maintenance schedules', Truck));
    }
    if (canViewReports(user?.role)) {
      items.push(nav('reports', 'Reports', 'Filter trips and export CSV', FileBarChart2));
    }
    if (canViewAuditLogs(user?.role)) {
      items.push(nav('audit', 'Audit Log', 'Review activity history and verify integrity', ShieldCheck));
    }
    if (canManageUsers(user?.role)) {
      items.push(nav('users', 'People', 'Manage operator and driver accounts', Users));
    }
    items.push(nav('profile', 'Profile', 'Role permissions and active sessions', UserCircle));

    if (canDispatch(user?.role)) {
      items.push({
        id: 'act-geofences',
        group: 'Actions',
        label: 'Open Geofence Manager',
        hint: 'Inspect or draw warehouse geofence zones',
        icon: Pentagon,
        onSelect: () => {
          setActiveView('overview');
          setGeofenceDrawerOpen(true);
          onClose();
        }
      });
    }

    if (canCreateTrip(user?.role) && onOpenQuickDispatch) {
      items.push({
        id: 'act-dispatch',
        group: 'Actions',
        label: 'Dispatch New Trip',
        hint: 'Pin origin & destination and assign a driver',
        icon: Plus,
        onSelect: () => {
          onClose();
          onOpenQuickDispatch();
        }
      });
    }

    const cachedTrips = open
      ? queryClient.getQueryData<TripResponse[]>(['trips']) ?? []
      : [];
    const activeTrips = cachedTrips
      .filter((t) => t.status === 'IN_PROGRESS' || t.status === 'ASSIGNED')
      .slice(0, 5);
    for (const trip of activeTrips) {
      items.push({
        id: `trip-${trip.id}`,
        group: 'Active Trips',
        label: `${trip.code} · ${trip.vehiclePlate}`,
        hint: `${trip.origin} → ${trip.destination}`,
        icon: Route,
        onSelect: () => {
          setActiveView('trips');
          openTripDrawer(trip.id, 'route');
          onClose();
        }
      });
    }

    return items;
  }, [
    open,
    queryClient,
    user?.role,
    setActiveView,
    setGeofenceDrawerOpen,
    openTripDrawer,
    onClose,
    onOpenQuickDispatch
  ]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return commands;
    return commands.filter(
      (item) =>
        item.label.toLowerCase().includes(q) ||
        item.hint.toLowerCase().includes(q) ||
        item.group.toLowerCase().includes(q)
    );
  }, [commands, query]);

  useEffect(() => {
    setSelectedIndex(0);
  }, [query]);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onClose();
      } else if (event.key === 'ArrowDown') {
        event.preventDefault();
        setSelectedIndex((prev) => (filtered.length ? (prev + 1) % filtered.length : 0));
      } else if (event.key === 'ArrowUp') {
        event.preventDefault();
        setSelectedIndex((prev) =>
          filtered.length ? (prev - 1 + filtered.length) % filtered.length : 0
        );
      } else if (event.key === 'Enter' && filtered[selectedIndex]) {
        event.preventDefault();
        filtered[selectedIndex].onSelect();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, filtered, selectedIndex, onClose]);

  if (!open) return null;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Quick command palette"
      className="fixed inset-0 z-50 flex items-start justify-center px-4 pt-20"
    >
      <button
        type="button"
        aria-label="Dismiss command palette"
        onClick={onClose}
        className="fixed inset-0 bg-diorama-ink/45 backdrop-blur-xs"
      />

      <div className="diorama-float flow-modal-enter relative z-10 w-full max-w-lg overflow-hidden">
        <div className="flex items-center gap-2.5 border-b border-diorama-divider px-4 py-3">
          <Search className="h-4 w-4 shrink-0 text-diorama-coral" />
          <input
            ref={inputRef}
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to page, geofences, or dispatch…"
            aria-label="Command search"
            className="diorama-control w-full bg-transparent px-1 py-0.5 text-sm font-medium text-diorama-ink placeholder:text-diorama-muted"
          />
          <button
            type="button"
            onClick={onClose}
            aria-label="Close command palette"
            className="diorama-control p-1 text-diorama-muted hover:bg-diorama-canvas hover:text-diorama-ink"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="max-h-80 overflow-y-auto p-2">
          {filtered.length === 0 ? (
            <div className="px-4 py-8 text-center text-xs text-diorama-muted">
              No matching commands.
            </div>
          ) : (
            <ul className="space-y-1">
              {filtered.map((item, idx) => {
                const active = idx === selectedIndex;
                return (
                  <li key={item.id}>
                    <button
                      type="button"
                      onMouseEnter={() => setSelectedIndex(idx)}
                      onClick={item.onSelect}
                      className={`diorama-tile flex w-full items-center gap-3 px-3 py-2.5 text-left ${
                        active
                          ? 'bg-diorama-ink text-diorama-surface'
                          : 'text-diorama-ink hover:bg-diorama-canvas'
                      }`}
                    >
                      <span
                        className={`diorama-control flex h-8 w-8 shrink-0 items-center justify-center ${
                          active
                            ? 'bg-diorama-rail-surface text-diorama-coral'
                            : 'bg-diorama-canvas text-diorama-ink-soft'
                        }`}
                      >
                        <item.icon className="h-4 w-4" />
                      </span>
                      <div className="min-w-0 flex-1">
                        <div className="truncate text-xs font-bold">{item.label}</div>
                        <div
                          className={`truncate text-xs ${
                            active ? 'text-diorama-rail-muted' : 'text-diorama-muted'
                          }`}
                        >
                          {item.hint}
                        </div>
                      </div>
                      <span
                        className={`diorama-mono text-xs uppercase tracking-wide ${
                          active ? 'text-diorama-coral' : 'text-diorama-muted'
                        }`}
                      >
                        {item.group}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </div>

        <div className="diorama-mono flex items-center justify-between border-t border-diorama-divider bg-diorama-canvas px-4 py-2 text-xs text-diorama-muted">
          <span>↑↓ Navigate · Enter Open</span>
          <span>Esc Close</span>
        </div>
      </div>
    </div>
  );
}
