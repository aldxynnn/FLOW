import { useEffect, useMemo, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import type {
  GeofenceResponse,
  GeofenceZoneType,
  TripResponse
} from '../../api/types';
import type { MapFocusTarget } from '../../stores/opsStore';
import { getGpsSignalStatus } from '../../lib/gps';
import { detectWebGLCapability } from '../../lib/webgl';
import { ErrorBoundary } from '../common/ErrorBoundary';
import { MapFallback2D } from './MapFallback2D';
import {
  DEFAULT_3D_BEARING,
  DEFAULT_3D_PITCH,
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
  FLOW_3D_VECTOR_STYLE_URL,
  FLOW_MAP_STYLE,
  ensure3DBuildingsLayer
} from './mapStyle';

interface LiveTrackingMapProps {
  trips: TripResponse[];
  geofences?: GeofenceResponse[];
  drawingGeofenceMode?: boolean;
  onSaveDrawnGeofence?: (payload: {
    name: string;
    zoneType: GeofenceZoneType;
    polygon: [number, number][];
  }) => Promise<void> | void;
  onCancelDrawing?: () => void;
  mapFocusTarget?: MapFocusTarget | null;
  selectedTripId?: number | null;
  onSelectTrip?: (tripId: number) => void;
  heightClassName?: string;
  fullBleed?: boolean;
  default3D?: boolean;
  showTopControls?: boolean;
}

const GEOFENCE_SOURCE_ID = 'flow-postgis-geofences-src';
const GEOFENCE_FILL_LAYER_ID = 'flow-postgis-geofences-fill';
const GEOFENCE_LINE_LAYER_ID = 'flow-postgis-geofences-line';

const CORRIDOR_SOURCE_ID = 'flow-active-corridors-src';
const CORRIDOR_HALO_LAYER_ID = 'flow-active-corridors-halo';
const CORRIDOR_LINE_LAYER_ID = 'flow-active-corridors-line';

const DRAFT_POLY_SOURCE_ID = 'flow-geofence-draft-poly-src';
const DRAFT_POLY_FILL_LAYER_ID = 'flow-geofence-draft-poly-fill';
const DRAFT_POLY_LINE_LAYER_ID = 'flow-geofence-draft-poly-line';

const DRAFT_PTS_SOURCE_ID = 'flow-geofence-draft-pts-src';
const DRAFT_PTS_LAYER_ID = 'flow-geofence-draft-pts-circle';

function getGeofenceHex(zoneType: GeofenceZoneType): {
  fill: string;
  line: string;
} {
  switch (zoneType) {
    case 'COLD_STORAGE':
      return { fill: '#9a5b00', line: '#463f3a' };
    case 'HUB':
      return { fill: '#f94119', line: '#c72e0c' };
    case 'RESTRICTED':
      return { fill: '#b42318', line: '#141210' };
    case 'WAREHOUSE':
    default:
      return { fill: '#00c27c', line: '#007a4e' };
  }
}

type GeoJsonData = Parameters<maplibregl.GeoJSONSource['setData']>[0];

function buildGeofenceCollection(geofences: GeofenceResponse[]): GeoJsonData {
  return {
    type: 'FeatureCollection',
    features: geofences.map((g) => {
      const ring = g.polygon;
      const first = ring[0];
      const last = ring[ring.length - 1];
      const closedRing =
        first && last && (first[0] !== last[0] || first[1] !== last[1])
          ? [...ring, first]
          : ring;
      const colors = getGeofenceHex(g.zoneType);
      return {
        type: 'Feature',
        properties: {
          id: g.id,
          name: g.name,
          zoneType: g.zoneType,
          fillColor: colors.fill,
          lineColor: colors.line
        },
        geometry: {
          type: 'Polygon',
          coordinates: [closedRing]
        }
      };
    })
  };
}

/**
 * Generates clean active corridor trace segments anchored on each live vehicle's position so
 * the Persimmon Coral route line is immediately visible on the 3D diorama map.
 */
function buildCorridorCollection(trips: TripResponse[]): GeoJsonData {
  const features = trips
    .filter(
      (t) =>
        t.status === 'IN_PROGRESS' &&
        typeof t.latitude === 'number' &&
        typeof t.longitude === 'number'
    )
    .map((t) => {
      const lng = t.longitude as number;
      const lat = t.latitude as number;
      // Smooth corridor spline approaching and extending through the active vehicle position
      const coords: [number, number][] = [
        [lng - 0.032, lat + 0.044],
        [lng - 0.015, lat + 0.02],
        [lng, lat],
        [lng + 0.018, lat - 0.016],
        [lng + 0.042, lat - 0.028]
      ];
      return {
        type: 'Feature' as const,
        properties: { tripId: t.id, code: t.code },
        geometry: {
          type: 'LineString' as const,
          coordinates: coords
        }
      };
    });

  return { type: 'FeatureCollection', features };
}

function buildDraftPolygonCollection(vertices: [number, number][]): GeoJsonData {
  if (vertices.length < 3) {
    return { type: 'FeatureCollection', features: [] };
  }
  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: {},
        geometry: {
          type: 'Polygon',
          coordinates: [[...vertices, vertices[0]!]]
        }
      }
    ]
  };
}

