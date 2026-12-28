import { ThemeToggle } from '../../components/common/ThemeToggle';
import { demoMode } from '../../demo/mode';
import { Wordmark } from '../../components/common/Wordmark';
import { useEffect, useRef, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  CheckCircle2,
  Clock,
  ImageOff,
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
import {
  DEFAULT_MAP_CENTER,
  FLOW_3D_VECTOR_STYLE_URL,
  FLOW_MAP_STYLE
} from '../../components/map/mapStyle';
import { formatTimestamp } from '../../lib/format';
import { detectWebGLCapability } from '../../lib/webgl';

interface PublicTrackingPageProps {
  token: string;
}

function PublicShipmentMap({ data }: { data: PublicTrackingResponse }) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markerRef = useRef<maplibregl.Marker | null>(null);
  const [mapReady, setMapReady] = useState(false);
  const [fallbackReason, setFallbackReason] = useState<string | null>(() => {
    const cap = detectWebGLCapability();
    return cap.supported ? null : (cap.reason ?? 'WebGL unavailable');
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
        style: FLOW_3D_VECTOR_STYLE_URL,
        center: initialCenterRef.current,
        zoom: 10.5,
        attributionControl: { compact: true }
      });
    } catch (err) {
      setFallbackReason(err instanceof Error ? err.message : 'Map unavailable');
      return;
    }

    let fellBackToRaster = false;
    map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right');
    map.on('style.load', () => setMapReady(true));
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
      try {
        map.remove();
      } catch {
        // ignore
      }
      mapRef.current = null;
      setMapReady(false);
    };
  }, [fallbackReason]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !mapReady || fallbackReason) return;

    const coords = Array.isArray(data.routeCoordinates) ? data.routeCoordinates : [];
    const sourceId = 'public-route-source';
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
          id: layerId,
          type: 'line',
          source: sourceId,
          layout: { 'line-join': 'round', 'line-cap': 'round' },
          paint: { 'line-color': '#ed4906', 'line-width': 4, 'line-opacity': 0.85 }
        });
      }
    }

    if (typeof data.longitude === 'number' && typeof data.latitude === 'number') {
      if (!markerRef.current) {
        const el = document.createElement('div');
        el.className =
          'flex h-8 w-8 items-center justify-center rounded-full border-2 border-white bg-flow-ink text-white shadow-md';
        const label = document.createElement('span');
        label.style.fontSize = '11px';
        label.style.fontWeight = '700';
        label.style.letterSpacing = '-0.02em';
        label.textContent = 'FLW';
        el.appendChild(label);
        markerRef.current = new maplibregl.Marker({ element: el })
          .setLngLat([data.longitude, data.latitude])
          .addTo(map);
      } else {
        markerRef.current.setLngLat([data.longitude, data.latitude]);
      }
      map.easeTo({
        center: [data.longitude, data.latitude],
        zoom: Math.max(map.getZoom(), 11),
        duration: 500
      });
    }
  }, [data, mapReady, fallbackReason]);

  if (fallbackReason) {
    return (
      <div className="flex h-[260px] flex-col items-center justify-center rounded-2xl border border-flow-border bg-flow-surface p-6 text-center">
        <MapPin className="h-6 w-6 text-flow-signal" />
        <div className="mt-2 text-xs font-bold text-flow-ink">Live GPS Coordinates</div>
        <div className="mt-1 text-xs text-flow-muted tabular-nums">
          {typeof data.latitude === 'number' && typeof data.longitude === 'number'
            ? `${data.latitude.toFixed(5)}, ${data.longitude.toFixed(5)}`
            : 'Awaiting first GPS ping'}
        </div>
      </div>
    );
  }

  return (
    <div className="relative overflow-hidden rounded-2xl border border-flow-border bg-white">
      <div ref={containerRef} className="h-[280px] w-full sm:h-[340px]" />
      {!mapReady && (
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center bg-slate-50/80 text-xs text-flow-muted">
          Loading live shipment map…
        </div>
      )}
    </div>
  );
}

