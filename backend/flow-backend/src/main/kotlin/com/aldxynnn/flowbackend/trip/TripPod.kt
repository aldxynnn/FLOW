package com.aldxynnn.flowbackend.trip

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "trip_pods")
class TripPod(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "trip_id", nullable = false, unique = true)
    var tripId: Long,

    @Column(name = "recipient_name", nullable = false, length = 120)
    var recipientName: String,

    @Column(columnDefinition = "text")
    var notes: String? = null,

    @Column(name = "photo_path", length = 255)
    var photoPath: String? = null,

    @Column(name = "photo_content_type", length = 64)
    var photoContentType: String? = null,

    @Column(name = "photo_size_bytes")
    var photoSizeBytes: Long? = null,

    var latitude: Double? = null,
    var longitude: Double? = null,

    @Column(name = "submitted_by", nullable = false, length = 80)
    var submittedBy: String,

    @Column(name = "submitted_at", nullable = false)
    var submittedAt: Instant = Instant.now()
)
