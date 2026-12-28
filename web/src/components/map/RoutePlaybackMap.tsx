import { useEffect, useMemo, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import { Info, Pause, Play, RotateCcw } from 'lucide-react';
import type { TripLocationResponse, TripRouteResponse } from '../../api/types';
import { formatDistance, formatDuration } from '../../lib/gps';
import { formatTimestamp } from '../../lib/format';
import { detectWebGLCapability } from '../../lib/webgl';
import { ErrorBoundary } from '../common/ErrorBoundary';
import { DEFAULT_MAP_CENTER, DEFAULT_MAP_ZOOM, FLOW_MAP_STYLE } from './mapStyle';

interface RoutePlaybackMapProps {
  route: TripRouteResponse;
}

const SOURCE_ID = 'trip-route-line';
const LAYER_ID = 'trip-route-line-layer';

function RoutePlaybackFallback2D({
  points,
  currentIndex,

}: {
  points: TripLocationResponse[];
  currentIndex: number;
  reason?: string;
}) {
  const lats = points.map((p) => p.latitude);
  const lngs = points.map((p) => p.longitude);
  const minLat = Math.min(...lats);
  const maxLat = Math.max(...lats);
  const minLng = Math.min(...lngs);
  const maxLng = Math.max(...lngs);
  const latSpan = Math.max(0.005, maxLat - minLat);
  const lngSpan = Math.max(0.005, maxLng - minLng);

  const project = (lat: number, lng: number) => ({
    x: 12 + ((lng - minLng) / lngSpan) * 76,
    y: 86 - ((lat - minLat) / latSpan) * 72
  });

  const projected = points.map((p) => project(p.latitude, p.longitude));
  const polylinePoints = projected.map((p) => `${p.x},${p.y}`).join(' ');
  const cursor = projected[currentIndex] ?? projected[0];
  const start = projected[0];
  const end = projected[projected.length - 1];

  return (
    <div
      data-testid="route-fallback-2d"
      className="flex h-[300px] flex-col overflow-hidden rounded-xl border border-flow-border bg-white"
    >
      <div className="flex items-center justify-between gap-2 border-b border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-600">
        <span className="inline-flex items-center gap-1.5 font-medium text-slate-700">
          <Info className="h-3.5 w-3.5 text-slate-500" />
          Recorded route
        </span>
        <span
          title="Showing the route without street details"
          className="rounded border border-slate-200 bg-white px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-slate-500"
        >
          Map unavailable
        </span>
      </div>
      <div className="flex flex-1 items-center justify-center bg-flow-bg p-3">
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" className="h-full w-full">
          <g stroke="#CBD5E1" strokeWidth="0.35" strokeDasharray="1.5 1.5">
            <line x1="25" y1="0" x2="25" y2="100" />
            <line x1="50" y1="0" x2="50" y2="100" />
            <line x1="75" y1="0" x2="75" y2="100" />
            <line x1="0" y1="25" x2="100" y2="25" />
            <line x1="0" y1="50" x2="100" y2="50" />
            <line x1="0" y1="75" x2="100" y2="75" />
          </g>
          {projected.length > 1 && (
            <polyline
              fill="none"
              stroke="#b73904"
              strokeWidth="1.4"
              strokeLinecap="round"
              strokeLinejoin="round"
              points={polylinePoints}
            />
          )}
          {start && <circle cx={start.x} cy={start.y} r="2.2" fill="#b73904" stroke="#fff" strokeWidth="0.6" />}
          {end && projected.length > 1 && (
            <circle cx={end.x} cy={end.y} r="2.2" fill="#0f172a" stroke="#fff" strokeWidth="0.6" />
          )}
          {cursor && (
            <g>
              <circle cx={cursor.x} cy={cursor.y} r="4.5" fill="#d97706" fillOpacity="0.22" />
              <circle cx={cursor.x} cy={cursor.y} r="2.6" fill="#d97706" stroke="#fff" strokeWidth="0.7" />
            </g>
          )}
        </svg>
      </div>
    </div>
  );
}

function RoutePlaybackMapInner({ route }: RoutePlaybackMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const cursorMarkerRef = useRef<maplibregl.Marker | null>(null);
  const startMarkerRef = useRef<maplibregl.Marker | null>(null);
  const endMarkerRef = useRef<maplibregl.Marker | null>(null);
  const fittedTripIdRef = useRef<number | null>(null);
  const [mapReady, setMapReady] = useState(false);
  const [fallbackReason, setFallbackReason] = useState<string | null>(() => {
    const capability = detectWebGLCapability();
    return capability.supported ? null : capability.reason ?? 'WebGL unavailable';
  });

  const [currentIndex, setCurrentIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [speed, setSpeed] = useState<1 | 2 | 5>(1);

  const points = useMemo(
    () => (Array.isArray(route?.points) ? route.points : []),
    [route?.points]
  );
  const coordinates = useMemo(
    () => (Array.isArray(route?.coordinates) ? route.coordinates : []),
    [route?.coordinates]
  );
  const hasPoints = points.length > 0;
  const maxIndex = Math.max(0, points.length - 1);

  useEffect(() => {
    setCurrentIndex(0);
    setIsPlaying(false);
    fittedTripIdRef.current = null;
  }, [route?.tripId]);

  useEffect(() => {
    setCurrentIndex((prev) => Math.min(prev, maxIndex));
  }, [maxIndex]);

  useEffect(() => {
    if (fallbackReason || !hasPoints) return;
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
        err instanceof Error ? err.message : 'Failed to initialize WebGL route map'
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

    return () => {
      canvas.removeEventListener('webglcontextlost', handleContextLost);
      cursorMarkerRef.current?.remove();
      cursorMarkerRef.current = null;
      startMarkerRef.current?.remove();
      startMarkerRef.current = null;
      endMarkerRef.current?.remove();
      endMarkerRef.current = null;
      try {
        map.remove();
      } catch {
        // Ignore teardown errors when WebGL context is already gone.
      }
      mapRef.current = null;
      setMapReady(false);
    };
  }, [fallbackReason, hasPoints]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    const coords: [number, number][] =
      coordinates.length > 0
        ? coordinates
        : points.map((p) => [p.longitude, p.latitude]);

    if (coords.length === 0) return;

    const geojson = {
      type: 'Feature' as const,
      properties: {},
      geometry: {
        type: 'LineString' as const,
        coordinates: coords
      }
    };

    const existingSource = map.getSource(SOURCE_ID) as maplibregl.GeoJSONSource | undefined;
    if (existingSource) {
      existingSource.setData(geojson);
    } else {
      map.addSource(SOURCE_ID, {
        type: 'geojson',
        data: geojson
      });
      map.addLayer({
        id: LAYER_ID,
        type: 'line',
        source: SOURCE_ID,
        layout: {
          'line-join': 'round',
          'line-cap': 'round'
        },
        paint: {
          'line-color': '#b73904',
          'line-width': 4,
          'line-opacity': 0.85
        }
      });
    }

    const first = coords[0];
    const last = coords[coords.length - 1];

    if (first) {
      if (!startMarkerRef.current) {
        startMarkerRef.current = new maplibregl.Marker({ color: '#b73904' })
          .setLngLat(first)
          .addTo(map);
      } else {
        startMarkerRef.current.setLngLat(first);
      }
    }

    if (last && coords.length > 1) {
      if (!endMarkerRef.current) {
        endMarkerRef.current = new maplibregl.Marker({ color: '#191b1e' })
          .setLngLat(last)
          .addTo(map);
      } else {
        endMarkerRef.current.setLngLat(last);
      }
    } else if (endMarkerRef.current) {
      endMarkerRef.current.remove();
      endMarkerRef.current = null;
    }

    if (fittedTripIdRef.current !== route.tripId) {
      fittedTripIdRef.current = route.tripId;
      if (coords.length === 1 && first) {
        map.jumpTo({ center: first, zoom: 14 });
      } else {
        const bounds = new maplibregl.LngLatBounds();
        coords.forEach((c) => bounds.extend(c));
        map.fitBounds(bounds, { padding: 48, maxZoom: 15 });
      }
    }
  }, [mapReady, coordinates, points, fallbackReason, route.tripId]);

  useEffect(() => {
    if (!isPlaying || maxIndex === 0) return;

    const intervalMs = Math.max(120, Math.round(700 / speed));
    const timer = setInterval(() => {
      setCurrentIndex((prev) => {
        if (prev >= maxIndex) {
          setIsPlaying(false);
          return maxIndex;
        }
        return prev + 1;
      });
    }, intervalMs);

    return () => clearInterval(timer);
  }, [isPlaying, speed, maxIndex]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;
    const activePoint = points[currentIndex];
    if (!activePoint) return;

    if (!cursorMarkerRef.current) {
      const el = document.createElement('div');
      el.className =
        'h-4 w-4 rounded-full border-2 border-white bg-amber-500 shadow-lg ring-4 ring-amber-500/25';
      cursorMarkerRef.current = new maplibregl.Marker({ element: el })
        .setLngLat([activePoint.longitude, activePoint.latitude])
        .addTo(map);
    } else {
      cursorMarkerRef.current.setLngLat([activePoint.longitude, activePoint.latitude]);
    }
  }, [currentIndex, points, mapReady, fallbackReason]);

  const activePoint = points[currentIndex];

  if (!hasPoints) {
    return (
      <div className="rounded-xl border border-flow-border bg-flow-surface p-6 text-center text-sm text-flow-muted">
        No GPS history points recorded for this trip yet.
      </div>
    );
  }

  return (
    <div className="space-y-3">
      <div className="grid grid-cols-3 gap-2 text-xs">
        <div className="rounded-lg border border-flow-border bg-flow-surface px-3 py-2">
          <div className="text-flow-muted">GPS Points</div>
          <div className="mt-0.5 font-semibold text-flow-ink tabular-nums">
            {route.pointCount ?? points.length}
          </div>
        </div>
        <div className="rounded-lg border border-flow-border bg-flow-surface px-3 py-2">
          <div className="text-flow-muted">Distance</div>
          <div className="mt-0.5 font-semibold text-flow-ink tabular-nums">
            {formatDistance(route.totalDistanceMeters ?? 0)}
          </div>
        </div>
        <div className="rounded-lg border border-flow-border bg-flow-surface px-3 py-2">
          <div className="text-flow-muted">Duration</div>
          <div className="mt-0.5 font-semibold text-flow-ink tabular-nums">
            {formatDuration(route.startedAt ?? null, route.completedAt ?? null)}
          </div>
        </div>
      </div>

      {fallbackReason ? (
        <RoutePlaybackFallback2D
          points={points}
          currentIndex={currentIndex}
          reason={fallbackReason}
        />
      ) : (
        <div className="relative overflow-hidden rounded-xl border border-flow-border bg-white">
          <div ref={containerRef} className="h-[300px] w-full" />
        </div>
      )}

      <div className="rounded-xl border border-flow-border bg-white p-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => {
                if (currentIndex >= maxIndex) {
                  setCurrentIndex(0);
                }
                setIsPlaying((p) => !p);
              }}
              className="inline-flex items-center gap-1.5 rounded-lg bg-flow-signal px-3 py-1.5 text-xs font-semibold text-white hover:bg-flow-signal-dark"
            >
              {isPlaying ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
              {isPlaying ? 'Pause' : 'Play'}
            </button>

            <button
              type="button"
              onClick={() => {
                setIsPlaying(false);
                setCurrentIndex(0);
              }}
              className="inline-flex items-center gap-1 rounded-lg border border-flow-border px-2.5 py-1.5 text-xs font-medium text-flow-ink-soft hover:bg-flow-surface"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Reset
            </button>
          </div>

          <div className="flex items-center gap-1">
            {([1, 2, 5] as const).map((s) => (
              <button
                key={s}
                type="button"
                onClick={() => setSpeed(s)}
                className={`rounded px-2 py-1 text-xs font-medium ${
                  speed === s
                    ? 'bg-flow-signal-soft text-flow-signal-dark'
                    : 'text-flow-muted hover:bg-flow-surface'
                }`}
              >
                {s}x
              </button>
            ))}
          </div>
        </div>

        <input
          type="range"
          min={0}
          max={maxIndex}
          value={currentIndex}
          onChange={(e) => {
            setIsPlaying(false);
            setCurrentIndex(Number(e.target.value));
          }}
          aria-label="Route playback timeline"
          className="mt-3 w-full accent-flow-signal"
        />

        {activePoint && (
          <div className="mt-1.5 flex flex-wrap items-center justify-between gap-2 text-xs text-flow-muted tabular-nums">
            <span>
              Point {currentIndex + 1} / {points.length}
            </span>
            <span>
              {activePoint.latitude.toFixed(5)}, {activePoint.longitude.toFixed(5)} •{' '}
              {formatTimestamp(activePoint.recordedAt)}
            </span>
          </div>
        )}
      </div>
    </div>
  );
}

export function RoutePlaybackMap(props: RoutePlaybackMapProps) {
  return (
    <ErrorBoundary
      compact
      fallbackTitle="Route playback unavailable"
      fallbackMessage="Unable to render the route timeline for this trip."
    >
      <RoutePlaybackMapInner {...props} />
    </ErrorBoundary>
  );
}
