import { useEffect, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import { Pause, Play, RotateCcw } from 'lucide-react';
import type { TripRouteResponse } from '../../api/types';
import { formatDistance, formatDuration } from '../../lib/gps';
import { formatTimestamp } from '../../lib/format';
import { DEFAULT_MAP_CENTER, DEFAULT_MAP_ZOOM, FLOW_MAP_STYLE_URL } from './mapStyle';

interface RoutePlaybackMapProps {
  route: TripRouteResponse;
}

const SOURCE_ID = 'trip-route-line';
const LAYER_ID = 'trip-route-line-layer';

export function RoutePlaybackMap({ route }: RoutePlaybackMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const cursorMarkerRef = useRef<maplibregl.Marker | null>(null);
  const [mapReady, setMapReady] = useState(false);

  const [currentIndex, setCurrentIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [speed, setSpeed] = useState<1 | 2 | 5>(1);

  const points = route.points;
  const maxIndex = Math.max(0, points.length - 1);

  useEffect(() => {
    setCurrentIndex(0);
    setIsPlaying(false);
  }, [route.tripId, route.pointCount]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const map = new maplibregl.Map({
      container,
      style: FLOW_MAP_STYLE_URL,
      center: DEFAULT_MAP_CENTER,
      zoom: DEFAULT_MAP_ZOOM,
      attributionControl: { compact: true }
    });

    map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right');
    map.on('load', () => {
      setMapReady(true);
    });
    mapRef.current = map;

    return () => {
      cursorMarkerRef.current?.remove();
      cursorMarkerRef.current = null;
      map.remove();
      mapRef.current = null;
      setMapReady(false);
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady) return;

    const coords: [number, number][] =
      route.coordinates.length > 0
        ? route.coordinates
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
          'line-color': '#0b7a55',
          'line-width': 4,
          'line-opacity': 0.85
        }
      });
    }

    const first = coords[0];
    const last = coords[coords.length - 1];

    const startMarker = first
      ? new maplibregl.Marker({ color: '#0b7a55' }).setLngLat(first).addTo(map)
      : null;
    const endMarker =
      last && coords.length > 1
        ? new maplibregl.Marker({ color: '#112f25' }).setLngLat(last).addTo(map)
        : null;

    if (coords.length === 1 && first) {
      map.jumpTo({ center: first, zoom: 14 });
    } else {
      const bounds = new maplibregl.LngLatBounds();
      coords.forEach((c) => bounds.extend(c));
      map.fitBounds(bounds, { padding: 48, maxZoom: 15 });
    }

    return () => {
      startMarker?.remove();
      endMarker?.remove();
    };
  }, [mapReady, route, points]);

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
    if (!map || !mapReady) return;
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
  }, [currentIndex, points, mapReady]);

  const activePoint = points[currentIndex];

  if (points.length === 0) {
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
          <div className="mt-0.5 font-semibold text-flow-ink">{route.pointCount}</div>
        </div>
        <div className="rounded-lg border border-flow-border bg-flow-surface px-3 py-2">
          <div className="text-flow-muted">Distance</div>
          <div className="mt-0.5 font-semibold text-flow-ink">
            {formatDistance(route.totalDistanceMeters)}
          </div>
        </div>
        <div className="rounded-lg border border-flow-border bg-flow-surface px-3 py-2">
          <div className="text-flow-muted">Duration</div>
          <div className="mt-0.5 font-semibold text-flow-ink">
            {formatDuration(route.startedAt, route.completedAt)}
          </div>
        </div>
      </div>

      <div className="relative overflow-hidden rounded-xl border border-flow-border bg-white">
        <div ref={containerRef} className="h-[300px] w-full" />
      </div>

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
              className="inline-flex items-center gap-1.5 rounded-lg bg-flow-green px-3 py-1.5 text-xs font-semibold text-white hover:bg-flow-green-dark"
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
                    ? 'bg-flow-green-soft text-flow-green-dark'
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
          className="mt-3 w-full accent-flow-green"
        />

        {activePoint && (
          <div className="mt-1.5 flex flex-wrap items-center justify-between gap-2 text-xs text-flow-muted">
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
