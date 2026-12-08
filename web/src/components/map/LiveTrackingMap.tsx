import { useEffect, useMemo, useRef, useState } from 'react';
import { IconLayer, PathLayer, PolygonLayer, ScatterplotLayer } from '@deck.gl/layers';
import { MapboxOverlay } from '@deck.gl/mapbox';
import maplibregl from 'maplibre-gl';
import type {
  DriverBridgeSessionSnapshot,
  GeofenceResponse,
  GeofenceZoneType,
  HazardZone,
  SimVehicleSnapshot,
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
  simVehicles?: SimVehicleSnapshot[];
  bridgeSessions?: DriverBridgeSessionSnapshot[];
  hazards?: HazardZone[];
  geofences?: GeofenceResponse[];
  drawingGeofenceMode?: boolean;
  onSaveDrawnGeofence?: (payload: {
    name: string;
    zoneType: GeofenceZoneType;
    polygon: [number, number][];
  }) => Promise<void> | void;
  onCancelDrawing?: () => void;
  mapFocusTarget?: MapFocusTarget | null;
  highlightedVehicleIds?: string[];
  highlightedHazardId?: string | null;
  selectedTripId?: number | null;
  selectedSimVehicleId?: string | null;
  onSelectTrip?: (tripId: number) => void;
  onSelectSimVehicle?: (vehicleId: string) => void;
  heightClassName?: string;
}

// Crisp directional navigation arrow SVG (maskable by deck.gl IconLayer)
const VEHICLE_ARROW_ICON_URL =
  'data:image/svg+xml;charset=utf-8,' +
  encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" width="64" height="64" viewBox="0 0 64 64">' +
      '<path d="M32 6 L54 54 L32 44 L10 54 Z" fill="#ffffff" stroke="#0f172a" stroke-width="3" stroke-linejoin="round"/>' +
      '</svg>'
  );

type RgbaColor = [number, number, number, number];

function getSimVehicleColor(v: SimVehicleSnapshot): RgbaColor {
  switch (v.status) {
    case 'BROKEN_DOWN':
      return [185, 28, 28, 255]; // Crimson
    case 'REROUTED':
      return [217, 119, 6, 255]; // Amber
    case 'STALE':
      return [180, 83, 9, 235]; // Dark amber
    case 'RESCUE_EN_ROUTE':
      return [37, 99, 235, 255]; // Royal blue
    case 'IDLE':
      return [100, 116, 139, 210]; // Slate
    case 'ACTIVE':
    default:
      return v.cargoType === 'COLD_CHAIN'
        ? [2, 132, 199, 255] // Cyan for cold-chain
        : [11, 122, 85, 255]; // FLOW emerald for standard
  }
}

