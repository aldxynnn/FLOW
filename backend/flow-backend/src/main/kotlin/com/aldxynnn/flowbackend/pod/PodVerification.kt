package com.aldxynnn.flowbackend.pod

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

enum class GeoLockStatus {
    PASS,
    OUT_OF_GEOFENCE,
    UNAVAILABLE
}

enum class PodAiStatus {
    VERIFIED,
    NEEDS_REVIEW,
    REJECTED
}

enum class PodAuditProvider {
    GEMINI,
    HEURISTIC
}

@Entity
@Table(name = "pod_verifications")
class PodVerification(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "trip_id")
    var tripId: Long? = null,

    @Column(name = "pod_id")
    var podId: Long? = null,

    @Column(name = "bridge_session_id", length = 64)
    var bridgeSessionId: String? = null,

    @Column(name = "recipient_name", length = 120)
    var recipientName: String? = null,

    @Column(name = "driver_username", length = 80)
    var driverUsername: String? = null,

    @Column(name = "geo_distance_meters")
    var geoDistanceMeters: Double? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "geo_lock_status", nullable = false, length = 32)
    var geoLockStatus: GeoLockStatus = GeoLockStatus.UNAVAILABLE,

    @Column(name = "capture_source", nullable = false, length = 64)
    var captureSource: String = "CAMERA",

    @Column(name = "integrity_passed", nullable = false)
    var integrityPassed: Boolean = true,

    @Column(name = "integrity_notes", columnDefinition = "text")
    var integrityNotes: String? = null,

    @Column(name = "ai_confidence", nullable = false)
    var aiConfidence: Double = 0.0,

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_status", nullable = false, length = 32)
    var aiStatus: PodAiStatus = PodAiStatus.NEEDS_REVIEW,

    @Column(name = "extracted_waybill", length = 120)
    var extractedWaybill: String? = null,

    @Column(name = "ai_summary", nullable = false, columnDefinition = "text")
    var aiSummary: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "audit_provider", nullable = false, length = 32)
    var auditProvider: PodAuditProvider = PodAuditProvider.HEURISTIC,

    @Column(name = "photo_path", length = 255)
    var photoPath: String? = null,

    @Column(name = "photo_content_type", length = 64)
    var photoContentType: String? = null,

    @Column(name = "photo_size_bytes")
    var photoSizeBytes: Long? = null,

    var latitude: Double? = null,
    var longitude: Double? = null,

    @Column(name = "audited_at", nullable = false)
    var auditedAt: Instant = Instant.now()
)
