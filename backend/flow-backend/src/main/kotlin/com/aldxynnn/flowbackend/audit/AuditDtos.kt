package com.aldxynnn.flowbackend.audit

import java.time.Instant

data class AuditLogResponse(
    val id: Long,
    val actorUsername: String,
    val actorRole: String?,
    val action: String,
    val entityType: String,
    val entityId: String?,
    val details: String?,
    val ipAddress: String?,
    val createdAt: Instant,
    val prevHash: String?,
    val entryHash: String?,
    val criticalEvent: Boolean
) {
    companion object {
        fun from(log: AuditLog) = AuditLogResponse(
            id = requireNotNull(log.id),
            actorUsername = log.actorUsername,
            actorRole = log.actorRole,
            action = log.action,
            entityType = log.entityType,
            entityId = log.entityId,
            details = log.details,
            ipAddress = log.ipAddress,
            createdAt = log.createdAt,
            prevHash = log.prevHash,
            entryHash = log.entryHash,
            criticalEvent = log.action in AuditService.CRITICAL_DOMAIN_EVENTS
        )
    }
}

data class AuditChainVerificationResponse(
    val valid: Boolean,
    val totalRecordsChecked: Int,
    val verifiedAt: Instant,
    val firstBrokenRecordId: Long?,
    val latestEntryHash: String?,
    val failureReason: String? = null
)
