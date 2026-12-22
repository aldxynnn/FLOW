import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  Box,
  CheckCircle2,
  Clock,
  ImageOff,
  Layers,
  MapPin,
  PackageCheck,
  RefreshCw,
  ShieldCheck
} from 'lucide-react';
import maplibregl from 'maplibre-gl';
import { ApiClientError } from '../../api/client';
import { fetchPublicTracking, getPublicPodPhotoUrl } from '../../api/ops';
import type { PublicTrackingResponse } from '../../api/types';
import { TripStatusBadge } from '../../components/common/StatusBadge';
import { FlowBrandMark } from '../../components/diorama/CargoIllustrations';
import { CorridorDioramaRibbon } from '../../components/diorama/CorridorDioramaRibbon';
import {
  DEFAULT_3D_BEARING,
  DEFAULT_3D_PITCH,
  DEFAULT_MAP_CENTER,
  FLOW_MAP_STYLE,
  FLOW_VECTOR_STYLE_URL,
  applyCeramicMapStyle,
  set3DBuildingsVisibility
} from '../../components/map/mapStyle';
import { formatTimestamp } from '../../lib/format';
import { formatDistance, haversineMeters } from '../../lib/gps';
import { detectWebGLCapability } from '../../lib/webgl';

interface PublicTrackingPageProps {
  token: string;
}

