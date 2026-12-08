package com.aldxynnn.flowbackend.pod

import com.aldxynnn.flowbackend.websocket.DriverScopedEvent
import java.time.Instant

data class PodVerificationResponse(
    val id: Long,
    val tripId: Long?,
    val podId: Long?,
    val bridgeSessionId: String?,
    val recipientName: String?,
    override val driverUsername: String,
    val geoDistanceMeters: Double?,
    val geoLockStatus: GeoLockStatus,
    val geoLockThresholdMeters: Double = PodVerificationService.GEO_LOCK_MAX_METERS,
    val captureSource: String,
    val integrityPassed: Boolean,
    val integrityNotes: String?,
    val aiConfidence: Double,
    val aiStatus: PodAiStatus,
    val extractedWaybill: String?,
    val aiSummary: String,
    val auditProvider: PodAuditProvider,
    val photoContentType: String?,
    val photoSizeBytes: Long?,
    val latitude: Double?,
    val longitude: Double?,
    val auditedAt: Instant
) : DriverScopedEvent {
    companion object {
        fun from(entity: PodVerification) = PodVerificationResponse(
            id = requireNotNull(entity.id),
            tripId = entity.tripId,
            podId = entity.podId,
            bridgeSessionId = entity.bridgeSessionId,
            recipientName = entity.recipientName,
            driverUsername = entity.driverUsername ?: "driver-bridge",
            geoDistanceMeters = entity.geoDistanceMeters,
            geoLockStatus = entity.geoLockStatus,
            captureSource = entity.captureSource,
            integrityPassed = entity.integrityPassed,
            integrityNotes = entity.integrityNotes,
            aiConfidence = entity.aiConfidence,
            aiStatus = entity.aiStatus,
            extractedWaybill = entity.extractedWaybill,
            aiSummary = entity.aiSummary,
            auditProvider = entity.auditProvider,
            photoContentType = entity.photoContentType,
            photoSizeBytes = entity.photoSizeBytes,
            latitude = entity.latitude,
            longitude = entity.longitude,
            auditedAt = entity.auditedAt
        )
    }
}

data class VisionAuditResult(
    val aiStatus: PodAiStatus,
    val aiConfidence: Double,
    val extractedWaybill: String?,
    val aiSummary: String,
    val provider: PodAuditProvider
)
