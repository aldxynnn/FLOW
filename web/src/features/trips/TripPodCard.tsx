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
      <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-6 text-center text-xs text-diorama-muted">
        Loading Proof of Delivery…
      </div>
    );
  }

  if (podQuery.isError) {
    const isNotFound = podQuery.error instanceof ApiClientError && podQuery.error.status === 404;
    if (isNotFound) {
      return (
        <div className="diorama-tile border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-sm text-diorama-muted">
          No Proof of Delivery has been submitted for this trip yet.
        </div>
      );
    }
    return (
      <div
        role="alert"
        className="diorama-tile border border-diorama-danger/30 bg-diorama-danger-soft p-5 text-center text-xs text-diorama-danger"
      >
        <div className="inline-flex items-center gap-1.5 font-bold">
          <AlertCircle className="h-4 w-4" />
          Unable to load Proof of Delivery
        </div>
        <p className="mt-1">
          {podQuery.error instanceof Error
            ? podQuery.error.message
            : 'Unexpected error while loading delivery proof.'}
        </p>
        <button
          type="button"
          onClick={() => void podQuery.refetch()}
          className="mt-3 rounded-full bg-diorama-danger px-3.5 py-1.5 font-bold text-diorama-surface"
        >
          Retry
        </button>
      </div>
    );
  }

  if (!podQuery.data) {
    return (
      <div className="diorama-tile border border-dashed border-diorama-border bg-diorama-canvas p-6 text-center text-sm text-diorama-muted">
        No Proof of Delivery has been submitted for this trip yet.
      </div>
    );
  }

  const pod = podQuery.data;

  return (
    <div className="space-y-4">
      <div className="diorama-tile border border-diorama-border bg-diorama-canvas p-4">
        <div className="flex items-center gap-2 text-sm font-extrabold text-diorama-ink">
          <PackageCheck className="h-4 w-4 text-diorama-mint-ink" />
          Delivery Confirmed
        </div>

        <dl className="mt-3 grid grid-cols-1 gap-3 text-xs sm:grid-cols-2">
          <div>
            <dt className="text-diorama-muted">Recipient</dt>
            <dd className="mt-0.5 flex items-center gap-1.5 font-bold text-diorama-ink">
              <UserCheck className="h-3.5 w-3.5 text-diorama-mint-ink" />
              {pod.recipientName}
            </dd>
          </div>
          <div>
            <dt className="text-diorama-muted">Submitted By / At</dt>
            <dd className="diorama-mono mt-0.5 font-semibold text-diorama-ink">
              {pod.submittedBy} · {formatTimestamp(pod.submittedAt)}
            </dd>
          </div>
          {pod.latitude !== null && pod.longitude !== null && (
            <div>
              <dt className="text-diorama-muted">POD Coordinates</dt>
              <dd className="diorama-mono mt-0.5 flex items-center gap-1 font-semibold text-diorama-ink">
                <MapPin className="h-3.5 w-3.5 text-diorama-coral" />
                {pod.latitude.toFixed(5)}, {pod.longitude.toFixed(5)}
              </dd>
            </div>
          )}
          {pod.notes && (
            <div className="sm:col-span-2">
              <dt className="text-diorama-muted">Delivery Notes</dt>
              <dd className="diorama-control mt-1 border border-diorama-border bg-diorama-surface p-2.5 text-diorama-ink">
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
        <div className="diorama-tile space-y-2 border border-diorama-border bg-diorama-surface p-3.5">
          <div className="flex items-center justify-between text-xs">
            <span className="inline-flex items-center gap-1.5 font-bold text-diorama-ink">
              <Camera className="h-3.5 w-3.5 text-diorama-coral-ink" />
              POD Photo
            </span>
            <span className="diorama-mono text-diorama-muted">
              {pod.photoContentType ?? 'image'} · {formatBytes(pod.photoSizeBytes)}
            </span>
          </div>

          {photoLoading && (
            <div className="diorama-control bg-diorama-canvas p-8 text-center text-xs text-diorama-muted">
              Loading photo…
            </div>
          )}

          {photoError && (
            <div className="diorama-control bg-diorama-danger-soft p-4 text-center text-xs text-diorama-danger">
              {photoError}
            </div>
          )}

          {photoUrl && (
            <img
              src={photoUrl}
              alt={`Proof of delivery for trip #${tripId}`}
              className="diorama-control max-h-80 w-full border border-diorama-divider bg-diorama-canvas object-contain"
            />
          )}
        </div>
      )}
    </div>
  );
}
