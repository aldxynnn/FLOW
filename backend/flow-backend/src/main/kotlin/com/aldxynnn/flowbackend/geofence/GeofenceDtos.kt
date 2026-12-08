package com.aldxynnn.flowbackend.geofence

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size
import java.time.Instant

data class CreateGeofenceRequest(
    @field:NotBlank @field:Size(max = 120) val name: String,
    val zoneType: GeofenceZoneType,
    /** Closed or open GeoJSON polygon ring of `[lng, lat]` pairs (at least 3 unique vertices). */
    @field:NotEmpty val polygon: List<List<Double>>,
    val active: Boolean = true
)

data class UpdateGeofenceRequest(
    @field:NotBlank @field:Size(max = 120) val name: String? = null,
    val zoneType: GeofenceZoneType? = null,
    val polygon: List<List<Double>>? = null,
    val active: Boolean? = null
)

data class ToggleGeofenceRequest(
    val active: Boolean
)

data class GeofenceResponse(
    val id: Long,
    val name: String,
    val zoneType: GeofenceZoneType,
    val active: Boolean,
    val polygon: List<List<Double>>,
    val centerLat: Double,
    val centerLng: Double,
    val createdBy: String?,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class GeofenceEventResponse(
    val id: Long,
    val geofenceId: Long,
    val geofenceName: String,
    val zoneType: GeofenceZoneType,
    val subjectId: String,
    val vehiclePlate: String?,
    val tripCode: String?,
    val eventType: GeofenceEventType,
    val dwellSeconds: Long?,
    val latitude: Double,
    val longitude: Double,
    val occurredAt: Instant
) {
    companion object {
        fun from(event: GeofenceEvent) = GeofenceEventResponse(
            id = event.id ?: 0L,
            geofenceId = event.geofenceId,
            geofenceName = event.geofenceName,
            zoneType = event.zoneType,
            subjectId = event.subjectId,
            vehiclePlate = event.vehiclePlate,
            tripCode = event.tripCode,
            eventType = event.eventType,
            dwellSeconds = event.dwellSeconds,
            latitude = event.latitude,
            longitude = event.longitude,
            occurredAt = event.occurredAt
        )
    }
}

data class NearestGeofenceRecommendation(
    val geofenceId: Long,
    val name: String,
    val zoneType: GeofenceZoneType,
    val distanceKm: Double,
    val centerLat: Double,
    val centerLng: Double
)
