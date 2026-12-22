import { useEffect, useMemo, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import { AlertOctagon, Info, Pause, Play, RotateCcw } from 'lucide-react';
import type { TripLocationResponse, TripRouteResponse } from '../../api/types';
import { formatDistance, formatDuration, haversineMeters } from '../../lib/gps';
import { detectHarshBrakeEvents, type HarshBrakeEvent } from '../../lib/harshBrake';
import { formatTimestamp } from '../../lib/format';
import { detectWebGLCapability } from '../../lib/webgl';
import { ErrorBoundary } from '../common/ErrorBoundary';
import {
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
  FLOW_MAP_STYLE,
  FLOW_VECTOR_STYLE_URL,
  applyCeramicMapStyle
} from './mapStyle';

interface RoutePlaybackMapProps {
  route: TripRouteResponse;
}

const SOURCE_ID = 'trip-route-line';
const HALO_LAYER_ID = 'trip-route-halo-layer';
const LAYER_ID = 'trip-route-line-layer';

function RoutePlaybackFallback2D({
  points,
  harshBrakes,
  currentIndex,
  onJumpToIndex,
  reason
}: {
  points: TripLocationResponse[];
  harshBrakes: HarshBrakeEvent[];
  currentIndex: number;
  onJumpToIndex: (index: number) => void;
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
      className="diorama-card flex h-[300px] flex-col overflow-hidden"
    >
      <div className="flex items-center justify-between gap-2 border-b border-diorama-border bg-diorama-canvas px-3.5 py-2 text-xs text-diorama-ink-soft">
        <span className="inline-flex items-center gap-1.5 font-semibold text-diorama-ink">
          <Info className="h-3.5 w-3.5 text-diorama-coral-ink" />
          2D Route Trajectory — WebGL unavailable
        </span>
        <span
          title={reason}
          className="rounded-full border border-diorama-border bg-diorama-surface px-2.5 py-0.5 text-xs font-semibold uppercase tracking-wide text-diorama-muted"
        >
          Fallback Mode
        </span>
      </div>
      <div className="flex flex-1 items-center justify-center bg-diorama-canvas p-3">
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" className="h-full w-full">
          <g stroke="var(--color-diorama-border)" strokeWidth="0.4" strokeDasharray="1.5 1.5">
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
              stroke="var(--color-diorama-coral)"
              strokeWidth="1.6"
              strokeLinecap="round"
              strokeLinejoin="round"
              points={polylinePoints}
            />
          )}
          {start && (
            <circle
              cx={start.x}
              cy={start.y}
              r="2.2"
              fill="var(--color-diorama-mint)"
              stroke="var(--color-diorama-surface)"
              strokeWidth="0.6"
            />
          )}
          {end && projected.length > 1 && (
            <circle
              cx={end.x}
              cy={end.y}
              r="2.2"
              fill="var(--color-diorama-ink)"
              stroke="var(--color-diorama-surface)"
              strokeWidth="0.6"
            />
          )}
          {harshBrakes.map((hb) => {
            const pt = projected[hb.index];
            if (!pt) return null;
            return (
              <g
                key={hb.index}
                onClick={() => onJumpToIndex(hb.index)}
                className="cursor-pointer"
              >
                <circle
                  cx={pt.x}
                  cy={pt.y}
                  r="4"
                  fill="var(--color-diorama-danger)"
                  fillOpacity="0.22"
                />
                <circle
                  cx={pt.x}
                  cy={pt.y}
                  r="2.4"
                  fill="var(--color-diorama-danger)"
                  stroke="var(--color-diorama-surface)"
                  strokeWidth="0.6"
                />
              </g>
            );
          })}
          {cursor && (
            <g>
              <circle
                cx={cursor.x}
                cy={cursor.y}
                r="4.8"
                fill="var(--color-diorama-coral)"
                fillOpacity="0.24"
              />
              <circle
                cx={cursor.x}
                cy={cursor.y}
                r="2.6"
                fill="var(--color-diorama-ink)"
                stroke="var(--color-diorama-surface)"
                strokeWidth="0.7"
              />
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
  const harshBrakeMarkersRef = useRef<maplibregl.Marker[]>([]);
  const fittedTripIdRef = useRef<number | null>(null);
  const usedRasterFallbackRef = useRef(false);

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
  const harshBrakes = useMemo(() => detectHarshBrakeEvents(points), [points]);
  const computedDistanceMeters = useMemo(() => {
    if (typeof route?.totalDistanceMeters === 'number' && route.totalDistanceMeters > 0) {
      return route.totalDistanceMeters;
    }
    if (points.length < 2) return 0;
    let sum = 0;
    for (let i = 1; i < points.length; i++) {
      const prev = points[i - 1]!;
      const curr = points[i]!;
      sum += haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude);
    }
    return sum;
  }, [route?.totalDistanceMeters, points]);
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
        style: FLOW_VECTOR_STYLE_URL,
        center: DEFAULT_MAP_CENTER,
        zoom: DEFAULT_MAP_ZOOM,
        pitch: 0,
        bearing: 0,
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
      applyCeramicMapStyle(map);
      setMapReady(true);
    });
    map.on('error', (event) => {
      const message = event?.error?.message ?? '';
      if (/webgl/i.test(message)) {
        setFallbackReason(message);
        return;
      }
      if (!usedRasterFallbackRef.current && !map.isStyleLoaded()) {
        usedRasterFallbackRef.current = true;
        try {
          map.setStyle(FLOW_MAP_STYLE);
        } catch {
          // ignore
        }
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
      harshBrakeMarkersRef.current.forEach((m) => m.remove());
      harshBrakeMarkersRef.current = [];
      try {
        map.remove();
      } catch {
        // Ignore teardown errors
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
        id: HALO_LAYER_ID,
        type: 'line',
        source: SOURCE_ID,
        layout: { 'line-join': 'round', 'line-cap': 'round' },
        paint: {
          'line-color': '#f94119',
          'line-width': 10,
          'line-opacity': 0.2
        }
      });
      map.addLayer({
        id: LAYER_ID,
        type: 'line',
        source: SOURCE_ID,
        layout: { 'line-join': 'round', 'line-cap': 'round' },
        paint: {
          'line-color': '#f94119',
          'line-width': 4,
          'line-opacity': 0.94
        }
      });
    }

    const first = coords[0];
    const last = coords[coords.length - 1];

    if (first) {
      if (!startMarkerRef.current) {
        startMarkerRef.current = new maplibregl.Marker({ color: '#00b875' })
          .setLngLat(first)
          .addTo(map);
      } else {
        startMarkerRef.current.setLngLat(first);
      }
    }

    if (last && coords.length > 1) {
      if (!endMarkerRef.current) {
        endMarkerRef.current = new maplibregl.Marker({ color: '#141210' })
          .setLngLat(last)
          .addTo(map);
      } else {
        endMarkerRef.current.setLngLat(last);
      }
    } else if (endMarkerRef.current) {
      endMarkerRef.current.remove();
      endMarkerRef.current = null;
    }

    // Plot Harsh-Brake deceleration markers along the 3D route
    harshBrakeMarkersRef.current.forEach((m) => m.remove());
    harshBrakeMarkersRef.current = harshBrakes.map((hb) => {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.title = `Harsh brake (${hb.decelMps2} m/s² · ${hb.speedBeforeKmh}→${hb.speedAfterKmh} km/h)`;
      btn.className =
        'flex h-7 w-7 items-center justify-center rounded-full border-2 border-diorama-surface bg-diorama-danger text-xs font-extrabold text-diorama-surface shadow-md cursor-pointer';
      btn.textContent = '!';
      btn.addEventListener('click', () => {
        setIsPlaying(false);
        setCurrentIndex(hb.index);
      });

      return new maplibregl.Marker({ element: btn })
        .setLngLat([hb.longitude, hb.latitude])
        .setPopup(
          new maplibregl.Popup({ offset: 14 }).setText(
            `Harsh Brake ${hb.decelMps2} m/s² (${hb.speedBeforeKmh}→${hb.speedAfterKmh} km/h)`
          )
        )
        .addTo(map);
    });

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
  }, [mapReady, coordinates, points, harshBrakes, fallbackReason, route.tripId]);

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
        'h-5 w-5 rounded-full border-2 border-diorama-surface bg-diorama-ink shadow-md';
      cursorMarkerRef.current = new maplibregl.Marker({ element: el })
        .setLngLat([activePoint.longitude, activePoint.latitude])
        .addTo(map);
    } else {
      cursorMarkerRef.current.setLngLat([activePoint.longitude, activePoint.latitude]);
    }
  }, [currentIndex, points, mapReady, fallbackReason]);

  const activePoint = points[currentIndex];
  const activeHarshBrake = harshBrakes.find((hb) => hb.index === currentIndex);

  if (!hasPoints) {
    return (
      <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-6 text-center text-sm text-diorama-muted">
        No GPS history points recorded for this trip yet.
      </div>
    );
  }

  return (
    <div className="space-y-3">
      <div className="grid grid-cols-2 gap-2 text-xs sm:grid-cols-4">
        <div className="diorama-tile bg-diorama-canvas px-3 py-2.5">
          <div className="text-diorama-muted">GPS Points</div>
          <div className="diorama-mono mt-0.5 text-sm font-bold text-diorama-ink">
            {route.pointCount ?? points.length}
          </div>
        </div>
        <div className="diorama-tile bg-diorama-canvas px-3 py-2.5">
          <div className="text-diorama-muted">Distance</div>
          <div className="diorama-mono mt-0.5 text-sm font-bold text-diorama-ink">
            {formatDistance(computedDistanceMeters)}
          </div>
        </div>
        <div className="diorama-tile bg-diorama-canvas px-3 py-2.5">
          <div className="text-diorama-muted">Duration</div>
          <div className="diorama-mono mt-0.5 text-sm font-bold text-diorama-ink">
            {formatDuration(route.startedAt ?? null, route.completedAt ?? null)}
          </div>
        </div>
        <div
          className={`diorama-tile px-3 py-2.5 ${
            harshBrakes.length > 0 ? 'bg-diorama-danger-soft' : 'bg-diorama-mint-soft'
          }`}
        >
          <div className="text-diorama-muted">Harsh Brakes</div>
          <div
            className={`diorama-mono mt-0.5 text-sm font-bold ${
              harshBrakes.length > 0 ? 'text-diorama-danger' : 'text-diorama-mint-ink'
            }`}
          >
            {harshBrakes.length}
          </div>
        </div>
      </div>

      {fallbackReason ? (
        <RoutePlaybackFallback2D
          points={points}
          harshBrakes={harshBrakes}
          currentIndex={currentIndex}
          onJumpToIndex={(idx) => {
            setIsPlaying(false);
            setCurrentIndex(idx);
          }}
          reason={fallbackReason}
        />
      ) : (
        <div className="diorama-card relative overflow-hidden">
          <div ref={containerRef} className="h-[300px] w-full" />
        </div>
      )}

      <div className="diorama-card p-3.5">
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
              className="inline-flex items-center gap-1.5 rounded-full bg-diorama-ink px-3.5 py-1.5 text-xs font-bold text-diorama-surface hover:bg-diorama-ink-soft"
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
              className="inline-flex items-center gap-1 rounded-full border border-diorama-border bg-diorama-surface px-3 py-1.5 text-xs font-semibold text-diorama-ink-soft hover:bg-diorama-canvas"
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
                className={`diorama-mono rounded-full px-2.5 py-1 text-xs font-bold ${
                  speed === s
                    ? 'bg-diorama-apricot text-diorama-coral-ink'
                    : 'text-diorama-muted hover:bg-diorama-canvas'
                }`}
              >
                {s}x
              </button>
            ))}
          </div>
        </div>

        {/* Scrubber with Harsh-Brake Marker Ticks */}
        <div className="relative mt-3.5">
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
            className="w-full accent-diorama-coral"
          />
          {maxIndex > 0 && harshBrakes.length > 0 && (
            <div className="pointer-events-none relative h-2.5">
              {harshBrakes.map((hb) => (
                <span
                  key={hb.index}
                  title={`Harsh brake at point #${hb.index + 1}`}
                  style={{ left: `${(hb.index / maxIndex) * 100}%` }}
                  className="absolute top-0 h-2.5 w-2.5 -translate-x-1/2 rounded-full border border-diorama-surface bg-diorama-danger"
                />
              ))}
            </div>
          )}
        </div>

        {harshBrakes.length > 0 && (
          <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
            {harshBrakes.map((hb, idx) => (
              <button
                key={hb.index}
                type="button"
                data-testid="harsh-brake-marker-btn"
                onClick={() => {
                  setIsPlaying(false);
                  setCurrentIndex(hb.index);
                }}
                className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs font-semibold ${
                  currentIndex === hb.index
                    ? 'border-diorama-danger bg-diorama-danger text-diorama-surface'
                    : 'border-diorama-danger/30 bg-diorama-danger-soft text-diorama-danger hover:opacity-90'
                }`}
              >
                <AlertOctagon className="h-3 w-3" />
                <span className="diorama-mono">
                  Harsh Brake #{idx + 1} ({hb.decelMps2} m/s²)
                </span>
              </button>
            ))}
          </div>
        )}

        {activeHarshBrake && (
          <div
            role="status"
            className="diorama-tile mt-2.5 flex items-center justify-between gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-3 py-2 text-xs text-diorama-danger"
          >
            <span className="font-bold">
              Harsh deceleration: {activeHarshBrake.speedBeforeKmh} →{' '}
              {activeHarshBrake.speedAfterKmh} km/h ({activeHarshBrake.decelMps2} m/s²)
            </span>
            <span className="diorama-mono">{formatTimestamp(activeHarshBrake.recordedAt)}</span>
          </div>
        )}

        {activePoint && (
          <div className="diorama-mono mt-2 flex flex-wrap items-center justify-between gap-2 text-xs text-diorama-muted">
            <span>
              Point {currentIndex + 1} / {points.length}
            </span>
            <span>
              {activePoint.latitude.toFixed(5)}, {activePoint.longitude.toFixed(5)} ·{' '}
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
