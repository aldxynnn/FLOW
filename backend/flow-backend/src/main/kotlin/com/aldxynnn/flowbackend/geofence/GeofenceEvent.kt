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

@Entity
@Table(name = "geofence_events")
class GeofenceEvent(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "geofence_id", nullable = false)
    var geofenceId: Long,

    @Column(name = "geofence_name", nullable = false, length = 120)
    var geofenceName: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "zone_type", nullable = false, length = 32)
    var zoneType: GeofenceZoneType,

    @Column(name = "subject_id", nullable = false, length = 64)
    var subjectId: String,

    @Column(name = "vehicle_plate", length = 32)
    var vehiclePlate: String? = null,

    @Column(name = "trip_code", length = 64)
    var tripCode: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 16)
    var eventType: GeofenceEventType,

    @Column(name = "dwell_seconds")
    var dwellSeconds: Long? = null,

    @Column(nullable = false)
    var latitude: Double,

    @Column(nullable = false)
    var longitude: Double,

    @Column(name = "occurred_at", nullable = false)
    var occurredAt: Instant = Instant.now()
)