function getSimRouteColor(v: SimVehicleSnapshot, isSelected: boolean): RgbaColor {
  const alpha = isSelected ? 235 : 115;
  switch (v.status) {
    case 'REROUTED':
      return [217, 119, 6, isSelected ? 240 : 185];
    case 'RESCUE_EN_ROUTE':
      return [37, 99, 235, 230];
    case 'BROKEN_DOWN':
      return [185, 28, 28, 170];
    default:
      return v.cargoType === 'COLD_CHAIN'
        ? [2, 132, 199, alpha]
        : [11, 122, 85, alpha];
  }
}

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
  simVehicles = [],
  bridgeSessions = [],
  hazards = [],
  geofences = [],
  drawingGeofenceMode = false,
  onSaveDrawnGeofence,
  onCancelDrawing,
  mapFocusTarget,
  highlightedVehicleIds = [],
  highlightedHazardId = null,
  selectedTripId,
  selectedSimVehicleId,
  onSelectTrip,
  onSelectSimVehicle,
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
  const [is3D, setIs3D] = useState(true);
  const [hoveredSim, setHoveredSim] = useState<SimVehicleSnapshot | null>(null);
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
        pitch: DEFAULT_3D_PITCH,
        bearing: DEFAULT_3D_BEARING,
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
      // If the remote vector style fails (offline / firewall), fall back seamlessly to OSM raster style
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

  // Toggle 3D tactical pitch smoothly
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;
    map.easeTo({
      pitch: is3D ? DEFAULT_3D_PITCH : 0,
      bearing: is3D ? DEFAULT_3D_BEARING : 0,
      duration: 450
    });
  }, [is3D, mapReady, fallbackReason]);

  // Handle interactive map clicks when drawing a new geofence polygon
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

  // Smoothly focus map when requested by Cold-Chain Alert Feed or Geofence Manager
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason || !mapFocusTarget) return;
    map.easeTo({
      center: [mapFocusTarget.longitude, mapFocusTarget.latitude],
      zoom: Math.max(map.getZoom(), mapFocusTarget.zoom ?? 12.5),
      duration: 550
    });
  }, [mapFocusTarget, mapReady, fallbackReason]);

  // Update deck.gl 60fps layers for Digital Twin vehicles, routes, geofences, and chaos hazard polygons
  const safeSimVehicles = useMemo(
    () => (Array.isArray(simVehicles) ? simVehicles : []),
    [simVehicles]
  );
  const safeHazards = useMemo(
    () => (Array.isArray(hazards) ? hazards : []),
    [hazards]
  );
  const activeGeofences = useMemo(
    () =>
      (Array.isArray(geofences) ? geofences : []).filter(
        (g) => g && g.active && Array.isArray(g.polygon) && g.polygon.length >= 3
      ),
    [geofences]
  );
  const liveBridgeSessions = useMemo(
    () =>
      (Array.isArray(bridgeSessions) ? bridgeSessions : []).filter(
        (s) =>
          typeof s.latitude === 'number' &&
          typeof s.longitude === 'number' &&
          s.status !== 'DISCONNECTED'
      ),
    [bridgeSessions]
  );

  useEffect(() => {
    const overlay = overlayRef.current;
    if (!overlay || !mapReady || fallbackReason) return;

    const activeRouteVehicles = safeSimVehicles.filter(
      (v) => v.status !== 'IDLE' && Array.isArray(v.routeCoordinates) && v.routeCoordinates.length >= 2
    );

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

    const highlightedSet = new Set(highlightedVehicleIds);

    const hazardLayer = new PolygonLayer<HazardZone>({
      id: 'flow-chaos-hazards',
      data: safeHazards,
      pickable: true,
      stroked: true,
      filled: true,
      extruded: is3D,
      getElevation: (h) => (h.id === highlightedHazardId ? 420 : 280),
      getPolygon: (h) => h.polygon,
      getFillColor: (h) =>
        h.id === highlightedHazardId
          ? [220, 38, 38, 105]
          : h.type === 'FLOOD'
            ? [220, 38, 38, 65]
            : [180, 83, 9, 70],
      getLineColor: (h) =>
        h.id === highlightedHazardId
          ? [153, 27, 27, 255]
          : h.type === 'FLOOD'
            ? [185, 28, 28, 230]
            : [180, 83, 9, 230],
      getLineWidth: (h) => (h.id === highlightedHazardId ? 3.5 : 2),
      lineWidthUnits: 'pixels',
      updateTriggers: {
        getElevation: [highlightedHazardId],
        getFillColor: [highlightedHazardId],
        getLineColor: [highlightedHazardId],
        getLineWidth: [highlightedHazardId]
      }
    });

    const routeLayer = new PathLayer<SimVehicleSnapshot>({
      id: 'flow-sim-routes',
      data: activeRouteVehicles,
      pickable: false,
      widthUnits: 'pixels',
      rounded: true,
      getPath: (v) => v.routeCoordinates,
      getColor: (v) =>
        getSimRouteColor(v, v.id === selectedSimVehicleId || highlightedSet.has(v.id)),
      getWidth: (v) =>
        v.id === selectedSimVehicleId || highlightedSet.has(v.id)
          ? 4.5
          : v.status === 'REROUTED' || v.status === 'RESCUE_EN_ROUTE'
            ? 3.2
            : 1.8,
      updateTriggers: {
        getColor: [selectedSimVehicleId, highlightedVehicleIds],
        getWidth: [selectedSimVehicleId, highlightedVehicleIds]
      }
    });

    const ringLayer = new ScatterplotLayer<SimVehicleSnapshot>({
      id: 'flow-sim-rings',
      data: safeSimVehicles.filter(
        (v) =>
          v.id === selectedSimVehicleId ||
          highlightedSet.has(v.id) ||
          v.status === 'BROKEN_DOWN' ||
          v.status === 'RESCUE_EN_ROUTE'
      ),
      pickable: false,
      stroked: true,
      filled: true,
      radiusUnits: 'pixels',
      getPosition: (v) => [v.longitude, v.latitude],
      getRadius: (v) =>
        v.id === selectedSimVehicleId || highlightedSet.has(v.id) ? 18 : 14,
      getFillColor: (v) =>
        v.status === 'BROKEN_DOWN'
          ? [220, 38, 38, 55]
          : v.status === 'RESCUE_EN_ROUTE'
            ? [37, 99, 235, 55]
            : highlightedSet.has(v.id)
              ? [217, 119, 6, 65]
              : [11, 122, 85, 45],
      getLineColor: (v) => getSimVehicleColor(v),
      lineWidthMinPixels: 2,
      updateTriggers: {
        getRadius: [selectedSimVehicleId, highlightedVehicleIds],
        getFillColor: [highlightedVehicleIds]
      }
    });

    const iconLayer = new IconLayer<SimVehicleSnapshot>({
      id: 'flow-sim-vehicles',
      data: safeSimVehicles,
      pickable: true,
      billboard: false,
      sizeUnits: 'pixels',
      getPosition: (v) => [v.longitude, v.latitude],
      getIcon: () => ({
        url: VEHICLE_ARROW_ICON_URL,
        width: 64,
        height: 64,
        anchorY: 32,
        mask: true
      }),
      getSize: (v) =>
        v.id === selectedSimVehicleId || highlightedSet.has(v.id)
          ? 28
          : v.status === 'IDLE'
            ? 16
            : 22,
      getAngle: (v) => (360 - (v.bearing || 0)) % 360,
      getColor: (v) => getSimVehicleColor(v),
      onHover: (info) => {
        setHoveredSim((info.object as SimVehicleSnapshot | undefined) ?? null);
      },
      onClick: (info) => {
        const target = info.object as SimVehicleSnapshot | undefined;
        if (target) {
          onSelectSimVehicle?.(target.id);
        }
      },
      updateTriggers: {
        getSize: [selectedSimVehicleId, highlightedVehicleIds]
      }
    });

    const bridgeRingLayer = new ScatterplotLayer<DriverBridgeSessionSnapshot>({
      id: 'flow-bridge-phone-rings',
      data: liveBridgeSessions,
      pickable: false,
      stroked: true,
      filled: true,
      radiusUnits: 'pixels',
      getPosition: (s) => [s.longitude as number, s.latitude as number],
      getRadius: () => 18,
      getFillColor: () => [2, 132, 199, 65],
      getLineColor: () => [2, 132, 199, 255],
      lineWidthMinPixels: 2.5
    });

    const bridgeIconLayer = new IconLayer<DriverBridgeSessionSnapshot>({
      id: 'flow-bridge-phone-icons',
      data: liveBridgeSessions,
      pickable: true,
      billboard: false,
      sizeUnits: 'pixels',
      getPosition: (s) => [s.longitude as number, s.latitude as number],
      getIcon: () => ({
        url: VEHICLE_ARROW_ICON_URL,
        width: 64,
        height: 64,
        anchorY: 32,
        mask: true
      }),
      getSize: () => 26,
      getAngle: (s) => (360 - (s.heading || 0)) % 360,
      getColor: () => [2, 132, 199, 255]
    });

    overlay.setProps({
      layers: [
        geofenceLayer,
        draftPolygonLayer,
        draftVerticesLayer,
        hazardLayer,
        routeLayer,
        ringLayer,
        iconLayer,
        bridgeRingLayer,
        bridgeIconLayer
      ]
    });
  }, [
    mapReady,
    fallbackReason,
    safeSimVehicles,
    safeHazards,
    activeGeofences,
    draftVertices,
    liveBridgeSessions,
    selectedSimVehicleId,
    highlightedVehicleIds,
    highlightedHazardId,
    is3D,
    onSelectSimVehicle
  ]);

  // Focus map when a simulated vehicle is explicitly selected
  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason || !selectedSimVehicleId) return;
    const target = safeSimVehicles.find((v) => v.id === selectedSimVehicleId);
    if (!target) return;
    map.easeTo({
      center: [target.longitude, target.latitude],
      zoom: Math.max(map.getZoom(), 11.5),
      duration: 500
    });
  }, [selectedSimVehicleId, safeSimVehicles, mapReady, fallbackReason]);

  // Render real DB-backed active trips as MapLibre markers (preserving Phase 0 behavior)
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

    if (
      activeWithCoords.length > 0 &&
      safeSimVehicles.length === 0 &&
      (!hasFittedRef.current || autoFollow)
    ) {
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
  }, [
    mapReady,
    trips,
    safeSimVehicles.length,
    selectedTripId,
    autoFollow,
    onSelectTrip,
    fallbackReason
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
          Initializing 3D tactical fleet map…
        </div>
      )}

      <div className="absolute left-3 right-14 top-3 flex w-fit max-w-[calc(100%-4.25rem)] flex-wrap items-center gap-x-2 gap-y-1 rounded-lg border border-flow-border bg-white/95 px-2.5 py-1.5 text-[11px] shadow-xs backdrop-blur">
        <span className="inline-flex items-center gap-1.5 font-medium text-flow-ink">
          <span className="h-2 w-2 rounded-full bg-flow-green" /> Standard
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-sky-700">
          <span className="h-2 w-2 rounded-full bg-sky-600" /> Cold-Chain
        </span>
        <span className="inline-flex items-center gap-1.5 font-medium text-amber-700">
          <span className="h-2 w-2 rounded-full bg-amber-600" /> Reroute / Stale
        </span>
        {safeHazards.length > 0 && (
          <span className="inline-flex items-center gap-1.5 font-medium text-red-700 tabular-nums">
            <span className="h-2 w-2 rounded-full bg-red-600" /> Hazard ({safeHazards.length})
          </span>
        )}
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

      {hoveredSim && !drawingGeofenceMode && (
        <div className="pointer-events-none absolute bottom-3 left-3 max-w-xs rounded-xl border border-flow-border bg-white/95 p-3 text-xs shadow-md backdrop-blur">
          <div className="flex items-center justify-between gap-2">
            <span className="font-bold text-flow-ink">
              {hoveredSim.id} • {hoveredSim.vehiclePlate}
            </span>
            <span
              className={`rounded px-1.5 py-0.5 text-[10px] font-bold ${
                hoveredSim.cargoType === 'COLD_CHAIN'
                  ? 'bg-sky-50 text-sky-700'
                  : 'bg-flow-green-soft text-flow-green-dark'
              }`}
            >
              {hoveredSim.cargoType === 'COLD_CHAIN' ? 'COLD CHAIN' : 'STANDARD'}
            </span>
          </div>
          <div className="mt-1 text-[11px] text-flow-ink-soft">{hoveredSim.corridor}</div>
          <div className="mt-1.5 grid grid-cols-3 gap-2 border-t border-flow-border-soft pt-1.5 text-[11px] tabular-nums">
            <div>
              <span className="text-flow-muted">Speed</span>
              <div className="font-semibold text-flow-ink">
                {hoveredSim.speedKmh.toFixed(0)} km/h
              </div>
            </div>
            <div>
              <span className="text-flow-muted">ETA</span>
              <div className="font-semibold text-flow-ink">{hoveredSim.etaMinutes} min</div>
            </div>
            <div>
              <span className="text-flow-muted">Status</span>
              <div className="font-semibold text-flow-ink">{hoveredSim.status}</div>
            </div>
          </div>
          {(typeof hoveredSim.cargoTempCelsius === 'number' ||
            typeof hoveredSim.fuelPercent === 'number' ||
            hoveredSim.doorOpen) && (
            <div className="mt-1.5 grid grid-cols-3 gap-2 border-t border-flow-border-soft pt-1.5 text-[11px] tabular-nums">
              <div>
                <span className="text-flow-muted">Cargo</span>
                <div
                  className={`font-semibold ${
                    typeof hoveredSim.cargoTempCelsius === 'number' &&
                    (hoveredSim.cargoTempCelsius > 8 || hoveredSim.cargoTempCelsius < 2)
                      ? 'text-red-700'
                      : 'text-sky-700'
                  }`}
                >
                  {typeof hoveredSim.cargoTempCelsius === 'number'
                    ? `${hoveredSim.cargoTempCelsius.toFixed(1)}°C`
                    : 'Ambient'}
                </div>
              </div>
              <div>
                <span className="text-flow-muted">Door</span>
                <div
                  className={`font-semibold ${
                    hoveredSim.doorOpen ? 'text-red-700' : 'text-flow-green-dark'
                  }`}
                >
                  {hoveredSim.doorOpen ? 'OPEN' : 'Sealed'}
                </div>
              </div>
              <div>
                <span className="text-flow-muted">Fuel</span>
                <div className="font-semibold text-flow-ink">
                  {typeof hoveredSim.fuelPercent === 'number'
                    ? `${hoveredSim.fuelPercent.toFixed(0)}%`
                    : '—'}
                </div>
              </div>
            </div>
          )}
        </div>
      )}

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
