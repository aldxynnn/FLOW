import { CheckCircle2, Cpu, MapPin, ShieldAlert, ShieldCheck, ShieldX } from 'lucide-react';
import type { PodVerificationResponse } from '../../api/types';
import { formatBytes, formatTimestamp } from '../../lib/format';

interface PodVerificationBreakdownCardProps {
  verification: PodVerificationResponse;
  compact?: boolean;
}

function getAiStatusStyle(status: PodVerificationResponse['aiStatus']) {
  switch (status) {
    case 'VERIFIED':
      return {
        badge: 'bg-emerald-50 text-emerald-800 border-emerald-200',
        iconClass: 'text-flow-green',
        label: 'VERIFIED',
        Icon: ShieldCheck
      };
    case 'REJECTED':
      return {
        badge: 'bg-red-50 text-red-800 border-red-200',
        iconClass: 'text-red-600',
        label: 'REJECTED',
        Icon: ShieldX
      };
    case 'NEEDS_REVIEW':
    default:
      return {
        badge: 'bg-amber-50 text-amber-800 border-amber-200',
        iconClass: 'text-amber-600',
        label: 'NEEDS REVIEW',
        Icon: ShieldAlert
      };
  }
}

function getGeoStatusStyle(status: PodVerificationResponse['geoLockStatus']) {
  switch (status) {
    case 'PASS':
      return {
        badge: 'bg-emerald-50 text-emerald-800 border-emerald-200',
        label: 'PASS'
      };
    case 'OUT_OF_GEOFENCE':
      return {
        badge: 'bg-red-50 text-red-800 border-red-200',
        label: 'OUT OF GEOFENCE'
      };
    default:
      return {
        badge: 'bg-slate-100 text-slate-700 border-slate-200',
        label: 'UNAVAILABLE'
      };
  }
}

export function PodVerificationBreakdownCard({
  verification,
  compact = false
}: PodVerificationBreakdownCardProps) {
  const aiStyle = getAiStatusStyle(verification.aiStatus);
  const geoStyle = getGeoStatusStyle(verification.geoLockStatus);
  const AiIcon = aiStyle.Icon;
  const confidencePct = Math.round((verification.aiConfidence ?? 0) * 100);

  return (
    <div
      data-testid="pod-verification-card"
      className="rounded-xl border border-flow-border bg-white p-4 shadow-2xs"
    >
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-flow-border-soft pb-3">
        <div className="flex items-center gap-2">
          <AiIcon className={`h-4 w-4 shrink-0 ${aiStyle.iconClass}`} />
          <div>
            <h4 className="text-xs font-bold uppercase tracking-wide text-flow-ink">
              3-Layer Anti-Fraud POD Audit
            </h4>
            <p className="text-[11px] text-flow-muted tabular-nums">
              {verification.recipientName ? `Recipient: ${verification.recipientName} • ` : ''}
              {formatTimestamp(verification.auditedAt)}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-1.5">
          <span className="rounded-md border border-flow-border-soft bg-flow-surface px-2 py-0.5 text-[10px] font-semibold text-flow-muted">
            {verification.auditProvider === 'GEMINI' ? 'Gemini Vision' : 'Heuristic Vision'}
          </span>
          <span
            className={`inline-flex items-center rounded-md border px-2 py-0.5 text-[10px] font-bold ${aiStyle.badge}`}
          >
            {aiStyle.label}
          </span>
        </div>
      </div>

      <div className={`mt-3 grid gap-2.5 ${compact ? 'grid-cols-1' : 'grid-cols-1 sm:grid-cols-3'}`}>
        {/* Layer 1: Geo-Lock */}
        <div className="rounded-lg border border-flow-border-soft bg-flow-surface p-2.5">
          <div className="flex items-center justify-between gap-1">
            <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-ink">
              <MapPin className="h-3.5 w-3.5 text-flow-green" />
              L1 • Geo-Lock
            </span>
            <span
              className={`rounded border px-1.5 py-0.5 text-[10px] font-bold ${geoStyle.badge}`}
            >
              {geoStyle.label}
            </span>
          </div>
          <div className="mt-1.5 text-xs font-bold text-flow-ink tabular-nums">
            {verification.geoDistanceMeters !== null
              ? `${verification.geoDistanceMeters.toFixed(1)} m`
              : 'No GPS lock'}
          </div>
          <div className="mt-0.5 text-[10px] text-flow-muted tabular-nums">
            Max geofence: {verification.geoLockThresholdMeters ?? 150} m
          </div>
        </div>

        {/* Layer 2: Integrity */}
        <div className="rounded-lg border border-flow-border-soft bg-flow-surface p-2.5">
          <div className="flex items-center justify-between gap-1">
            <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-ink">
              <CheckCircle2 className="h-3.5 w-3.5 text-flow-green" />
              L2 • Integrity
            </span>
            <span
              className={`rounded border px-1.5 py-0.5 text-[10px] font-bold ${
                verification.integrityPassed
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                  : 'border-red-200 bg-red-50 text-red-800'
              }`}
            >
              {verification.integrityPassed ? 'PASS' : 'FLAGGED'}
            </span>
          </div>
          <div className="mt-1.5 truncate text-xs font-semibold text-flow-ink">
            {verification.captureSource}
          </div>
          <div className="mt-0.5 truncate text-[10px] text-flow-muted tabular-nums">
            {verification.photoContentType ?? 'image'} • {formatBytes(verification.photoSizeBytes)}
          </div>
        </div>

        {/* Layer 3: Vision AI */}
        <div className="rounded-lg border border-flow-border-soft bg-flow-surface p-2.5">
          <div className="flex items-center justify-between gap-1">
            <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-flow-ink">
              <Cpu className="h-3.5 w-3.5 text-flow-green" />
              L3 • Vision AI
            </span>
            <span className="text-[11px] font-bold text-flow-ink tabular-nums">
              {confidencePct}%
            </span>
          </div>
          <div className="mt-1.5 text-xs font-semibold text-flow-ink">
            {verification.extractedWaybill ? (
              <span className="font-mono text-[11px]">{verification.extractedWaybill}</span>
            ) : (
              <span className="text-flow-muted">No waybill OCR</span>
            )}
          </div>
          <div className="mt-0.5 text-[10px] text-flow-muted">
            Confidence score
          </div>
        </div>
      </div>

      <div className="mt-2.5 rounded-lg border border-flow-border-soft bg-slate-50 px-3 py-2 text-xs text-flow-ink-soft">
        <span className="font-semibold text-flow-ink">Audit Summary: </span>
        {verification.aiSummary}
      </div>
    </div>
  );
}
