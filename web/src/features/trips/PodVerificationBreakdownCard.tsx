import { CheckCircle2, Cpu, ShieldAlert, ShieldCheck, ShieldX } from 'lucide-react';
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
        badge: 'bg-diorama-mint-soft text-diorama-mint-ink border-diorama-mint/30',
        iconClass: 'text-diorama-mint-ink',
        label: 'VERIFIED',
        Icon: ShieldCheck
      };
    case 'REJECTED':
      return {
        badge: 'bg-diorama-danger-soft text-diorama-danger border-diorama-danger/30',
        iconClass: 'text-diorama-danger',
        label: 'REJECTED',
        Icon: ShieldX
      };
    case 'NEEDS_REVIEW':
    default:
      return {
        badge: 'bg-diorama-amber-soft text-diorama-amber border-diorama-amber/30',
        iconClass: 'text-diorama-amber',
        label: 'NEEDS REVIEW',
        Icon: ShieldAlert
      };
  }
}

export function PodVerificationBreakdownCard({
  verification,
  compact = false
}: PodVerificationBreakdownCardProps) {
  const aiStyle = getAiStatusStyle(verification.aiStatus);
  const AiIcon = aiStyle.Icon;
  const confidencePct = Math.round((verification.aiConfidence ?? 0) * 100);

  return (
    <div
      data-testid="pod-verification-card"
      className="diorama-card p-4"
    >
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-diorama-divider pb-3">
        <div className="flex items-center gap-2">
          <AiIcon className={`h-4 w-4 shrink-0 ${aiStyle.iconClass}`} />
          <div>
            <h4 className="text-xs font-extrabold uppercase tracking-wide text-diorama-ink">
              POD Verification Audit
            </h4>
            <p className="diorama-mono text-xs text-diorama-muted">
              {verification.recipientName ? `Recipient: ${verification.recipientName} · ` : ''}
              {formatTimestamp(verification.auditedAt)}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-1.5">
          <span className="rounded-full border border-diorama-border bg-diorama-canvas px-2.5 py-0.5 text-xs font-semibold text-diorama-muted">
            {verification.auditProvider === 'GEMINI' ? 'Gemini Vision' : 'Heuristic Quality'}
          </span>
          <span
            className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-bold ${aiStyle.badge}`}
          >
            {aiStyle.label}
          </span>
        </div>
      </div>

      <div className={`mt-3 grid gap-2.5 ${compact ? 'grid-cols-1' : 'grid-cols-1 sm:grid-cols-2'}`}>
        <div className="diorama-tile border border-diorama-divider bg-diorama-canvas p-3">
          <div className="flex items-center justify-between gap-1">
            <span className="inline-flex items-center gap-1 text-xs font-bold text-diorama-ink">
              <CheckCircle2 className="h-3.5 w-3.5 text-diorama-mint-ink" />
              File Integrity
            </span>
            <span
              className={`rounded-full border px-2 py-0.5 text-xs font-bold ${
                verification.integrityPassed
                  ? 'border-diorama-mint/30 bg-diorama-mint-soft text-diorama-mint-ink'
                  : 'border-diorama-danger/30 bg-diorama-danger-soft text-diorama-danger'
              }`}
            >
              {verification.integrityPassed ? 'PASS' : 'FLAGGED'}
            </span>
          </div>
          <div className="mt-1.5 truncate text-xs font-bold text-diorama-ink">
            {verification.captureSource}
          </div>
          <div className="diorama-mono mt-0.5 truncate text-xs text-diorama-muted">
            {verification.photoContentType ?? 'image'} · {formatBytes(verification.photoSizeBytes)}
          </div>
        </div>

        <div className="diorama-tile border border-diorama-divider bg-diorama-canvas p-3">
          <div className="flex items-center justify-between gap-1">
            <span className="inline-flex items-center gap-1 text-xs font-bold text-diorama-ink">
              <Cpu className="h-3.5 w-3.5 text-diorama-coral-ink" />
              Vision Audit
            </span>
            <span className="diorama-mono text-xs font-extrabold text-diorama-ink">
              {confidencePct}%
            </span>
          </div>
          <div className="mt-1.5 text-xs font-bold text-diorama-ink">
            {verification.extractedWaybill ? (
              <span className="diorama-mono">{verification.extractedWaybill}</span>
            ) : (
              <span className="text-diorama-muted">No waybill OCR</span>
            )}
          </div>
          <div className="mt-0.5 truncate text-xs text-diorama-muted">
            {verification.auditProvider === 'GEMINI'
              ? 'Multimodal AI inspection'
              : 'Local resolution & contrast check'}
          </div>
        </div>
      </div>

      <p className="diorama-tile mt-3 border border-diorama-divider bg-diorama-canvas px-3 py-2 text-xs text-diorama-ink-soft">
        {verification.aiSummary}
      </p>

      {verification.integrityNotes && (
        <p className="mt-1.5 text-xs text-diorama-muted">
          Integrity: {verification.integrityNotes}
        </p>
      )}
    </div>
  );
}
