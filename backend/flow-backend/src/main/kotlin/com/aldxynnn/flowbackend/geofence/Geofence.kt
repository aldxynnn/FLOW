package com.aldxynnn.flowbackend.geofence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

enum class GeofenceZoneType {
    WAREHOUSE,
    HUB,
    RESTRICTED,
    COLD_STORAGE
}

enum class GeofenceEventType {
    ENTER,
    EXIT
}

@Entity
@Table(name = "geofences")
class Geofence(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(nullable = false, unique = true, length = 120)
    var name: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "zone_type", nullable = false, length = 32)
    var zoneType: GeofenceZoneType,

    @Column(nullable = false)
    var active: Boolean = true,

    @Column(name = "polygon_json", nullable = false, columnDefinition = "TEXT")
    var polygonJson: String,

    @Column(name = "center_lat", nullable = false)
    var centerLat: Double,

    @Column(name = "center_lng", nullable = false)
    var centerLng: Double,

    @Column(name = "created_by", length = 80)
    var createdBy: String? = null,

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
)
