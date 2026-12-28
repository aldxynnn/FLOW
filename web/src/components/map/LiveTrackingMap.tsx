import { useEffect, useMemo, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import type { GeofenceResponse, GeofenceZoneType, TripResponse } from '../../api/types';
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
}

const GEOFENCE_SOURCE_ID = 'flow-postgis-geofences-src';
const GEOFENCE_FILL_LAYER_ID = 'flow-postgis-geofences-fill';
const GEOFENCE_LINE_LAYER_ID = 'flow-postgis-geofences-line';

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
      return { fill: '#0284c7', line: '#0369a1' };
    case 'HUB':
      return { fill: '#ff5618', line: '#963006' };
    case 'RESTRICTED':
      return { fill: '#b91c1c', line: '#991b1b' };
    case 'WAREHOUSE':
    default:
      return { fill: '#475569', line: '#334155' };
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
        first && last && (first[0] !== last[0] || first[1] !== last[1]) ? [...ring, first] : ring;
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
        'fill-color': ['coalesce', ['get', 'fillColor'], '#475569'],
        'fill-opacity': 0.18
      }
    });
  }
  if (!map.getLayer(GEOFENCE_LINE_LAYER_ID)) {
    map.addLayer({
      id: GEOFENCE_LINE_LAYER_ID,
      type: 'line',
      source: GEOFENCE_SOURCE_ID,
      paint: {
        'line-color': ['coalesce', ['get', 'lineColor'], '#334155'],
        'line-width': 2,
        'line-opacity': 0.9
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
        'fill-color': '#ff5618',
        'fill-opacity': 0.22
      }
    });
  }
  if (!map.getLayer(DRAFT_POLY_LINE_LAYER_ID)) {
    map.addLayer({
      id: DRAFT_POLY_LINE_LAYER_ID,
      type: 'line',
      source: DRAFT_POLY_SOURCE_ID,
      paint: {
        'line-color': '#ed4906',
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
        'circle-color': '#ffffff',
        'circle-stroke-color': '#b73904',
        'circle-stroke-width': 2
      }
    });
  }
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
  heightClassName = 'h-[440px]'
}: LiveTrackingMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markersRef = useRef<Map<number, { marker: maplibregl.Marker; badge: HTMLSpanElement }>>(
    new Map()
  );
  const onSelectTripRef = useRef(onSelectTrip);
  const hasFittedRef = useRef(false);
  const usedRasterFallbackRef = useRef(false);

  onSelectTripRef.current = onSelectTrip;

  const [styleVersion, setStyleVersion] = useState(0);
  const [mapReady, setMapReady] = useState(false);
  const [autoFollow, setAutoFollow] = useState(true);
  const [is3D, setIs3D] = useState(false);
  const [draftVertices, setDraftVertices] = useState<[number, number][]>([]);
  const [draftName, setDraftName] = useState('');
  const [draftZoneType, setDraftZoneType] = useState<GeofenceZoneType>('WAREHOUSE');
  const [savingDraft, setSavingDraft] = useState(false);
  const [fallbackReason, setFallbackReason] = useState<string | null>(() => {
    const capability = detectWebGLCapability();
    return capability.supported ? null : (capability.reason ?? 'WebGL unavailable');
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
        pitch: 0,
        bearing: 0,
        attributionControl: { compact: true }
      });
    } catch (err) {
      setFallbackReason(err instanceof Error ? err.message : 'Failed to initialize WebGL map');
      return;
    }

    const canvas = map.getCanvas();
    const handleContextLost = (event: Event) => {
      event.preventDefault();
      setFallbackReason('WebGL context was lost');
    };
    canvas.addEventListener('webglcontextlost', handleContextLost);

    map.addControl(new maplibregl.NavigationControl({ visualizePitch: true }), 'top-right');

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
      zoom: Math.max(map.getZoom(), mapFocusTarget.zoom ?? 12.5),
      duration: 550
    });
  }, [mapFocusTarget, mapReady, fallbackReason]);

  const previousFocus = useRef(mapFocusTarget);
  useEffect(() => {
    if (previousFocus.current && !mapFocusTarget) hasFittedRef.current = false;
    previousFocus.current = mapFocusTarget;
  }, [mapFocusTarget]);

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
      maplibregl.GeoJSONSource | undefined;
    geofenceSource?.setData(buildGeofenceCollection(activeGeofences));

    const draftPolySource = map.getSource(DRAFT_POLY_SOURCE_ID) as
      maplibregl.GeoJSONSource | undefined;
    draftPolySource?.setData(buildDraftPolygonCollection(draftVertices));

    const draftPtsSource = map.getSource(DRAFT_PTS_SOURCE_ID) as
      maplibregl.GeoJSONSource | undefined;
    draftPtsSource?.setData(buildDraftPointsCollection(draftVertices));
  }, [mapReady, styleVersion, fallbackReason, activeGeofences, draftVertices]);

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
      const color =
        signal.state === 'stale' ? '#9a5800' : signal.state === 'no-signal' ? '#b42318' : '#026aa2';

      let entry = markersRef.current.get(trip.id);
      if (!entry) {
        // Keep MapLibre's root element transform untouched; apply visual scale on inner badge only.
        const root = document.createElement('button');
        root.type = 'button';
        root.title = `${trip.code} • ${trip.driverUsername}`;
        root.className = 'flex h-10 items-center justify-center bg-transparent p-0 cursor-pointer';
        root.addEventListener('click', () => {
          onSelectTripRef.current?.(trip.id);
        });

        const badge = document.createElement('span');
        badge.className = 'fleet-marker transition-transform hover:scale-110';
        root.appendChild(badge);

        const marker = new maplibregl.Marker({ element: root, offset: [0, -18] })
          .setLngLat([lng, lat])
          .setPopup(
            new maplibregl.Popup({ offset: 14 }).setText(
              `${trip.code} (${trip.vehiclePlate}) — ${trip.driverUsername}`
            )
          )
          .addTo(map);
        entry = { marker, badge };
        markersRef.current.set(trip.id, entry);
      }

      entry.badge.style.setProperty('--gps', color);
      entry.badge.parentElement?.setAttribute('aria-label', trip.code + ' · ' + signal.label);
      entry.badge.style.transform = isSelected ? 'scale(1.2)' : 'scale(1)';
      entry.badge.textContent = trip.code;
      entry.marker.setLngLat([lng, lat]);
    });

    if (mapFocusTarget && !selectedTripId) return;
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
      const fitFleet = () => {
        map.fitBounds(bounds, {
          padding: { top: 100, bottom: 80, left: 65, right: 65 },
          maxZoom: 14,
          duration: 0
        });
      };
      if (!hasFittedRef.current) {
        if (activeWithCoords.length === 1) {
          const only = activeWithCoords[0];
          if (only && only.longitude !== null && only.latitude !== null) {
            map.jumpTo({ center: [only.longitude, only.latitude], zoom: 13 });
          }
        } else {
          fitFleet();
        }
        hasFittedRef.current = true;
      }
      if (autoFollow && activeWithCoords.length > 1 && !mapFocusTarget && !drawingGeofenceMode) {
        map.on('resize', fitFleet);
        return () => {
          map.off('resize', fitFleet);
        };
      }
    }
  }, [
    mapReady,
    trips,
    selectedTripId,
    autoFollow,
    fallbackReason,
    mapFocusTarget,
    drawingGeofenceMode
  ]);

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
          Loading live fleet map…
        </div>
      )}

      <div className="absolute bottom-7 left-3 flex flex-wrap items-center gap-3 rounded-lg border border-flow-border bg-white px-3 py-2 text-[11px] shadow-xs">
        <span className="inline-flex items-center gap-1.5 font-medium text-flow-ink">
          <span className="h-2 w-2 rounded-full bg-sky-700" /> Live GPS
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-amber-700">
          <span className="h-2 w-2 rounded-full bg-amber-600" /> Stale
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-red-700">
          <span className="h-2 w-2 rounded-full bg-red-600" /> No signal
        </span>
      </div>
      <div className="map-controls absolute left-3 top-3 flex items-center gap-1 rounded-xl border border-flow-border bg-white p-1 text-xs shadow-xs">
        <button
          type="button"
          aria-pressed={is3D}
          onClick={() => setIs3D((v) => !v)}
          className={`rounded-lg px-2 py-0.5 font-semibold transition ${
            is3D ? 'bg-flow-ink text-white' : 'bg-flow-surface text-flow-muted hover:text-flow-ink'
          }`}
        >
          {is3D ? '3D Tilt' : '2D Flat'}
        </button>
        <button
          type="button"
          aria-pressed={autoFollow}
          onClick={() => setAutoFollow((v) => !v)}
          className={`rounded-lg px-2 py-0.5 font-semibold transition ${
            autoFollow
              ? 'bg-flow-signal-soft text-flow-signal-dark'
              : 'bg-flow-surface text-flow-muted hover:text-flow-ink'
          }`}
        >
          {autoFollow ? 'Auto-follow ON' : 'Auto-follow OFF'}
        </button>
      </div>

      {drawingGeofenceMode && (
        <div className="absolute bottom-3 left-3 right-3 z-10 rounded-xl border border-flow-signal bg-white/95 p-3 shadow-lg backdrop-blur">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="text-xs font-bold text-flow-ink">
              Draw Geofence Polygon{' '}
              <span className="font-normal text-flow-muted tabular-nums">
                ({draftVertices.length} point{draftVertices.length === 1 ? '' : 's'} — click map to
                add vertices, min 3)
              </span>
            </div>
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                disabled={draftVertices.length === 0}
                onClick={() => setDraftVertices((prev) => prev.slice(0, -1))}
                className="rounded-lg border border-flow-border bg-flow-surface px-2 py-1 text-[11px] font-medium text-flow-ink hover:bg-slate-100 disabled:opacity-40"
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
                className="rounded-lg border border-flow-border bg-white px-2 py-1 text-[11px] font-medium text-flow-muted hover:text-flow-ink"
              >
                Cancel
              </button>
            </div>
          </div>

          <div className="mt-2 flex flex-wrap items-center gap-2">
            <input
              type="text"
              value={draftName}
              onChange={(e) => setDraftName(e.target.value)}
              placeholder="Geofence name (e.g. Karawang Hub)"
              className="min-w-[180px] flex-1 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs text-flow-ink focus:border-flow-signal focus:outline-none"
            />
            <select
              aria-label="Geofence zone type"
              value={draftZoneType}
              onChange={(e) => setDraftZoneType(e.target.value as GeofenceZoneType)}
              className="rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs text-flow-ink focus:border-flow-signal focus:outline-none"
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
              className="rounded-lg bg-flow-signal px-3 py-1.5 text-xs font-semibold text-white hover:bg-flow-signal-dark disabled:opacity-50"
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