function buildDraftPointsCollection(vertices: [number, number][]): GeoJsonData {
  return {
    type: 'FeatureCollection',
    features: vertices.map((pt, index) => ({
      type: 'Feature',
      properties: { index },
      geometry: {
        type: 'Point',
        coordinates: pt
      }
    }))
  };
}

function ensureNativeOverlayLayers(map: maplibregl.Map) {
  if (!map.getSource(GEOFENCE_SOURCE_ID)) {
    map.addSource(GEOFENCE_SOURCE_ID, {
      type: 'geojson',
      data: { type: 'FeatureCollection', features: [] }
    });
  }
  if (!map.getLayer(GEOFENCE_FILL_LAYER_ID)) {
    map.addLayer({
      id: GEOFENCE_FILL_LAYER_ID,
      type: 'fill',
      source: GEOFENCE_SOURCE_ID,
      paint: {
        'fill-color': ['coalesce', ['get', 'fillColor'], '#f94119'],
        'fill-opacity': 0.16
      }
    });
  }
  if (!map.getLayer(GEOFENCE_LINE_LAYER_ID)) {
    map.addLayer({
      id: GEOFENCE_LINE_LAYER_ID,
      type: 'line',
      source: GEOFENCE_SOURCE_ID,
      paint: {
        'line-color': ['coalesce', ['get', 'lineColor'], '#c72e0c'],
        'line-width': 2,
        'line-opacity': 0.85
      }
    });
  }

  if (!map.getSource(CORRIDOR_SOURCE_ID)) {
    map.addSource(CORRIDOR_SOURCE_ID, {
      type: 'geojson',
      data: { type: 'FeatureCollection', features: [] }
    });
  }
  if (!map.getLayer(CORRIDOR_HALO_LAYER_ID)) {
    map.addLayer({
      id: CORRIDOR_HALO_LAYER_ID,
      type: 'line',
      source: CORRIDOR_SOURCE_ID,
      layout: { 'line-join': 'round', 'line-cap': 'round' },
      paint: {
        'line-color': '#f94119',
        'line-width': 11,
        'line-opacity': 0.2
      }
    });
  }
  if (!map.getLayer(CORRIDOR_LINE_LAYER_ID)) {
    map.addLayer({
      id: CORRIDOR_LINE_LAYER_ID,
      type: 'line',
      source: CORRIDOR_SOURCE_ID,
      layout: { 'line-join': 'round', 'line-cap': 'round' },
      paint: {
        'line-color': '#f94119',
        'line-width': 4.5,
        'line-opacity': 0.95
      }
    });
  }

  if (!map.getSource(DRAFT_POLY_SOURCE_ID)) {
    map.addSource(DRAFT_POLY_SOURCE_ID, {
      type: 'geojson',
      data: { type: 'FeatureCollection', features: [] }
    });
  }
  if (!map.getLayer(DRAFT_POLY_FILL_LAYER_ID)) {
    map.addLayer({
      id: DRAFT_POLY_FILL_LAYER_ID,
      type: 'fill',
      source: DRAFT_POLY_SOURCE_ID,
      paint: {
        'fill-color': '#f94119',
        'fill-opacity': 0.2
      }
    });
  }
  if (!map.getLayer(DRAFT_POLY_LINE_LAYER_ID)) {
    map.addLayer({
      id: DRAFT_POLY_LINE_LAYER_ID,
      type: 'line',
      source: DRAFT_POLY_SOURCE_ID,
      paint: {
        'line-color': '#f94119',
        'line-width': 2.5,
        'line-dasharray': [2, 2]
      }
    });
  }

  if (!map.getSource(DRAFT_PTS_SOURCE_ID)) {
    map.addSource(DRAFT_PTS_SOURCE_ID, {
      type: 'geojson',
      data: { type: 'FeatureCollection', features: [] }
    });
  }
  if (!map.getLayer(DRAFT_PTS_LAYER_ID)) {
    map.addLayer({
      id: DRAFT_PTS_LAYER_ID,
      type: 'circle',
      source: DRAFT_PTS_SOURCE_ID,
      paint: {
        'circle-radius': 6,
        'circle-color': '#fffdfb',
        'circle-stroke-color': '#f94119',
        'circle-stroke-width': 2.5
      }
    });
  }
}

