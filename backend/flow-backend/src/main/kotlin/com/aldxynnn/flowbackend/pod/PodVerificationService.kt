package com.aldxynnn.flowbackend.pod

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.ops.GeoMath
import com.aldxynnn.flowbackend.ops.LatLng
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Instant
import kotlin.math.roundToInt

data class GeoLockEvaluation(
    val distanceMeters: Double?,
    val status: GeoLockStatus
)

data class IntegrityEvaluation(
    val passed: Boolean,
    val notes: String
)

data class PodAuditRequest(
    val tripId: Long? = null,
    val podId: Long? = null,
    val bridgeSessionId: String? = null,
    val recipientName: String,
    val driverUsername: String,
    val captureLatitude: Double?,
    val captureLongitude: Double?,
    val destinationLatitude: Double?,
    val destinationLongitude: Double?,
    val captureSource: String,
    val cameraMetadata: String?,
    val imageBytes: ByteArray?,
    val contentType: String?,
    val photoPath: String?,
    val waybillHint: String? = null
)

@Service
class PodVerificationService(
    private val repository: PodVerificationRepository,
    private val visionAuditService: PodVisionAuditService,
    private val auditService: AuditService,
    private val broadcaster: OpsEventBroadcaster
) {

    /**
     * Layer 1 (Geo-Lock): Computes Haversine distance between driver GPS at capture time
     * and trip destination; flags OUT_OF_GEOFENCE if > 150 meters.
     */
    fun evaluateGeoLock(
        captureLat: Double?,
        captureLng: Double?,
        destinationLat: Double?,
        destinationLng: Double?
    ): GeoLockEvaluation {
        if (captureLat == null || captureLng == null || destinationLat == null || destinationLng == null) {
            return GeoLockEvaluation(distanceMeters = null, status = GeoLockStatus.UNAVAILABLE)
        }
        val rawMeters = GeoMath.haversineMeters(captureLat, captureLng, destinationLat, destinationLng)
        val roundedMeters = (rawMeters * 10.0).roundToInt() / 10.0
        val status = if (rawMeters > GEO_LOCK_MAX_METERS) {
            GeoLockStatus.OUT_OF_GEOFENCE
        } else {
            GeoLockStatus.PASS
        }
        return GeoLockEvaluation(distanceMeters = roundedMeters, status = status)
    }

    /**
     * Layer 2 (Integrity): Validates image MIME type, file size limit, and non-empty camera metadata.
     */
    fun evaluateIntegrity(
        imageBytes: ByteArray?,
        contentType: String?,
        captureSource: String?,
        cameraMetadata: String?
    ): IntegrityEvaluation {
        val issues = mutableListOf<String>()

        val cleanMime = contentType?.substringBefore(';')?.lowercase()?.trim()
        if (imageBytes == null || imageBytes.isEmpty()) {
            issues += "No photo payload attached"
        } else {
            if (imageBytes.size > MAX_PHOTO_BYTES) {
                issues += "Photo exceeds 5 MB limit"
            }
            if (cleanMime == null || cleanMime !in ALLOWED_MIME_TYPES) {
                issues += "Unsupported MIME type (${cleanMime ?: "missing"})"
            } else if (!hasValidMagicBytes(cleanMime, imageBytes)) {
                issues += "Image signature mismatch for $cleanMime"
            }
        }

        if (captureSource.isNullOrBlank()) {
            issues += "Missing capture source"
        }
        if (cameraMetadata.isNullOrBlank()) {
            issues += "Missing camera capture metadata"
        }

        return if (issues.isEmpty()) {
            IntegrityEvaluation(
                passed = true,
                notes = "MIME ($cleanMime), size (${(imageBytes?.size ?: 0) / 1024} KB), and camera metadata verified."
            )
        } else {
            IntegrityEvaluation(
                passed = false,
                notes = issues.joinToString("; ")
            )
        }
    }

    @Transactional
    fun runAndPersist(request: PodAuditRequest): PodVerificationResponse {
        val geo = evaluateGeoLock(
            captureLat = request.captureLatitude,
            captureLng = request.captureLongitude,
            destinationLat = request.destinationLatitude,
            destinationLng = request.destinationLongitude
        )

        val integrity = evaluateIntegrity(
            imageBytes = request.imageBytes,
            contentType = request.contentType,
            captureSource = request.captureSource,
            cameraMetadata = request.cameraMetadata
        )

        val vision = if (request.imageBytes != null && request.imageBytes.isNotEmpty() && !request.contentType.isNullOrBlank()) {
            visionAuditService.audit(
                imageBytes = request.imageBytes,
                contentType = request.contentType,
                waybillHint = request.waybillHint
            )
        } else {
            VisionAuditResult(
                aiStatus = PodAiStatus.NEEDS_REVIEW,
                aiConfidence = 0.0,
                extractedWaybill = request.waybillHint,
                aiSummary = "No POD photo attached for Vision AI inspection.",
                provider = PodAuditProvider.HEURISTIC
            )
        }

        // If Layer 2 integrity failed critically on a photo, downgrade VERIFIED to NEEDS_REVIEW
        val finalAiStatus = if (!integrity.passed && vision.aiStatus == PodAiStatus.VERIFIED) {
            PodAiStatus.NEEDS_REVIEW
        } else {
            vision.aiStatus
        }

        val saved = repository.save(
            PodVerification(
                tripId = request.tripId,
                podId = request.podId,
                bridgeSessionId = request.bridgeSessionId,
                recipientName = request.recipientName.take(120),
                driverUsername = request.driverUsername.take(80),
                geoDistanceMeters = geo.distanceMeters,
                geoLockStatus = geo.status,
                captureSource = request.captureSource.trim().ifEmpty { "CAMERA" }.take(64),
                integrityPassed = integrity.passed,
                integrityNotes = integrity.notes,
                aiConfidence = vision.aiConfidence,
                aiStatus = finalAiStatus,
                extractedWaybill = vision.extractedWaybill,
                aiSummary = vision.aiSummary,
                auditProvider = vision.provider,
                photoPath = request.photoPath,
                photoContentType = request.contentType?.take(64),
                photoSizeBytes = request.imageBytes?.size?.toLong(),
                latitude = request.captureLatitude,
                longitude = request.captureLongitude,
                auditedAt = Instant.now()
            )
        )

        auditService.record(
            action = "POD_AUDITED",
            entityType = if (request.tripId != null) "TRIP" else "DRIVER_BRIDGE",
            entityId = request.tripId?.toString() ?: request.bridgeSessionId,
            details = "POD audited: geo=${geo.status} (${geo.distanceMeters?.let { "${it}m" } ?: "n/a"}), integrity=${integrity.passed}, ai=${finalAiStatus} (${(vision.aiConfidence * 100).roundToInt()}%, ${vision.provider})"
        )

        val response = PodVerificationResponse.from(saved)
        broadcastAfterCommit("POD_AUDITED", response)
        return response
    }

    @Transactional(readOnly = true)
    fun latestForTrip(tripId: Long): PodVerificationResponse? =
        repository.findTopByTripIdOrderByAuditedAtDesc(tripId)?.let(PodVerificationResponse::from)

    @Transactional(readOnly = true)
    fun latestForBridgeSession(sessionId: String): PodVerificationResponse? =
        repository.findTopByBridgeSessionIdOrderByAuditedAtDesc(sessionId)?.let(PodVerificationResponse::from)

    @Transactional(readOnly = true)
    fun listRecent(): List<PodVerificationResponse> =
        repository.findTop20ByOrderByAuditedAtDesc().map(PodVerificationResponse::from)

    /**
     * Resolves an Indonesian logistics destination name to approximate coordinates for Layer 1 Geo-Lock
     * when explicit destination coordinates are not stored on a Trip row.
     */
    fun resolveDestinationCoordinates(destination: String?, fallbackLat: Double?, fallbackLng: Double?): LatLng? {
        val text = destination?.lowercase()?.trim() ?: ""
        for ((keyword, coords) in KNOWN_DESTINATIONS) {
            if (text.contains(keyword)) return coords
        }
        return if (fallbackLat != null && fallbackLng != null) {
            LatLng(fallbackLat, fallbackLng)
        } else {
            null
        }
    }

    private fun broadcastAfterCommit(eventType: String, payload: Any) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                object : TransactionSynchronization {
                    override fun afterCommit() {
                        broadcaster.broadcast(eventType, payload)
                    }
                }
            )
        } else {
            broadcaster.broadcast(eventType, payload)
        }
    }

    private fun hasValidMagicBytes(contentType: String, bytes: ByteArray): Boolean = when (contentType) {
        "image/jpeg" -> bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        "image/png" -> bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        "image/webp" -> bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        else -> false
    }

    companion object {
        const val GEO_LOCK_MAX_METERS = 150.0
        const val MAX_PHOTO_BYTES = 5 * 1024 * 1024
        private val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp")

        private val KNOWN_DESTINATIONS = listOf(
            "tanjung priok" to LatLng(-6.1045, 106.8805),
            "cikarang" to LatLng(-6.2865, 107.1705),
            "bekasi" to LatLng(-6.2383, 106.9756),
            "karawang" to LatLng(-6.3227, 107.3376),
            "bandung" to LatLng(-6.9175, 107.6191),
            "semarang" to LatLng(-6.9667, 110.4167),
            "surabaya" to LatLng(-7.2575, 112.7521),
            "tangerang" to LatLng(-6.1783, 106.6319),
            "bogor" to LatLng(-6.5971, 106.8060),
            "jakarta" to LatLng(-6.2088, 106.8456)
        )
    }
}
