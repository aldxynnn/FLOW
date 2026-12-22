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
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
  FLOW_MAP_STYLE,
  FLOW_VECTOR_STYLE_URL,
  applyCeramicMapStyle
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
  /** Recorded GPS trail `[lng, lat][]` for the currently focused trip. */
  selectedTripCoordinates?: [number, number][];
  onSelectTrip?: (tripId: number) => void;
  heightClassName?: string;
  fullBleed?: boolean;
  showTopControls?: boolean;
}

const GEOFENCE_SOURCE_ID = 'flow-postgis-geofences-src';
const GEOFENCE_FILL_LAYER_ID = 'flow-postgis-geofences-fill';
const GEOFENCE_LINE_LAYER_ID = 'flow-postgis-geofences-line';

const TRAIL_SOURCE_ID = 'flow-recorded-trail-src';
const TRAIL_HALO_LAYER_ID = 'flow-recorded-trail-halo';
const TRAIL_LINE_LAYER_ID = 'flow-recorded-trail-line';

const GUIDE_SOURCE_ID = 'flow-destination-guide-src';
const GUIDE_LINE_LAYER_ID = 'flow-destination-guide-line';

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
 * Draws the real recorded GPS trajectory for the selected trip (never fabricated coordinates).
 */
function buildRecordedTrailCollection(coords: [number, number][]): GeoJsonData {
  if (coords.length < 2) {
    return { type: 'FeatureCollection', features: [] };
  }
  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: {},
        geometry: {
          type: 'LineString',
          coordinates: coords
        }
      }
    ]
  };
}

/**
 * Draws a subtle dashed straight-line bearing guide ONLY when real destination coordinates exist.
 */