interface MarkerEntry {
  marker: maplibregl.Marker;
  pin: HTMLSpanElement;
  dot: HTMLSpanElement;
  label: HTMLSpanElement;
}

function LiveTrackingMapCanvas({
  trips,
  geofences = [],
  drawingGeofenceMode = false,
  onSaveDrawnGeofence,
  onCancelDrawing,
  mapFocusTarget,
  selectedTripId,
  onSelectTrip,
  heightClassName = 'h-[440px]',
  fullBleed = false,
  default3D = true,
  showTopControls = true
}: LiveTrackingMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markersRef = useRef<Map<number, MarkerEntry>>(new Map());
  const onSelectTripRef = useRef(onSelectTrip);
  const hasFittedRef = useRef(false);
  const usedRasterFallbackRef = useRef(false);

  onSelectTripRef.current = onSelectTrip;

  const [styleVersion, setStyleVersion] = useState(0);
  const [mapReady, setMapReady] = useState(false);
  const [autoFollow, setAutoFollow] = useState(true);
  const [is3D, setIs3D] = useState(default3D);
  const [draftVertices, setDraftVertices] = useState<[number, number][]>([]);
  const [draftName, setDraftName] = useState('');
  const [draftZoneType, setDraftZoneType] = useState<GeofenceZoneType>('WAREHOUSE');
  const [savingDraft, setSavingDraft] = useState(false);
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
        style: FLOW_3D_VECTOR_STYLE_URL,
        center: DEFAULT_MAP_CENTER,
        zoom: DEFAULT_MAP_ZOOM,
        pitch: default3D ? DEFAULT_3D_PITCH : 0,
        bearing: default3D ? DEFAULT_3D_BEARING : 0,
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

    map.addControl(
      new maplibregl.NavigationControl({ visualizePitch: true }),
      fullBleed ? 'bottom-left' : 'top-right'
    );

    map.on('style.load', () => {
      ensure3DBuildingsLayer(map);
      ensureNativeOverlayLayers(map);
      setMapReady(true);
      setStyleVersion((v) => v + 1);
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
          // Ignore fallback errors
        }
      }
    });

    mapRef.current = map;
    const markers = markersRef.current;

    return () => {
      canvas.removeEventListener('webglcontextlost', handleContextLost);
      markers.forEach((entry) => entry.marker.remove());
      markers.clear();
      try {
        map.remove();
      } catch {
        // Ignore cleanup errors
      }
      mapRef.current = null;
      hasFittedRef.current = false;
      setMapReady(false);
    };
  }, [fallbackReason, default3D, fullBleed]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;
    map.easeTo({
      pitch: is3D ? DEFAULT_3D_PITCH : 0,
      bearing: is3D ? DEFAULT_3D_BEARING : 0,
      duration: 450
    });
  }, [is3D, mapReady, fallbackReason]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    if (!drawingGeofenceMode) {
      map.getCanvas().style.cursor = '';
      setDraftVertices([]);
      return;
    }

    map.getCanvas().style.cursor = 'crosshair';
    const handleClick = (ev: maplibregl.MapMouseEvent) => {
      const point: [number, number] = [
        Number(ev.lngLat.lng.toFixed(5)),
        Number(ev.lngLat.lat.toFixed(5))
      ];
      setDraftVertices((prev) => [...prev, point]);
    };
    map.on('click', handleClick);
    return () => {
      map.off('click', handleClick);
      map.getCanvas().style.cursor = '';
    };
  }, [drawingGeofenceMode, mapReady, fallbackReason]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason || !mapFocusTarget) return;
    map.easeTo({
      center: [mapFocusTarget.longitude, mapFocusTarget.latitude],
      zoom: Math.max(map.getZoom(), mapFocusTarget.zoom ?? 13.5),
      pitch: is3D ? DEFAULT_3D_PITCH : 0,
      duration: 550
    });
  }, [mapFocusTarget, mapReady, fallbackReason, is3D]);

  const activeGeofences = useMemo(
    () =>
      (Array.isArray(geofences) ? geofences : []).filter(
        (g) => g && g.active && Array.isArray(g.polygon) && g.polygon.length >= 3
      ),
    [geofences]
  );

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    ensureNativeOverlayLayers(map);

    const geofenceSource = map.getSource(GEOFENCE_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    geofenceSource?.setData(buildGeofenceCollection(activeGeofences));

    const corridorSource = map.getSource(CORRIDOR_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    corridorSource?.setData(buildCorridorCollection(Array.isArray(trips) ? trips : []));

    const draftPolySource = map.getSource(DRAFT_POLY_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    draftPolySource?.setData(buildDraftPolygonCollection(draftVertices));

    const draftPtsSource = map.getSource(DRAFT_PTS_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    draftPtsSource?.setData(buildDraftPointsCollection(draftVertices));
  }, [mapReady, styleVersion, fallbackReason, activeGeofences, trips, draftVertices]);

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
    markersRef.current.forEach((entry, id) => {
      if (!activeIds.has(id)) {
        entry.marker.remove();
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
      const signalDotColor =
        signal.state === 'stale'
          ? 'var(--color-diorama-amber)'
          : signal.state === 'no-signal'
            ? 'var(--color-diorama-danger)'
            : 'var(--color-diorama-coral)';

      let entry = markersRef.current.get(trip.id);
      if (!entry) {
        const root = document.createElement('button');
        root.type = 'button';
        root.title = `${trip.code} • ${trip.vehiclePlate} • ${trip.driverUsername}`;
        root.className =
          'flex flex-col items-center gap-1.5 bg-transparent p-0 cursor-pointer';
        root.addEventListener('click', () => {
          onSelectTripRef.current?.(trip.id);
        });

        // Floating Espresso Ink telemetry capsule (matches mockup "● B 9101 FLW · 64 km/h")
        const capsule = document.createElement('span');
        capsule.className =
          'diorama-dark-pill inline-flex items-center gap-1.5 whitespace-nowrap px-2.5 py-1 text-xs font-semibold';

        const dot = document.createElement('span');
        dot.className = 'h-2 w-2 rounded-full';
        capsule.appendChild(dot);

        const label = document.createElement('span');
        label.className = 'diorama-mono';
        capsule.appendChild(label);

        // Ceramic circular directional pin with Persimmon Coral core
        const pin = document.createElement('span');
        pin.className =
          'flex h-8 w-8 items-center justify-center rounded-full border-2 border-diorama-surface bg-diorama-coral text-xs font-extrabold text-diorama-surface shadow-md';
        pin.textContent = '▲';

        root.appendChild(capsule);
        root.appendChild(pin);

        const marker = new maplibregl.Marker({ element: root, anchor: 'bottom' })
          .setLngLat([lng, lat])
          .addTo(map);
        entry = { marker, pin, dot, label };
        markersRef.current.set(trip.id, entry);
      }

      entry.dot.style.backgroundColor = signalDotColor;
      entry.label.textContent = `${trip.vehiclePlate} · ${trip.etaMinutes}m`;
      entry.pin.style.transform = isSelected ? 'scale(1.15)' : 'scale(1)';
      entry.marker.setLngLat([lng, lat]);
    });

    if (activeWithCoords.length > 0 && (!hasFittedRef.current || autoFollow)) {
      if (selectedTripId) {
        const target = activeWithCoords.find((t) => t.id === selectedTripId);
        if (target && target.longitude !== null && target.latitude !== null) {
          map.easeTo({
            center: [target.longitude, target.latitude],
            zoom: Math.max(map.getZoom(), 14.2),
            pitch: is3D ? DEFAULT_3D_PITCH : 0,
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
            map.jumpTo({
              center: [only.longitude, only.latitude],
              zoom: 14.2,
              pitch: is3D ? DEFAULT_3D_PITCH : 0,
              bearing: is3D ? DEFAULT_3D_BEARING : 0
            });
          }
        } else {
          map.fitBounds(bounds, { padding: 72, maxZoom: 14.5 });
        }
        hasFittedRef.current = true;
      }
    }
  }, [mapReady, trips, selectedTripId, autoFollow, fallbackReason, is3D]);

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
    <div
      className={
        fullBleed
          ? `relative w-full overflow-hidden bg-diorama-canvas ${heightClassName}`
          : `diorama-card relative overflow-hidden ${heightClassName}`
      }
    >
      <div ref={containerRef} className="h-full w-full" />

      {!mapReady && (
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-diorama-canvas/85 text-xs font-semibold text-diorama-muted">
          Loading 3D corridor diorama…
        </div>
      )}

      {showTopControls && (
        <div
          className={`diorama-pill absolute z-10 flex w-fit flex-wrap items-center gap-2 px-3 py-1.5 text-xs ${
            fullBleed ? 'bottom-5 left-20 hidden sm:flex' : 'left-3 top-3'
          }`}
        >
          <span className="inline-flex items-center gap-1.5 font-semibold text-diorama-ink">
            <span className="h-2 w-2 rounded-full bg-diorama-coral" /> Live
          </span>
          <span className="inline-flex items-center gap-1.5 font-semibold text-diorama-amber">
            <span className="h-2 w-2 rounded-full bg-diorama-amber" /> Stale
          </span>
          <button
            type="button"
            onClick={() => setIs3D((v) => !v)}
            className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${
              is3D
                ? 'bg-diorama-ink text-diorama-surface'
                : 'bg-diorama-canvas text-diorama-muted hover:text-diorama-ink'
            }`}
          >
            {is3D ? '3D Diorama' : '2D Flat'}
          </button>
          <button
            type="button"
            onClick={() => setAutoFollow((v) => !v)}
            className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${
              autoFollow
                ? 'bg-diorama-apricot text-diorama-coral-ink'
                : 'bg-diorama-canvas text-diorama-muted hover:text-diorama-ink'
            }`}
          >
            {autoFollow ? 'Auto-follow' : 'Free pan'}
          </button>
        </div>
      )}

      {drawingGeofenceMode && (
        <div className="diorama-float absolute bottom-4 left-4 right-4 z-20 mx-auto max-w-2xl p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="text-xs font-bold text-diorama-ink">
              Draw PostGIS Geofence Polygon{' '}
              <span className="diorama-mono font-normal text-diorama-muted">
                ({draftVertices.length} point{draftVertices.length === 1 ? '' : 's'} — click map to
                add vertices, min 3)
              </span>
            </div>
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                disabled={draftVertices.length === 0}
                onClick={() => setDraftVertices((prev) => prev.slice(0, -1))}
                className="diorama-control border border-diorama-border bg-diorama-canvas px-2.5 py-1 text-xs font-semibold text-diorama-ink hover:bg-diorama-apricot disabled:opacity-40"
              >
                Undo
              </button>
              <button
                type="button"
                onClick={() => {
                  setDraftVertices([]);
                  setDraftName('');
                  onCancelDrawing?.();
                }}
                className="diorama-control border border-diorama-border bg-diorama-surface px-2.5 py-1 text-xs font-semibold text-diorama-muted hover:text-diorama-ink"
              >
                Cancel
              </button>
            </div>
          </div>

          <div className="mt-2.5 flex flex-wrap items-center gap-2">
            <input
              type="text"
              value={draftName}
              onChange={(e) => setDraftName(e.target.value)}
              placeholder="Geofence name (e.g. Karawang Hub)"
              className="diorama-control min-w-[180px] flex-1 border border-diorama-border bg-diorama-canvas px-3 py-1.5 text-xs text-diorama-ink"
            />
            <select
              aria-label="Geofence zone type"
              value={draftZoneType}
              onChange={(e) => setDraftZoneType(e.target.value as GeofenceZoneType)}
              className="diorama-control border border-diorama-border bg-diorama-canvas px-3 py-1.5 text-xs text-diorama-ink"
            >
              <option value="WAREHOUSE">WAREHOUSE</option>
              <option value="HUB">HUB</option>
              <option value="COLD_STORAGE">COLD_STORAGE</option>
              <option value="RESTRICTED">RESTRICTED</option>
            </select>
            <button
              type="button"
              disabled={savingDraft || draftVertices.length < 3 || !draftName.trim()}
              onClick={async () => {
                if (!onSaveDrawnGeofence || draftVertices.length < 3 || !draftName.trim()) {
                  return;
                }
                setSavingDraft(true);
                try {
                  await onSaveDrawnGeofence({
                    name: draftName.trim(),
                    zoneType: draftZoneType,
                    polygon: [...draftVertices, draftVertices[0]!]
                  });
                  setDraftVertices([]);
                  setDraftName('');
                } finally {
                  setSavingDraft(false);
                }
              }}
              className="rounded-full bg-diorama-ink px-4 py-1.5 text-xs font-bold text-diorama-surface hover:bg-diorama-ink-soft disabled:opacity-50"
            >
              {savingDraft ? 'Saving…' : 'Save Geofence'}
            </button>
          </div>
        </div>
      )}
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
