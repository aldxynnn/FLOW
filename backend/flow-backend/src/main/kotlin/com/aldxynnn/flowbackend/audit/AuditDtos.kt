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
    val createdAt: Instant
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
            createdAt = log.createdAt
        )
    }
}
