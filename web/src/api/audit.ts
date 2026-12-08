import { apiRequest } from './client';
import type {
  AuditChainVerificationResponse,
  AuditLogFilter,
  AuditLogResponse,
  PageResponse
} from './types';

export function listAuditLogs(
  filter: AuditLogFilter = {}
): Promise<PageResponse<AuditLogResponse>> {
  const params = new URLSearchParams();
  if (filter.actorUsername) params.set('actorUsername', filter.actorUsername);
  if (filter.action) params.set('action', filter.action);
  if (filter.entityType) params.set('entityType', filter.entityType);
  if (filter.from) params.set('from', filter.from);
  if (filter.to) params.set('to', filter.to);
  params.set('page', String(filter.page ?? 0));
  params.set('size', String(filter.size ?? 25));

  return apiRequest<PageResponse<AuditLogResponse>>(
    `/audit-logs?${params.toString()}`
  );
}

export function verifyAuditChain(): Promise<AuditChainVerificationResponse> {
  return apiRequest<AuditChainVerificationResponse>('/audit/verify-chain');
}
