import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Camera, MapPin, PackageCheck, UserCheck } from 'lucide-react';
import { ApiClientError } from '../../api/client';
import { getTripPod, getTripPodPhotoBlob } from '../../api/trips';
import { formatBytes, formatTimestamp } from '../../lib/format';
import { PodVerificationBreakdownCard } from './PodVerificationBreakdownCard';

interface TripPodCardProps {
  tripId: number;
}

export function TripPodCard({ tripId }: TripPodCardProps) {
  const podQuery = useQuery({
    queryKey: ['trip-pod', tripId],
    queryFn: () => getTripPod(tripId),
    retry: false
  });

  const [photoUrl, setPhotoUrl] = useState<string | null>(null);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [photoLoading, setPhotoLoading] = useState(false);

  const hasPhoto = podQuery.data?.hasPhoto ?? false;

  useEffect(() => {
    if (!hasPhoto) {
      setPhotoUrl(null);
      setPhotoError(null);
      return;
    }

    let isCancelled = false;
    let createdObjectUrl: string | null = null;

    setPhotoLoading(true);
    setPhotoError(null);

    getTripPodPhotoBlob(tripId)
      .then((blob) => {
        const objectUrl = URL.createObjectURL(blob);
        if (isCancelled) {
          URL.revokeObjectURL(objectUrl);
          return;
        }
        createdObjectUrl = objectUrl;
        setPhotoUrl(objectUrl);
      })
      .catch(() => {
        if (!isCancelled) {
          setPhotoError('Unable to load POD photo.');
        }
      })
      .finally(() => {
        if (!isCancelled) {
          setPhotoLoading(false);
        }
      });

    return () => {
      isCancelled = true;
      if (createdObjectUrl) {
        URL.revokeObjectURL(createdObjectUrl);
      }
    };
  }, [tripId, hasPhoto]);

  if (podQuery.isLoading) {
    return (
      <div className="rounded-xl border border-flow-border bg-flow-surface p-6 text-center text-xs text-flow-muted">
        Loading Proof of Delivery...
      </div>
    );
  }

  if (podQuery.isError) {
    const isNotFound = podQuery.error instanceof ApiClientError && podQuery.error.status === 404;
    if (isNotFound) {
      return (
        <div className="rounded-xl border border-dashed border-flow-border bg-flow-surface p-6 text-center text-sm text-flow-muted">
          No Proof of Delivery has been submitted for this trip yet.
        </div>
      );
    }
    return (
      <div
        role="alert"
        className="rounded-xl border border-red-200 bg-red-50 p-5 text-center text-xs text-red-800"
      >
        <div className="inline-flex items-center gap-1.5 font-semibold">
          <AlertCircle className="h-4 w-4 text-red-600" />
          Unable to load Proof of Delivery
        </div>
        <p className="mt-1 text-red-700">
          {podQuery.error instanceof Error
            ? podQuery.error.message
            : 'Unexpected error while loading delivery proof.'}
        </p>
        <button
          type="button"
          onClick={() => void podQuery.refetch()}
          className="mt-3 rounded-lg border border-red-300 bg-white px-3 py-1.5 font-semibold text-red-800 hover:bg-red-100"
        >
          Retry
        </button>
      </div>
    );
  }

  if (!podQuery.data) {
    return (
      <div className="rounded-xl border border-dashed border-flow-border bg-flow-surface p-6 text-center text-sm text-flow-muted">
        No Proof of Delivery has been submitted for this trip yet.
      </div>
    );
  }

  const pod = podQuery.data;

  return (
    <div className="space-y-4">
      <div className="rounded-xl border border-flow-border bg-flow-surface p-4">
        <div className="flex items-center gap-2 text-sm font-bold text-flow-ink">
          <PackageCheck className="h-4 w-4 text-flow-signal" />
          Delivery Confirmed
        </div>

        <dl className="mt-3 grid grid-cols-1 gap-3 text-xs sm:grid-cols-2">
          <div>
            <dt className="text-flow-muted">Recipient</dt>
            <dd className="mt-0.5 flex items-center gap-1.5 font-semibold text-flow-ink">
              <UserCheck className="h-3.5 w-3.5 text-flow-signal" />
              {pod.recipientName}
            </dd>
          </div>
          <div>
            <dt className="text-flow-muted">Submitted By / At</dt>
            <dd className="mt-0.5 font-medium text-flow-ink tabular-nums">
              {pod.submittedBy} • {formatTimestamp(pod.submittedAt)}
            </dd>
          </div>
          {pod.latitude !== null && pod.longitude !== null && (
            <div>
              <dt className="text-flow-muted">POD Coordinates</dt>
              <dd className="mt-0.5 flex items-center gap-1 font-mono text-[11px] font-medium text-flow-ink tabular-nums">
                <MapPin className="h-3.5 w-3.5 text-flow-signal" />
                {pod.latitude.toFixed(5)}, {pod.longitude.toFixed(5)}
              </dd>
            </div>
          )}
          {pod.notes && (
            <div className="sm:col-span-2">
              <dt className="text-flow-muted">Delivery Notes</dt>
              <dd className="mt-0.5 rounded-lg border border-flow-border-soft bg-white p-2.5 text-flow-ink">
                {pod.notes}
              </dd>
            </div>
          )}
        </dl>
      </div>

      {pod.verification && (
        <PodVerificationBreakdownCard verification={pod.verification} />
      )}

      {pod.hasPhoto && (
        <div className="space-y-2 rounded-xl border border-flow-border bg-white p-3">
          <div className="flex items-center justify-between text-xs">
            <span className="inline-flex items-center gap-1.5 font-semibold text-flow-ink">
              <Camera className="h-3.5 w-3.5 text-flow-signal" />
              POD Photo
            </span>
            <span className="text-flow-muted tabular-nums">
              {pod.photoContentType ?? 'image'} • {formatBytes(pod.photoSizeBytes)}
            </span>
          </div>

          {photoLoading && (
            <div className="rounded-lg bg-flow-surface p-8 text-center text-xs text-flow-muted">
              Loading photo...
            </div>
          )}

          {photoError && (
            <div className="rounded-lg bg-red-50 p-4 text-center text-xs text-red-700">
              {photoError}
            </div>
          )}

          {photoUrl && (
            <img
              src={photoUrl}
              alt={`Proof of delivery for trip #${tripId}`}
              className="max-h-80 w-full rounded-lg border border-flow-border-soft bg-flow-surface object-contain"
            />
          )}
        </div>
      )}
    </div>
  );
}
