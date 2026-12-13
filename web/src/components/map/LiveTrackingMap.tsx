import { useEffect, useMemo, useRef, useState } from 'react';
import { PolygonLayer, ScatterplotLayer } from '@deck.gl/layers';
import { MapboxOverlay } from '@deck.gl/mapbox';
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
}

type RgbaColor = [number, number, number, number];

function getGeofenceColors(zoneType: GeofenceZoneType): {
  fill: RgbaColor;
  line: RgbaColor;
} {
  switch (zoneType) {
    case 'COLD_STORAGE':
      return { fill: [2, 132, 199, 45], line: [2, 132, 199, 225] };
    case 'HUB':
      return { fill: [11, 122, 85, 45], line: [11, 122, 85, 225] };
    case 'RESTRICTED':
      return { fill: [185, 28, 28, 50], line: [185, 28, 28, 230] };
    case 'WAREHOUSE':
    default:
      return { fill: [71, 85, 105, 45], line: [51, 65, 85, 220] };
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
  const overlayRef = useRef<MapboxOverlay | null>(null);
  const markersRef = useRef<Map<number, maplibregl.Marker>>(new Map());
  const hasFittedRef = useRef(false);
  const usedRasterFallbackRef = useRef(false);

  const [mapReady, setMapReady] = useState(false);
  const [autoFollow, setAutoFollow] = useState(true);
  const [is3D, setIs3D] = useState(false);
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
      new maplibregl.NavigationControl({ visualizePitch: true }),
      'top-right'
    );

    const deckOverlay = new MapboxOverlay({
      interleaved: false,
      layers: []
    });
    map.addControl(deckOverlay as unknown as maplibregl.IControl);
    overlayRef.current = deckOverlay;

    map.on('style.load', () => {
      ensure3DBuildingsLayer(map);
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
          // Ignore fallback errors
        }
      }
    });

    mapRef.current = map;
    const markers = markersRef.current;

    return () => {
      canvas.removeEventListener('webglcontextlost', handleContextLost);
      markers.forEach((marker) => marker.remove());
      markers.clear();
      try {
        if (overlayRef.current) {
          map.removeControl(overlayRef.current as unknown as maplibregl.IControl);
          overlayRef.current.finalize();
          overlayRef.current = null;
        }
      } catch {
        // Ignore overlay teardown errors
      }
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

  const activeGeofences = useMemo(
    () =>
      (Array.isArray(geofences) ? geofences : []).filter(
        (g) => g && g.active && Array.isArray(g.polygon) && g.polygon.length >= 3
      ),
    [geofences]
  );

  useEffect(() => {
    const overlay = overlayRef.current;
    if (!overlay || !mapReady || fallbackReason) return;

    const geofenceLayer = new PolygonLayer<GeofenceResponse>({
      id: 'flow-postgis-geofences',
      data: activeGeofences,
      pickable: false,
      stroked: true,
      filled: true,
      extruded: false,
      getPolygon: (g) => g.polygon,
      getFillColor: (g) => getGeofenceColors(g.zoneType).fill,
      getLineColor: (g) => getGeofenceColors(g.zoneType).line,
      getLineWidth: 2,
      lineWidthUnits: 'pixels'
    });

    const draftRing: [number, number][] =
      draftVertices.length >= 3 ? [...draftVertices, draftVertices[0]!] : [];

    const draftPolygonLayer = new PolygonLayer<[number, number][]>({
      id: 'flow-geofence-draft-polygon',
      data: draftRing.length >= 4 ? [draftRing] : [],
      pickable: false,
      stroked: true,
      filled: true,
      getPolygon: (ring) => ring,
      getFillColor: () => [11, 122, 85, 55],
      getLineColor: () => [11, 122, 85, 240],
      getLineWidth: 2.5,
      lineWidthUnits: 'pixels'
    });

    const draftVerticesLayer = new ScatterplotLayer<[number, number]>({
      id: 'flow-geofence-draft-vertices',
      data: draftVertices,
      pickable: false,
      stroked: true,
      filled: true,
      radiusUnits: 'pixels',
      getPosition: (pt) => pt,
      getRadius: () => 6,
      getFillColor: () => [255, 255, 255, 255],
      getLineColor: () => [11, 122, 85, 255],
      lineWidthMinPixels: 2
    });

    overlay.setProps({
      layers: [geofenceLayer, draftPolygonLayer, draftVerticesLayer]
    });
  }, [mapReady, fallbackReason, activeGeofences, draftVertices]);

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
          Loading live fleet map…
        </div>
      )}

      <div className="absolute left-3 right-14 top-3 flex w-fit max-w-[calc(100%-4.25rem)] flex-wrap items-center gap-x-2 gap-y-1 rounded-lg border border-flow-border bg-white/95 px-2.5 py-1.5 text-[11px] shadow-xs backdrop-blur">
        <span className="inline-flex items-center gap-1.5 font-medium text-flow-ink">
          <span className="h-2 w-2 rounded-full bg-flow-green" /> Live GPS
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-amber-700">
          <span className="h-2 w-2 rounded-full bg-amber-600" /> Stale Signal
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-red-700">
          <span className="h-2 w-2 rounded-full bg-red-600" /> No Signal
        </span>
        <button
          type="button"
          onClick={() => setIs3D((v) => !v)}
          className={`ml-1 rounded px-2 py-0.5 font-semibold transition ${
            is3D
              ? 'bg-flow-ink text-white'
              : 'bg-flow-surface text-flow-muted hover:text-flow-ink'
          }`}
        >
          {is3D ? '3D Tilt' : '2D Flat'}
        </button>
        <button
          type="button"
          onClick={() => setAutoFollow((v) => !v)}
          className={`rounded px-2 py-0.5 font-medium transition ${
            autoFollow
              ? 'bg-flow-green-soft text-flow-green-dark'
              : 'bg-flow-surface text-flow-muted hover:text-flow-ink'
          }`}
        >
          {autoFollow ? 'Auto-follow ON' : 'Auto-follow OFF'}
        </button>
      </div>

      {drawingGeofenceMode && (
        <div className="absolute bottom-3 left-3 right-3 z-10 rounded-xl border border-flow-green bg-white/95 p-3 shadow-lg backdrop-blur">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="text-xs font-bold text-flow-ink">
              Draw Geofence Polygon{' '}
              <span className="font-normal text-flow-muted tabular-nums">
                ({draftVertices.length} point{draftVertices.length === 1 ? '' : 's'} — click
                map to add vertices, min 3)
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
              className="min-w-[180px] flex-1 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
            />
            <select
              aria-label="Geofence zone type"
              value={draftZoneType}
              onChange={(e) => setDraftZoneType(e.target.value as GeofenceZoneType)}
              className="rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1.5 text-xs text-flow-ink focus:border-flow-green focus:outline-none"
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
              className="rounded-lg bg-flow-green px-3 py-1.5 text-xs font-semibold text-white hover:bg-flow-green-dark disabled:opacity-50"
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