export function PublicTrackingPage({ token }: PublicTrackingPageProps) {
  const [podPhotoFailed, setPodPhotoFailed] = useState(false);

  const query = useQuery({
    queryKey: ['public-track', token],
    queryFn: () => fetchPublicTracking(token),
    refetchInterval: demoMode ? 10_000 : 5_000,
    retry: (failureCount, error) => {
      if (error instanceof ApiClientError && (error.status === 404 || error.status === 410)) {
        return false;
      }
      return failureCount < 2;
    }
  });

  useEffect(() => {
    setPodPhotoFailed(false);
  }, [token, query.data?.pod?.submittedAt]);

  const errorStatus = query.error instanceof ApiClientError ? query.error.status : null;

  return (
    <div className="min-h-screen bg-flow-bg text-flow-ink">
      <header className="bg-[linear-gradient(90deg,#191b1e_5%,#191b1eb0),url(/assets/flow-hub.webp)] bg-cover bg-center text-white">
        <div className="mx-auto flex max-w-4xl flex-wrap items-center justify-between gap-3 px-4 pt-6 pb-16 sm:px-6">
          <a href={demoMode ? '/demo' : '/'} aria-label="FLOW">
            <Wordmark />
          </a>
          <div className="flex items-center gap-3">
            <span className="flex items-center gap-2 text-xs font-semibold text-[#f5f4f2]">
              <ShieldCheck size={17} className="text-[var(--freight)]" />
              {demoMode ? 'Sample shipment' : query.data ? 'View only' : 'Customer tracking'}
            </span>
            <ThemeToggle className="on-photo" />
          </div>
        </div>
      </header>

      <main className="relative mx-auto -mt-10 max-w-4xl space-y-5 px-4 pb-8 sm:px-6">
        {query.isLoading && (
          <div className="rounded-2xl border border-flow-border bg-white p-10 text-center text-sm text-flow-muted">
            Loading shipment updates…
          </div>
        )}

        {query.isError && (
          <div className="rounded-2xl border border-flow-border bg-white p-8 text-center">
            <div className="mx-auto flex h-11 w-11 items-center justify-center rounded-full bg-red-50 text-red-700">
              <Clock className="h-5 w-5" />
            </div>
            <h1 className="mt-3 text-base font-bold text-flow-ink">
              {errorStatus === 410 ? 'Tracking Link Expired' : 'Tracking Link Unavailable'}
            </h1>
            <p className="mx-auto mt-1.5 max-w-md text-xs text-flow-muted">
              {errorStatus === 410
                ? 'This tracking link has expired. Ask the sender for a new link.'
                : 'Check that you opened the full link or ask the sender for a new one.'}
            </p>
          </div>
        )}

        {query.data && (
          <>
            {/* Summary Header Card */}
            <section className="rounded-2xl border border-flow-border bg-white p-5 sm:p-7 shadow-sm">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h1 className="text-2xl font-extrabold tracking-tight text-flow-ink sm:text-3xl">
                      {query.data.tripCode}
                    </h1>
                    <TripStatusBadge status={query.data.status} />
                  </div>
                  <p className="mt-2 text-sm text-flow-ink-soft">
                    {query.data.origin} → {query.data.destination}
                  </p>
                </div>

                <div className="flex w-full items-center justify-between gap-4 border-t border-flow-border-soft pt-3 sm:w-auto sm:border-0 sm:pt-0">
                  <div className="sm:text-right">
                    <div className="text-[11px] font-medium text-flow-muted">
                      {query.data.status === 'IN_PROGRESS'
                        ? 'Estimated arrival'
                        : 'Delivery status'}
                    </div>
                    <div className="text-2xl font-extrabold tracking-tight text-flow-ink tabular-nums">
                      {query.data.status === 'COMPLETED'
                        ? 'Delivered'
                        : query.data.status === 'CANCELLED'
                          ? 'Cancelled'
                          : query.data.status === 'ASSIGNED'
                            ? 'Awaiting departure'
                            : `${query.data.etaMinutes} min`}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => void query.refetch()}
                    aria-label="Refresh tracking status"
                    className="rounded-lg border border-flow-border bg-flow-surface p-2 text-flow-muted hover:text-flow-ink"
                  >
                    <RefreshCw
                      className={`h-4 w-4 ${query.isFetching ? 'animate-spin text-flow-signal' : ''}`}
                    />
                  </button>
                </div>
              </div>

              {/* Progress Bar */}
              <div className="mt-4">
                <div className="flex items-center justify-between text-[11px] font-medium text-flow-muted">
                  <span>Delivery Progress</span>
                  <span className="font-semibold text-flow-ink tabular-nums">
                    {query.data.progressPercent}%
                  </span>
                </div>
                <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-flow-signal-soft">
                  <div
                    className="h-full rounded-full bg-[var(--freight)] transition-all duration-500"
                    style={{ width: `${query.data.progressPercent}%` }}
                  />
                </div>
                <div className="mt-2 flex flex-wrap items-center justify-between gap-2 text-[11px] text-flow-muted tabular-nums">
                  <span>Last GPS update: {formatTimestamp(query.data.lastLocationAt)}</span>
                  {query.data.expiresAt && (
                    <span>Link valid until {formatTimestamp(query.data.expiresAt)}</span>
                  )}
                </div>
              </div>
            </section>

            {/* Live Map */}
            <PublicShipmentMap data={query.data} />

            {/* Timeline & Verified POD */}
            <div className="grid gap-5 md:grid-cols-2">
              <section className="rounded-2xl border border-flow-border bg-white p-5 shadow-2xs">
                <h2 className="text-xs font-bold uppercase tracking-wider text-flow-muted">
                  Shipment Progress Timeline
                </h2>
                <ol className="mt-5 space-y-6">
                  {query.data.timeline.map((step) => {
                    const isDone = step.status === 'COMPLETED';
                    const isCurrent = step.status === 'CURRENT';
                    return (
                      <li key={step.step} className="flex items-start gap-3">
                        <div
                          className={`mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full border ${
                            isDone
                              ? 'border-flow-signal bg-flow-signal text-white'
                              : isCurrent
                                ? 'border-flow-signal bg-flow-signal-soft text-flow-signal-dark'
                                : 'border-flow-border bg-flow-surface text-flow-muted'
                          }`}
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" />
                        </div>
                        <div>
                          <div className="text-sm font-semibold text-flow-ink">{step.label}</div>
                          <div className="text-[11px] text-flow-muted tabular-nums">
                            {step.timestamp ? formatTimestamp(step.timestamp) : 'Pending'}
                          </div>
                        </div>
                      </li>
                    );
                  })}
                </ol>
              </section>

              <section className="rounded-2xl border border-flow-border bg-white p-5 shadow-2xs">
                <div className="flex items-center gap-2">
                  <PackageCheck className="h-4 w-4 text-flow-signal" />
                  <h2 className="text-xs font-bold uppercase tracking-wider text-flow-muted">
                    Proof of Delivery
                  </h2>
                </div>

                {!query.data.pod ? (
                  <div className="mt-4 rounded-xl border border-dashed border-flow-border bg-flow-surface p-6 text-center text-xs text-flow-muted">
                    {query.data.status === 'CANCELLED'
                      ? 'This shipment was cancelled.'
                      : query.data.status === 'COMPLETED'
                        ? 'No proof of delivery has been submitted.'
                        : 'Proof of delivery will appear here after the driver submits it.'}
                  </div>
                ) : (
                  <div className="mt-4 space-y-3">
                    <div className="rounded-xl border border-flow-border-soft bg-flow-surface p-3 text-xs">
                      <div className="text-flow-muted">Received By</div>
                      <div className="mt-0.5 font-semibold text-flow-ink">
                        {query.data.pod.recipientName}
                      </div>
                      <div className="mt-1 text-[11px] text-flow-muted tabular-nums">
                        Submitted at {formatTimestamp(query.data.pod.submittedAt)}
                      </div>
                    </div>

                    {query.data.pod.hasPhoto &&
                      (podPhotoFailed ? (
                        <div className="flex flex-col items-center justify-center gap-1.5 rounded-xl border border-dashed border-flow-border bg-flow-surface p-6 text-center text-xs text-flow-muted">
                          <ImageOff className="h-5 w-5 text-flow-muted" />
                          <span>Delivery photo is currently unavailable.</span>
                        </div>
                      ) : (
                        <div className="overflow-hidden rounded-xl border border-flow-border bg-flow-surface">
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