function buildDestinationGuideCollection(trip: TripResponse | null): GeoJsonData {
  if (!trip) return { type: 'FeatureCollection', features: [] };
  const hasDest =
    typeof trip.destinationLatitude === 'number' &&
    typeof trip.destinationLongitude === 'number';
  if (!hasDest) return { type: 'FeatureCollection', features: [] };

  const hasCurrent =
    typeof trip.latitude === 'number' && typeof trip.longitude === 'number';
  const hasOrigin =
    typeof trip.originLatitude === 'number' &&
    typeof trip.originLongitude === 'number';

  const startCoord: [number, number] | null = hasCurrent
    ? [trip.longitude!, trip.latitude!]
    : hasOrigin
      ? [trip.originLongitude!, trip.originLatitude!]
      : null;

  if (!startCoord || trip.status === 'COMPLETED' || trip.status === 'CANCELLED') {
    return { type: 'FeatureCollection', features: [] };
  }

  return {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: {},
        geometry: {
          type: 'LineString',
          coordinates: [startCoord, [trip.destinationLongitude!, trip.destinationLatitude!]]
        }
      }
    ]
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

  if (!map.getSource(GUIDE_SOURCE_ID)) {
    map.addSource(GUIDE_SOURCE_ID, {
      type: 'geojson',
      data: { type: 'FeatureCollection', features: [] }
    });
  }
  if (!map.getLayer(GUIDE_LINE_LAYER_ID)) {
    map.addLayer({
      id: GUIDE_LINE_LAYER_ID,
      type: 'line',
      source: GUIDE_SOURCE_ID,
      layout: { 'line-join': 'round', 'line-cap': 'round' },
      paint: {
        'line-color': '#463f3a',
        'line-width': 2,
        'line-opacity': 0.55,
        'line-dasharray': [2.5, 2.5]
      }
    });
  }

  if (!map.getSource(TRAIL_SOURCE_ID)) {
    map.addSource(TRAIL_SOURCE_ID, {
      type: 'geojson',
      data: { type: 'FeatureCollection', features: [] }
    });
  }
  if (!map.getLayer(TRAIL_HALO_LAYER_ID)) {
    map.addLayer({
      id: TRAIL_HALO_LAYER_ID,
      type: 'line',
      source: TRAIL_SOURCE_ID,
      layout: { 'line-join': 'round', 'line-cap': 'round' },
      paint: {
        'line-color': '#f94119',
        'line-width': 10,
        'line-opacity': 0.18
      }
    });
  }
  if (!map.getLayer(TRAIL_LINE_LAYER_ID)) {
    map.addLayer({
      id: TRAIL_LINE_LAYER_ID,
      type: 'line',
      source: TRAIL_SOURCE_ID,
      layout: { 'line-join': 'round', 'line-cap': 'round' },
      paint: {
        'line-color': '#f94119',
        'line-width': 4,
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

function createEndpointMarkerEl(
  badge: 'A' | 'B',
  label: string,
  tone: 'origin' | 'destination'
): HTMLDivElement {
  const wrap = document.createElement('div');
  wrap.className = 'flex flex-col items-center gap-1 pointer-events-none';

  const tag = document.createElement('span');
  tag.className =
    'max-w-[160px] truncate rounded-full border border-diorama-border bg-diorama-surface/95 px-2.5 py-0.5 text-xs font-bold text-diorama-ink shadow-sm';
  tag.textContent = label;

  const pin = document.createElement('span');
  pin.className =
    tone === 'origin'
      ? 'flex h-7 w-7 items-center justify-center rounded-full border-2 border-diorama-surface bg-diorama-mint text-xs font-extrabold text-diorama-surface shadow-md'
      : 'flex h-7 w-7 items-center justify-center rounded-full border-2 border-diorama-surface bg-diorama-ink text-xs font-extrabold text-diorama-surface shadow-md';
  pin.textContent = badge;

  wrap.appendChild(tag);
  wrap.appendChild(pin);
  return wrap;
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
  selectedTripCoordinates = [],
  onSelectTrip,
  heightClassName = 'h-[440px]',
  fullBleed = false,
  showTopControls = true
}: LiveTrackingMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markersRef = useRef<Map<number, MarkerEntry>>(new Map());
  const originMarkerRef = useRef<maplibregl.Marker | null>(null);
  const destMarkerRef = useRef<maplibregl.Marker | null>(null);
  const onSelectTripRef = useRef(onSelectTrip);
  const hasFittedRef = useRef(false);
  const usedRasterFallbackRef = useRef(false);

  onSelectTripRef.current = onSelectTrip;

  const [styleVersion, setStyleVersion] = useState(0);
  const [mapReady, setMapReady] = useState(false);
  const [autoFollow, setAutoFollow] = useState(true);
  const [draftVertices, setDraftVertices] = useState<[number, number][]>([]);
  const [draftName, setDraftName] = useState('');
  const [draftZoneType, setDraftZoneType] = useState<GeofenceZoneType>('WAREHOUSE');
  const [savingDraft, setSavingDraft] = useState(false);
  const [fallbackReason, setFallbackReason] = useState<string | null>(() => {
    const capability = detectWebGLCapability();
    return capability.supported ? null : capability.reason ?? 'WebGL unavailable';
  });

  const selectedTrip = useMemo(() => {
    if (!Array.isArray(trips) || trips.length === 0) return null;
    if (selectedTripId !== null && selectedTripId !== undefined) {
      return trips.find((t) => t.id === selectedTripId) ?? null;
    }
    return trips.find((t) => t.status === 'IN_PROGRESS') ?? trips[0] ?? null;
  }, [trips, selectedTripId]);

  useEffect(() => {
    if (fallbackReason) return;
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
      new maplibregl.NavigationControl({ showCompass: false }),
      fullBleed ? 'bottom-left' : 'top-right'
    );

    map.on('style.load', () => {
      applyCeramicMapStyle(map);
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
      originMarkerRef.current?.remove();
      originMarkerRef.current = null;
      destMarkerRef.current?.remove();
      destMarkerRef.current = null;
      try {
        map.remove();
      } catch {
        // Ignore cleanup errors
      }
      mapRef.current = null;
      hasFittedRef.current = false;
      setMapReady(false);
    };
  }, [fallbackReason, fullBleed]);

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
      duration: 500
    });
  }, [mapFocusTarget, mapReady, fallbackReason]);

  const activeGeofences = useMemo(
    () =>
      (Array.isArray(geofences) ? geofences : []).filter(
        (g) => g && g.active && Array.isArray(g.polygon) && g.polygon.length >= 3
      ),
    [geofences]
  );

  // Sync Geofences, Real Recorded GPS Trail, Real Destination Guide, and Draft Polygon
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    ensureNativeOverlayLayers(map);

    const geofenceSource = map.getSource(GEOFENCE_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    geofenceSource?.setData(buildGeofenceCollection(activeGeofences));

    const trailSource = map.getSource(TRAIL_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    trailSource?.setData(buildRecordedTrailCollection(selectedTripCoordinates));

    const guideSource = map.getSource(GUIDE_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    guideSource?.setData(buildDestinationGuideCollection(selectedTrip));

    const draftPolySource = map.getSource(DRAFT_POLY_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    draftPolySource?.setData(buildDraftPolygonCollection(draftVertices));

    const draftPtsSource = map.getSource(DRAFT_PTS_SOURCE_ID) as
      | maplibregl.GeoJSONSource
      | undefined;
    draftPtsSource?.setData(buildDraftPointsCollection(draftVertices));
  }, [
    mapReady,
    styleVersion,
    fallbackReason,
    activeGeofences,
    selectedTrip,
    selectedTripCoordinates,
    draftVertices
  ]);

  // Real Origin (A) & Destination (B) pins for the focused trip (only when coordinates exist)
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    originMarkerRef.current?.remove();
    originMarkerRef.current = null;
    destMarkerRef.current?.remove();
    destMarkerRef.current = null;

    if (!selectedTrip) return;

    if (
      typeof selectedTrip.originLatitude === 'number' &&
      typeof selectedTrip.originLongitude === 'number'
    ) {
      const originLabel = selectedTrip.origin.split(',')[0]?.trim() || 'Origin';
      originMarkerRef.current = new maplibregl.Marker({
        element: createEndpointMarkerEl('A', originLabel, 'origin'),
        anchor: 'bottom'
      })
        .setLngLat([selectedTrip.originLongitude, selectedTrip.originLatitude])
        .addTo(map);
    }

    if (
      typeof selectedTrip.destinationLatitude === 'number' &&
      typeof selectedTrip.destinationLongitude === 'number'
    ) {
      const destLabel =
        selectedTrip.destination.split(',')[0]?.trim() || 'Destination';
      destMarkerRef.current = new maplibregl.Marker({
        element: createEndpointMarkerEl('B', destLabel, 'destination'),
        anchor: 'bottom'
      })
        .setLngLat([
          selectedTrip.destinationLongitude,
          selectedTrip.destinationLatitude
        ])
        .addTo(map);
    }
  }, [mapReady, fallbackReason, selectedTrip]);

  // Live Vehicle Markers + Smart Viewport Framing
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
    let boundsCount = 0;

    activeWithCoords.forEach((trip) => {
      const lng = trip.longitude as number;
      const lat = trip.latitude as number;
      bounds.extend([lng, lat]);
      boundsCount++;

      const signal = getGpsSignalStatus(trip, nowMs);
      const isSelected = trip.id === selectedTripId;
      const signalDotColor =
        signal.state === 'stale'
          ? 'var(--color-diorama-amber)'
          : signal.state === 'no-signal'
            ? 'var(--color-diorama-danger)'
            : 'var(--color-diorama-mint)';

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

        const capsule = document.createElement('span');
        capsule.className =
          'diorama-dark-pill inline-flex items-center gap-1.5 whitespace-nowrap px-2.5 py-1 text-xs font-semibold';

        const dot = document.createElement('span');
        dot.className = 'h-2 w-2 rounded-full';
        capsule.appendChild(dot);

        const label = document.createElement('span');
        label.className = 'diorama-mono';
        capsule.appendChild(label);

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
      entry.label.textContent =
        trip.etaMinutes > 0
          ? `${trip.vehiclePlate} · ETA ${trip.etaMinutes}m`
          : trip.vehiclePlate;
      entry.pin.style.transform = isSelected ? 'scale(1.12)' : 'scale(1)';
      entry.marker.setLngLat([lng, lat]);
    });

    if (selectedTrip) {
      if (
        typeof selectedTrip.originLatitude === 'number' &&
        typeof selectedTrip.originLongitude === 'number'
      ) {
        bounds.extend([selectedTrip.originLongitude, selectedTrip.originLatitude]);
        boundsCount++;
      }
      if (
        typeof selectedTrip.destinationLatitude === 'number' &&
        typeof selectedTrip.destinationLongitude === 'number'
      ) {
        bounds.extend([
          selectedTrip.destinationLongitude,
          selectedTrip.destinationLatitude
        ]);
        boundsCount++;
      }
    }

    if (boundsCount > 0 && (!hasFittedRef.current || autoFollow)) {
      if (!hasFittedRef.current) {
        if (boundsCount === 1 && activeWithCoords[0]) {
          map.jumpTo({
            center: [
              activeWithCoords[0].longitude as number,
              activeWithCoords[0].latitude as number
            ],
            zoom: 13
          });
        } else {
          map.fitBounds(bounds, {
            padding: { top: 96, bottom: 80, left: 80, right: 80 },
            maxZoom: 13.5,
            duration: 0
          });
        }
        hasFittedRef.current = true;
      } else if (selectedTripId) {
        const target = activeWithCoords.find((t) => t.id === selectedTripId);
        if (target && target.longitude !== null && target.latitude !== null) {
          map.easeTo({
            center: [target.longitude, target.latitude],
            duration: 450
          });
        }
      }
    }
  }, [mapReady, trips, selectedTrip, selectedTripId, autoFollow, fallbackReason]);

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
          Loading live fleet map…
        </div>
      )}

      {showTopControls && (
        <div
          className={`diorama-pill absolute z-10 flex w-fit max-w-[calc(100%-56px)] flex-wrap items-center gap-2.5 px-3 py-1.5 text-xs ${
            fullBleed ? 'bottom-5 left-20 hidden sm:flex' : 'left-3 top-3'
          }`}
        >
          <span className="inline-flex items-center gap-1.5 font-semibold text-diorama-ink">
            <span className="h-2 w-2 rounded-full bg-diorama-mint" /> Origin (A)
          </span>
          <span className="inline-flex items-center gap-1.5 font-semibold text-diorama-ink">
            <span className="h-2 w-2 rounded-full bg-diorama-coral" /> GPS Trail
          </span>
          <span className="inline-flex items-center gap-1.5 font-semibold text-diorama-ink">
            <span className="h-2 w-2 rounded-full bg-diorama-ink" /> Destination (B)
          </span>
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
              Draw Geofence Area{' '}
              <span className="diorama-mono font-normal text-diorama-muted">
                ({draftVertices.length} point{draftVertices.length === 1 ? '' : 's'} — click map to
                add corners, min 3)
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
