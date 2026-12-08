import { useEffect, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import type { TripResponse } from '../../api/types';
import { getGpsSignalStatus } from '../../lib/gps';
import { detectWebGLCapability } from '../../lib/webgl';
import { ErrorBoundary } from '../common/ErrorBoundary';
import { MapFallback2D } from './MapFallback2D';
import { DEFAULT_MAP_CENTER, DEFAULT_MAP_ZOOM, FLOW_MAP_STYLE } from './mapStyle';

interface LiveTrackingMapProps {
  trips: TripResponse[];
  selectedTripId?: number | null;
  onSelectTrip?: (tripId: number) => void;
  heightClassName?: string;
}

function LiveTrackingMapCanvas({
  trips,
  selectedTripId,
  onSelectTrip,
  heightClassName = 'h-[380px]'
}: LiveTrackingMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markersRef = useRef<Map<number, maplibregl.Marker>>(new Map());
  const hasFittedRef = useRef(false);
  const [mapReady, setMapReady] = useState(false);
  const [autoFollow, setAutoFollow] = useState(true);
  const [fallbackReason, setFallbackReason] = useState<string | null>(() => {
    const capability = detectWebGLCapability();
    return capability.supported ? null : capability.reason ?? 'WebGL unavailable';
  });

  useEffect(() => {
    if (fallbackReason) return;
    const container = containerRef.current;
    if (!container) return;

    let map: maplibregl.Map;
    try {
      map = new maplibregl.Map({
        container,
        style: FLOW_MAP_STYLE,
        center: DEFAULT_MAP_CENTER,
        zoom: DEFAULT_MAP_ZOOM,
        attributionControl: { compact: true }
      });
    } catch (err) {
      setFallbackReason(
        err instanceof Error ? err.message : 'Failed to initialize WebGL map'
      );
      return;
    }

    const canvas = map.getCanvas();
    const handleContextLost = (event: Event) => {
      event.preventDefault();
      setFallbackReason('WebGL context was lost');
    };
    canvas.addEventListener('webglcontextlost', handleContextLost);

    map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right');
    map.on('style.load', () => {
      setMapReady(true);
    });
    map.on('error', (event) => {
      const message = event?.error?.message ?? '';
      if (/webgl/i.test(message)) {
        setFallbackReason(message);
      }
    });
    mapRef.current = map;

    const markers = markersRef.current;

    return () => {
      canvas.removeEventListener('webglcontextlost', handleContextLost);
      markers.forEach((marker) => marker.remove());
      markers.clear();
      try {
        map.remove();
      } catch {
        // Ignore cleanup errors if WebGL context was already torn down.
      }
      mapRef.current = null;
      hasFittedRef.current = false;
      setMapReady(false);
    };
  }, [fallbackReason]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    const safeTrips = Array.isArray(trips) ? trips : [];
    const activeWithCoords = safeTrips.filter(
      (t) =>
        t &&
        t.status === 'IN_PROGRESS' &&
        typeof t.latitude === 'number' &&
        typeof t.longitude === 'number' &&
        Number.isFinite(t.latitude) &&
        Number.isFinite(t.longitude)
    );

    const activeIds = new Set(activeWithCoords.map((t) => t.id));
    markersRef.current.forEach((marker, id) => {
      if (!activeIds.has(id)) {
        marker.remove();
        markersRef.current.delete(id);
      }
    });

    const nowMs = Date.now();
    const bounds = new maplibregl.LngLatBounds();

    activeWithCoords.forEach((trip) => {
      const lng = trip.longitude as number;
      const lat = trip.latitude as number;
      bounds.extend([lng, lat]);

      const signal = getGpsSignalStatus(trip, nowMs);
      const isSelected = trip.id === selectedTripId;
      const color =
        signal.state === 'stale'
          ? '#d97706'
          : signal.state === 'no-signal'
            ? '#b42318'
            : '#0b7a55';

      let marker = markersRef.current.get(trip.id);
      if (!marker) {
        const el = document.createElement('button');
        el.type = 'button';
        el.title = `${trip.code} • ${trip.driverUsername}`;
        el.className =
          'flex h-7 w-7 items-center justify-center rounded-full border-2 border-white shadow-md transition-transform hover:scale-110 cursor-pointer';
        el.addEventListener('click', () => {
          onSelectTrip?.(trip.id);
        });

        marker = new maplibregl.Marker({ element: el })
          .setLngLat([lng, lat])
          .setPopup(
            new maplibregl.Popup({ offset: 14 }).setText(
              `${trip.code} (${trip.vehiclePlate}) — ${trip.driverUsername}`
            )
          )
          .addTo(map);
        markersRef.current.set(trip.id, marker);
      }

      const el = marker.getElement();
      el.style.backgroundColor = color;
      el.style.transform = isSelected ? 'scale(1.2)' : 'scale(1)';
      el.innerHTML = `<span class="text-[10px] font-bold text-white">${trip.code.slice(-2)}</span>`;
      marker.setLngLat([lng, lat]);
    });

    if (activeWithCoords.length > 0 && (!hasFittedRef.current || autoFollow)) {
      if (selectedTripId) {
        const target = activeWithCoords.find((t) => t.id === selectedTripId);
        if (target && target.longitude !== null && target.latitude !== null) {
          map.easeTo({
            center: [target.longitude, target.latitude],
            zoom: Math.max(map.getZoom(), 13),
            duration: 500
          });
          hasFittedRef.current = true;
          return;
        }
      }
      if (!hasFittedRef.current) {
        if (activeWithCoords.length === 1) {
          const only = activeWithCoords[0];
          if (only && only.longitude !== null && only.latitude !== null) {
            map.jumpTo({ center: [only.longitude, only.latitude], zoom: 13 });
          }
        } else {
          map.fitBounds(bounds, { padding: 56, maxZoom: 14 });
        }
        hasFittedRef.current = true;
      }
    }
  }, [mapReady, trips, selectedTripId, autoFollow, onSelectTrip, fallbackReason]);

  if (fallbackReason) {
    return (
      <MapFallback2D
        trips={trips}
        selectedTripId={selectedTripId}
        onSelectTrip={onSelectTrip}
        heightClassName={heightClassName}
        reason={fallbackReason}
      />
    );
  }

  return (
    <div className="relative overflow-hidden rounded-xl border border-flow-border bg-white">
      <div ref={containerRef} className={`w-full ${heightClassName}`} />
      {!mapReady && (
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-slate-50/85 text-xs font-medium text-slate-500">
          Initializing live fleet map…
        </div>
      )}
      <div className="absolute left-3 top-3 flex items-center gap-2 rounded-lg border border-flow-border bg-white/95 px-2.5 py-1.5 text-xs shadow-sm backdrop-blur">
        <span className="inline-flex items-center gap-1.5 font-medium text-flow-ink">
          <span className="h-2 w-2 rounded-full bg-flow-green" /> Live
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-amber-700">
          <span className="h-2 w-2 rounded-full bg-amber-600" /> Stale (&gt;2m)
        </span>
        <button
          type="button"
          onClick={() => setAutoFollow((v) => !v)}
          className={`ml-1 rounded px-2 py-0.5 font-medium transition ${
            autoFollow
              ? 'bg-flow-green-soft text-flow-green-dark'
              : 'bg-flow-surface text-flow-muted hover:text-flow-ink'
          }`}
        >
          {autoFollow ? 'Auto-follow ON' : 'Auto-follow OFF'}
        </button>
      </div>
    </div>
  );
}

export function LiveTrackingMap(props: LiveTrackingMapProps) {
  return (
    <ErrorBoundary
      fallback={
        <MapFallback2D
          trips={props.trips}
          selectedTripId={props.selectedTripId}
          onSelectTrip={props.onSelectTrip}
          heightClassName={props.heightClassName}
          reason="Recovered from map rendering error"
        />
      }
    >
      <LiveTrackingMapCanvas {...props} />
    </ErrorBoundary>
  );
}