function PublicShipmentMap({ data }: { data: PublicTrackingResponse }) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markerRef = useRef<maplibregl.Marker | null>(null);
  const originMarkerRef = useRef<maplibregl.Marker | null>(null);
  const destMarkerRef = useRef<maplibregl.Marker | null>(null);
  const [mapReady, setMapReady] = useState(false);
  const [is3DMode, setIs3DMode] = useState(true);
  const is3DRef = useRef(is3DMode);
  is3DRef.current = is3DMode;

  const [fallbackReason, setFallbackReason] = useState<string | null>(() => {
    const cap = detectWebGLCapability();
    return cap.supported ? null : cap.reason ?? 'WebGL unavailable';
  });

  const initialCenterRef = useRef<[number, number]>(
    typeof data.longitude === 'number' && typeof data.latitude === 'number'
      ? [data.longitude, data.latitude]
      : DEFAULT_MAP_CENTER
  );

  useEffect(() => {
    if (fallbackReason) return;
    const container = containerRef.current;
    if (!container) return;

    let map: maplibregl.Map;
    try {
      map = new maplibregl.Map({
        container,
        style: FLOW_VECTOR_STYLE_URL,
        center: initialCenterRef.current,
        zoom: 13.2,
        pitch: is3DRef.current ? DEFAULT_3D_PITCH : 0,
        bearing: is3DRef.current ? DEFAULT_3D_BEARING : 0,
        attributionControl: { compact: true }
      });
    } catch (err) {
      setFallbackReason(err instanceof Error ? err.message : 'Map unavailable');
      return;
    }

    let fellBackToRaster = false;
    map.addControl(
      new maplibregl.NavigationControl({ showCompass: true, visualizePitch: true }),
      'top-right'
    );
    map.on('style.load', () => {
      applyCeramicMapStyle(map, is3DRef.current);
      setMapReady(true);
    });
    map.on('error', (event) => {
      const msg = event?.error?.message ?? '';
      if (/webgl/i.test(msg)) {
        setFallbackReason(msg);
        return;
      }
      if (!fellBackToRaster && !map.isStyleLoaded()) {
        fellBackToRaster = true;
        try {
          map.setStyle(FLOW_MAP_STYLE);
        } catch {
          // ignore
        }
      }
    });
    mapRef.current = map;

    return () => {
      markerRef.current?.remove();
      markerRef.current = null;
      originMarkerRef.current?.remove();
      originMarkerRef.current = null;
      destMarkerRef.current?.remove();
      destMarkerRef.current = null;
      try {
        map.remove();
      } catch {
        // ignore
      }
      mapRef.current = null;
      setMapReady(false);
    };
  }, [fallbackReason]);

  const handleToggle3D = (next3D: boolean) => {
    setIs3DMode(next3D);
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;
    set3DBuildingsVisibility(map, next3D);
    map.easeTo({
      pitch: next3D ? DEFAULT_3D_PITCH : 0,
      bearing: next3D ? DEFAULT_3D_BEARING : 0,
      duration: 550
    });
  };

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    const coords = Array.isArray(data.routeCoordinates) ? data.routeCoordinates : [];
    const sourceId = 'public-route-source';
    const haloId = 'public-route-halo';
    const layerId = 'public-route-line';

    if (coords.length >= 2) {
      const geojson = {
        type: 'Feature' as const,
        properties: {},
        geometry: {
          type: 'LineString' as const,
          coordinates: coords
        }
      };

      const existingSource = map.getSource(sourceId) as maplibregl.GeoJSONSource | undefined;
      if (existingSource) {
        existingSource.setData(geojson);
      } else {
        map.addSource(sourceId, { type: 'geojson', data: geojson });
        map.addLayer({
          id: haloId,
          type: 'line',
          source: sourceId,
          layout: { 'line-join': 'round', 'line-cap': 'round' },
          paint: { 'line-color': '#f94119', 'line-width': 10, 'line-opacity': 0.2 }
        });
        map.addLayer({
          id: layerId,
          type: 'line',
          source: sourceId,
          layout: { 'line-join': 'round', 'line-cap': 'round' },
          paint: { 'line-color': '#f94119', 'line-width': 4, 'line-opacity': 0.94 }
        });
      }
    }

    originMarkerRef.current?.remove();
    originMarkerRef.current = null;
    if (
      typeof data.originLatitude === 'number' &&
      typeof data.originLongitude === 'number'
    ) {
      originMarkerRef.current = new maplibregl.Marker({ color: '#00b875' })
        .setLngLat([data.originLongitude, data.originLatitude])
        .addTo(map);
    }

    destMarkerRef.current?.remove();
    destMarkerRef.current = null;
    if (
      typeof data.destinationLatitude === 'number' &&
      typeof data.destinationLongitude === 'number'
    ) {
      destMarkerRef.current = new maplibregl.Marker({ color: '#141210' })
        .setLngLat([data.destinationLongitude, data.destinationLatitude])
        .addTo(map);
    }

    if (typeof data.longitude === 'number' && typeof data.latitude === 'number') {
      if (!markerRef.current) {
        const el = document.createElement('div');
        el.className = 'flex flex-col items-center gap-1';
        const pill = document.createElement('span');
        pill.className =
          'diorama-dark-pill diorama-mono px-2.5 py-1 text-xs font-bold whitespace-nowrap';
        pill.textContent = data.tripCode;
        const pin = document.createElement('span');
        pin.className =
          'flex h-8 w-8 items-center justify-center rounded-full border-2 border-diorama-surface bg-diorama-coral text-xs font-extrabold text-diorama-surface shadow-md';
        pin.textContent = '▲';
        el.appendChild(pill);
        el.appendChild(pin);
        markerRef.current = new maplibregl.Marker({ element: el, anchor: 'bottom' })
          .setLngLat([data.longitude, data.latitude])
          .addTo(map);
      } else {
        markerRef.current.setLngLat([data.longitude, data.latitude]);
      }

      const bounds = new maplibregl.LngLatBounds();
      bounds.extend([data.longitude, data.latitude]);
      if (
        typeof data.destinationLatitude === 'number' &&
        typeof data.destinationLongitude === 'number'
      ) {
        bounds.extend([data.destinationLongitude, data.destinationLatitude]);
        map.fitBounds(bounds, {
          padding: 56,
          maxZoom: 13.8,
          pitch: is3DRef.current ? DEFAULT_3D_PITCH : 0,
          bearing: is3DRef.current ? DEFAULT_3D_BEARING : 0,
          duration: 450
        });
      } else {
        map.easeTo({
          center: [data.longitude, data.latitude],
          zoom: Math.max(map.getZoom(), 13.4),
          pitch: is3DRef.current ? DEFAULT_3D_PITCH : 0,
          bearing: is3DRef.current ? DEFAULT_3D_BEARING : 0,
          duration: 450
        });
      }
    }
  }, [data, mapReady, fallbackReason]);

  if (fallbackReason) {
    return (
      <div className="diorama-card flex h-[260px] flex-col items-center justify-center p-6 text-center">
        <MapPin className="h-6 w-6 text-diorama-coral" />
        <div className="mt-2 text-sm font-bold text-diorama-ink">
          Live GPS Coordinates
        </div>
        <div className="diorama-mono mt-1 text-xs text-diorama-muted">
          {typeof data.latitude === 'number' && typeof data.longitude === 'number'
            ? `${data.latitude.toFixed(5)}, ${data.longitude.toFixed(5)}`
            : 'Awaiting first GPS ping'}
        </div>
      </div>
    );
  }

  return (
    <div className="diorama-card relative overflow-hidden">
      <div ref={containerRef} className="h-[320px] w-full sm:h-[400px]" />
      {!mapReady && (
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-diorama-canvas/85 text-xs font-semibold text-diorama-muted">
          Loading shipment map…
        </div>
      )}
      <div className="diorama-float absolute bottom-3 left-3 z-10 inline-flex items-center rounded-full p-1 text-xs">
        <button
          type="button"
          onClick={() => handleToggle3D(false)}
          aria-pressed={!is3DMode}
          className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-bold ${
            !is3DMode
              ? 'bg-diorama-ink text-diorama-surface'
              : 'text-diorama-muted hover:text-diorama-ink'
          }`}
        >
          <Layers className="h-3 w-3" />
          <span>2D</span>
        </button>
        <button
          type="button"
          onClick={() => handleToggle3D(true)}
          aria-pressed={is3DMode}
          className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-bold ${
            is3DMode
              ? 'bg-diorama-ink text-diorama-surface'
              : 'text-diorama-muted hover:text-diorama-ink'
          }`}
        >
          <Box className="h-3 w-3 text-diorama-coral" />
          <span>3D</span>
        </button>
      </div>
    </div>
  );
}

