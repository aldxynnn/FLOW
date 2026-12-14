package com.aldxynnn.flowbackend.pod

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Instant
import kotlin.math.roundToInt

data class IntegrityEvaluation(
    val passed: Boolean,
    val notes: String
)

data class PodAuditRequest(
    val tripId: Long,
    val podId: Long?,
    val recipientName: String,
    val driverUsername: String,
    val captureLatitude: Double?,
    val captureLongitude: Double?,
    val captureSource: String,
    val imageBytes: ByteArray?,
    val contentType: String?,
    val photoPath: String?,
    val waybillHint: String? = null
)

data class PrecomputedPodAudit(
    val integrity: IntegrityEvaluation,
    val vision: VisionAuditResult,
    val finalAiStatus: PodAiStatus
)

@Service
class PodVerificationService(
    private val repository: PodVerificationRepository,
    private val visionAuditService: PodVisionAuditService,
    private val auditService: AuditService,
    private val broadcaster: OpsEventBroadcaster
) {

    /**
     * Layer 1 (File Integrity): Validates payload presence, file size limit, allowed MIME type,
     * and binary magic-byte header signatures.
     */
    fun evaluateIntegrity(
        imageBytes: ByteArray?,
        contentType: String?,
        captureSource: String?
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

        return if (issues.isEmpty()) {
            IntegrityEvaluation(
                passed = true,
                notes = "MIME ($cleanMime), magic-byte signature, and size (${(imageBytes?.size ?: 0) / 1024} KB) verified."
            )
        } else {
            IntegrityEvaluation(
                passed = false,
                notes = issues.joinToString("; ")
            )
        }
    }

    /**
     * Runs file integrity checks and optional Gemini Vision / heuristic photo audit
     * OUTSIDE any database transaction so slow external HTTP calls never hold HikariCP connections.
     */
    fun evaluateAudit(
        imageBytes: ByteArray?,
        contentType: String?,
        captureSource: String?,
        waybillHint: String? = null
    ): PrecomputedPodAudit {
        val integrity = evaluateIntegrity(
            imageBytes = imageBytes,
            contentType = contentType,
            captureSource = captureSource
        )

        val vision = if (imageBytes != null && imageBytes.isNotEmpty() && !contentType.isNullOrBlank()) {
            visionAuditService.audit(
                imageBytes = imageBytes,
                contentType = contentType,
                waybillHint = waybillHint
            )
        } else {
            VisionAuditResult(
                aiStatus = PodAiStatus.NEEDS_REVIEW,
                aiConfidence = 0.0,
                extractedWaybill = waybillHint,
                aiSummary = "No POD photo attached for image quality inspection.",
                provider = PodAuditProvider.HEURISTIC
            )
        }

        val finalAiStatus = if (!integrity.passed && vision.aiStatus == PodAiStatus.VERIFIED) {
            PodAiStatus.NEEDS_REVIEW
        } else {
            vision.aiStatus
        }

        return PrecomputedPodAudit(
            integrity = integrity,
            vision = vision,
            finalAiStatus = finalAiStatus
        )
    }

    @Transactional
    fun persistVerification(
        request: PodAuditRequest,
        audit: PrecomputedPodAudit
    ): PodVerificationResponse {
        val saved = repository.save(
            PodVerification(
                tripId = request.tripId,
                podId = request.podId,
                recipientName = request.recipientName.take(120),
                driverUsername = request.driverUsername.take(80),
                geoDistanceMeters = null,
                geoLockStatus = GeoLockStatus.UNAVAILABLE,
                captureSource = request.captureSource.trim().ifEmpty { "MOBILE_CAMERA" }.take(64),
                integrityPassed = audit.integrity.passed,
                integrityNotes = audit.integrity.notes,
                aiConfidence = audit.vision.aiConfidence,
                aiStatus = audit.finalAiStatus,
                extractedWaybill = audit.vision.extractedWaybill,
                aiSummary = audit.vision.aiSummary,
                auditProvider = audit.vision.provider,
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
            entityType = "TRIP",
            entityId = request.tripId.toString(),
            details = "POD audited: integrity=${audit.integrity.passed}, ai=${audit.finalAiStatus} (${(audit.vision.aiConfidence * 100).roundToInt()}%, ${audit.vision.provider})"
        )

        val response = PodVerificationResponse.from(saved)
        broadcastAfterCommit("POD_AUDITED", response)
        return response
    }

    @Transactional(readOnly = true)
    fun latestForTrip(tripId: Long): PodVerificationResponse? =
        repository.findTopByTripIdOrderByAuditedAtDesc(tripId)?.let(PodVerificationResponse::from)

    @Transactional(readOnly = true)
    fun listRecent(): List<PodVerificationResponse> =
        repository.findTop20ByOrderByAuditedAtDesc().map(PodVerificationResponse::from)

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
        const val MAX_PHOTO_BYTES = 5 * 1024 * 1024
        private val ALLOWED_MIME_TYPES = setOf("image/jpeg", "image/png", "image/webp")
    }
}