export function PublicTrackingPage({ token }: PublicTrackingPageProps) {
  const [podPhotoFailed, setPodPhotoFailed] = useState(false);

  const query = useQuery({
    queryKey: ['public-track', token],
    queryFn: () => fetchPublicTracking(token),
    refetchInterval: 5_000,
    retry: (failureCount, error) => {
      if (
        error instanceof ApiClientError &&
        (error.status === 404 || error.status === 410)
      ) {
        return false;
      }
      return failureCount < 2;
    }
  });

  useEffect(() => {
    setPodPhotoFailed(false);
  }, [token, query.data?.pod?.submittedAt]);

  const errorStatus =
    query.error instanceof ApiClientError ? query.error.status : null;

  const progressBasisNote = (() => {
    const d = query.data;
    if (!d) return null;
    if (d.status === 'COMPLETED') return 'Shipment delivered and verified.';
    if (d.status === 'ASSIGNED') return 'Awaiting departure from origin hub.';
    if (
      typeof d.originLatitude === 'number' &&
      typeof d.originLongitude === 'number' &&
      typeof d.destinationLatitude === 'number' &&
      typeof d.destinationLongitude === 'number' &&
      typeof d.latitude === 'number' &&
      typeof d.longitude === 'number'
    ) {
      const total = haversineMeters(
        d.originLatitude,
        d.originLongitude,
        d.destinationLatitude,
        d.destinationLongitude
      );
      const remaining = haversineMeters(
        d.latitude,
        d.longitude,
        d.destinationLatitude,
        d.destinationLongitude
      );
      return `Measured by GPS distance: ${formatDistance(remaining)} left of ${formatDistance(total)} corridor`;
    }
    return 'Estimated from live GPS updates & current ETA (origin/destination coordinates not pinned)';
  })();

  return (
    <div className="min-h-dvh bg-diorama-canvas text-diorama-ink">
      <header className="sticky top-0 z-20 border-b border-diorama-border bg-diorama-surface/95 backdrop-blur-md">
        <div className="mx-auto flex max-w-4xl flex-wrap items-center justify-between gap-3 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-2.5">
            <FlowBrandMark className="h-9 w-9 text-sm" />
            <div>
              <div className="text-sm font-extrabold tracking-tight text-diorama-ink">
                FLOW
              </div>
              <div className="text-xs text-diorama-muted">
                Customer Shipment Tracking
              </div>
            </div>
          </div>

          <span className="inline-flex items-center gap-1.5 rounded-full border border-diorama-mint/30 bg-diorama-mint-soft px-3 py-1 text-xs font-bold text-diorama-mint-ink">
            <ShieldCheck className="h-3.5 w-3.5" />
            Verified Read-Only Link
          </span>
        </div>
      </header>

      <main className="mx-auto max-w-4xl space-y-5 px-4 py-6 sm:px-6">
        {query.isLoading && (
          <div className="diorama-card p-10 text-center text-sm text-diorama-muted">
            Loading shipment status…
          </div>
        )}

        {query.isError && (
          <div className="diorama-card p-8 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-diorama-danger-soft text-diorama-danger">
              <Clock className="h-5 w-5" />
            </div>
            <h1 className="mt-3 text-lg font-extrabold text-diorama-ink">
              {errorStatus === 410
                ? 'Tracking Link Expired'
                : 'Tracking Link Unavailable'}
            </h1>
            <p className="mx-auto mt-1.5 max-w-md text-xs text-diorama-muted">
              {errorStatus === 410
                ? 'This customer tracking link has passed its expiration window. Please contact your logistics coordinator for an updated link.'
                : 'We could not verify this shipment tracking token. Check that you opened the complete link.'}
            </p>
          </div>
        )}

        {query.data && (
          <>
            {/* Active Route Summary Strip */}
            <CorridorDioramaRibbon
              origin={query.data.origin}
              destination={query.data.destination}
              departedLabel={
                query.data.startedAt
                  ? `${new Date(query.data.startedAt).toLocaleTimeString([], {
                      hour: '2-digit',
                      minute: '2-digit'
                    })} · Departed`
                  : 'Scheduled'
              }
              etaLabel={
                query.data.status === 'COMPLETED'
                  ? 'Delivered'
                  : `ETA ${query.data.etaMinutes}m`
              }
              vehiclePlate={query.data.tripCode}
              speedLabel={query.data.status === 'COMPLETED' ? 'Arrived' : 'En Route'}
              progressPercent={query.data.progressPercent}
              live={query.data.status === 'IN_PROGRESS'}
            />

            {/* Summary Header Card */}
            <section className="diorama-card p-5">
              <div className="flex flex-wrap items-start justify-between gap-4">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h1 className="diorama-mono text-xl font-extrabold tracking-tight text-diorama-ink">
                      {query.data.tripCode}
                    </h1>
                    <TripStatusBadge status={query.data.status} />
                  </div>
                  <p className="mt-1 text-xs font-medium text-diorama-ink-soft">
                    {query.data.origin} → {query.data.destination}
                  </p>
                </div>

                <div className="flex items-center gap-3">
                  <div className="diorama-tile bg-diorama-apricot px-3.5 py-2 text-right">
                    <div className="text-xs font-semibold text-diorama-muted">
                      Estimated ETA
                    </div>
                    <div className="diorama-mono text-xl font-extrabold text-diorama-coral-ink">
                      {query.data.status === 'COMPLETED'
                        ? 'Delivered'
                        : `${query.data.etaMinutes} min`}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => void query.refetch()}
                    aria-label="Refresh tracking status"
                    className="rounded-full border border-diorama-border bg-diorama-canvas p-2.5 text-diorama-ink-soft hover:bg-diorama-apricot hover:text-diorama-ink"
                  >
                    <RefreshCw
                      className={`h-4 w-4 ${query.isFetching ? 'animate-spin text-diorama-coral' : ''}`}
                    />
                  </button>
                </div>
              </div>

              {/* Corridor Progress Bar + Transparent Calculation Basis */}
              <div className="mt-4">
                <div className="flex items-center justify-between text-xs font-semibold text-diorama-muted">
                  <span>Delivery Progress</span>
                  <span className="diorama-mono font-extrabold text-diorama-ink">
                    {query.data.progressPercent}%
                  </span>
                </div>
                <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-diorama-canvas">
                  <div
                    className="h-full rounded-full bg-diorama-coral transition-[width] duration-300"
                    style={{ width: `${query.data.progressPercent}%` }}
                  />
                </div>
                {progressBasisNote && (
                  <p className="mt-2 text-xs text-diorama-ink-soft">{progressBasisNote}</p>
                )}
                <div className="diorama-mono mt-1.5 flex flex-wrap items-center justify-between gap-2 text-xs text-diorama-muted">
                  <span>Last GPS update: {formatTimestamp(query.data.lastLocationAt)}</span>
                  {query.data.expiresAt && (
                    <span>Link valid until {formatTimestamp(query.data.expiresAt)}</span>
                  )}
                </div>
              </div>
            </section>

            {/* 3D / 2D Interactive Shipment Map */}
            <PublicShipmentMap data={query.data} />

            {/* Timeline & Verified POD */}
            <div className="grid gap-5 md:grid-cols-2">
              <section className="diorama-card p-5">
                <h2 className="text-xs font-extrabold uppercase tracking-wider text-diorama-muted">
                  Shipment Progress Timeline
                </h2>
                <ol className="mt-4 space-y-4">
                  {query.data.timeline.map((step) => {
                    const isDone = step.status === 'COMPLETED';
                    const isCurrent = step.status === 'CURRENT';
                    return (
                      <li key={step.step} className="flex items-start gap-3">
                        <div
                          className={`mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full border ${
                            isDone
                              ? 'border-diorama-mint bg-diorama-mint text-diorama-surface'
                              : isCurrent
                                ? 'border-diorama-coral bg-diorama-apricot text-diorama-coral-ink'
                                : 'border-diorama-border bg-diorama-canvas text-diorama-muted'
                          }`}
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" />
                        </div>
                        <div>
                          <div className="text-sm font-bold text-diorama-ink">
                            {step.label}
                          </div>
                          <div className="diorama-mono text-xs text-diorama-muted">
                            {step.timestamp ? formatTimestamp(step.timestamp) : 'Pending'}
                          </div>
                        </div>
                      </li>
                    );
                  })}
                </ol>
              </section>

              <section className="diorama-card p-5">
                <div className="flex items-center gap-2">
                  <PackageCheck className="h-4 w-4 text-diorama-mint-ink" />
                  <h2 className="text-xs font-extrabold uppercase tracking-wider text-diorama-muted">
                    Verified Proof of Delivery
                  </h2>
                </div>

                {!query.data.pod ? (
                  <div className="diorama-tile mt-4 border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
                    Proof of delivery will appear here automatically once the shipment is
                    received and verified at destination.
                  </div>
                ) : (
                  <div className="mt-4 space-y-3">
                    <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-3.5 text-xs">
                      <div className="text-diorama-muted">Received By</div>
                      <div className="mt-0.5 text-sm font-bold text-diorama-ink">
                        {query.data.pod.recipientName}
                      </div>
                      <div className="diorama-mono mt-1 text-xs text-diorama-muted">
                        Verified at {formatTimestamp(query.data.pod.submittedAt)}
                      </div>
                    </div>

                    {query.data.pod.hasPhoto &&
                      (podPhotoFailed ? (
                        <div className="diorama-tile flex flex-col items-center justify-center gap-1.5 border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
                          <ImageOff className="h-5 w-5 text-diorama-muted" />
                          <span>Delivery photo is currently unavailable.</span>
                        </div>
                      ) : (
                        <div className="diorama-tile overflow-hidden border border-diorama-border bg-diorama-canvas">
                          <img
                            src={getPublicPodPhotoUrl(token)}
                            alt={`Proof of delivery for ${query.data.tripCode}`}
                            onError={() => setPodPhotoFailed(true)}
                            className="max-h-56 w-full object-cover"
                          />
                        </div>
                      ))}
                  </div>
                )}
              </section>
            </div>
          </>
        )}
      </main>
    </div>
  );
}
