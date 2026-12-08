package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.pod.PodVerificationResponse
import com.aldxynnn.flowbackend.websocket.DriverScopedEvent
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import java.time.Instant

data class CreateTripRequest(
    @field:NotBlank @field:Size(max = 120) val origin: String,
    @field:NotBlank @field:Size(max = 120) val destination: String,
    @field:NotBlank @field:Size(max = 30) val vehiclePlate: String,
    @field:NotBlank @field:Size(max = 80) val driverUsername: String,
    @field:PositiveOrZero val etaMinutes: Int? = null
)

data class AssignTripRequest(
    @field:NotBlank @field:Size(max = 80) val driverUsername: String
)

data class CancelTripRequest(
    @field:Size(max = 500) val reason: String? = null
)

data class LocationRequest(
    @field:DecimalMin("-90.0")
    @field:DecimalMax("90.0")
    val latitude: Double,
    @field:DecimalMin("-180.0")
    @field:DecimalMax("180.0")
    val longitude: Double,
    @field:DecimalMin("-40.0")
    @field:DecimalMax("60.0")
    val cargoTempCelsius: Double? = null,
    val doorOpen: Boolean? = null,
    @field:DecimalMin("0.0")
    @field:DecimalMax("100.0")
    val fuelPercent: Double? = null,
    @field:DecimalMin("0.0")
    @field:DecimalMax("300.0")
    val speedKmh: Double? = null,
    @field:PositiveOrZero
    val harshBrakingCount: Int? = null,
    @field:PositiveOrZero
    val rapidAccelerationCount: Int? = null,
    @field:PositiveOrZero
    val overspeedCount: Int? = null,
    @field:PositiveOrZero
    val localSafetyScore: Int? = null
)

data class TripLocationResponse(
    val latitude: Double,
    val longitude: Double,
    val recordedAt: Instant
) {
    companion object {
        fun from(location: TripLocation) = TripLocationResponse(
            latitude = location.latitude,
            longitude = location.longitude,
            recordedAt = location.recordedAt
        )
    }
}

data class TripRouteResponse(
    val tripId: Long,
    val tripCode: String,
    val status: TripStatus,
    val pointCount: Int,
    val totalDistanceMeters: Double,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val coordinates: List<List<Double>>,
    val points: List<TripLocationResponse>
)

data class TripResponse(
    val id: Long,
    val code: String,
    val origin: String,
    val destination: String,
    val vehiclePlate: String,
    override val driverUsername: String,
    val status: TripStatus,
    val etaMinutes: Int,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val latitude: Double?,
    val longitude: Double?,
    val lastLocationAt: Instant?,
    val trackingToken: String? = null,
    val trackingTokenExpiresAt: Instant? = null
) : DriverScopedEvent {
    companion object {
        fun from(trip: Trip) = TripResponse(
            id = requireNotNull(trip.id),
            code = trip.code,
            origin = trip.origin,
            destination = trip.destination,
            vehiclePlate = trip.vehiclePlate,
            driverUsername = trip.driverUsername,
            status = trip.status,
            etaMinutes = trip.etaMinutes,
            startedAt = trip.startedAt,
            completedAt = trip.completedAt,
            latitude = trip.latitude,
            longitude = trip.longitude,
            lastLocationAt = trip.lastLocationAt,
            trackingToken = trip.trackingToken,
            trackingTokenExpiresAt = trip.trackingTokenExpiresAt
        )
    }
}

data class TripPodResponse(
    val id: Long,
    val tripId: Long,
    override val driverUsername: String,
    val recipientName: String,
    val notes: String?,
    val hasPhoto: Boolean,
    val photoUrl: String?,
    val photoContentType: String?,
    val photoSizeBytes: Long?,
    val latitude: Double?,
    val longitude: Double?,
    val submittedBy: String,
    val submittedAt: Instant,
    val verification: PodVerificationResponse? = null
) : DriverScopedEvent {
    companion object {
        fun from(
            pod: TripPod,
            driverUsername: String,
            verification: PodVerificationResponse? = null
        ) = TripPodResponse(
            id = requireNotNull(pod.id),
            tripId = pod.tripId,
            driverUsername = driverUsername,
            recipientName = pod.recipientName,
            notes = pod.notes,
            hasPhoto = pod.photoPath != null,
            photoUrl = if (pod.photoPath != null) "/api/trips/${pod.tripId}/pod/photo" else null,
            photoContentType = pod.photoContentType,
            photoSizeBytes = pod.photoSizeBytes,
            latitude = pod.latitude,
            longitude = pod.longitude,
            submittedBy = pod.submittedBy,
            submittedAt = pod.submittedAt,
            verification = verification
        )
    }
}

data class ReportTripIssueRequest(
    val category: TripIssueCategory,
    val severity: TripIssueSeverity? = null,
    @field:NotBlank @field:Size(max = 1000) val description: String,
    @field:DecimalMin("-90.0") @field:DecimalMax("90.0") val latitude: Double? = null,
    @field:DecimalMin("-180.0") @field:DecimalMax("180.0") val longitude: Double? = null
)

data class UpdateTripIssueRequest(
    val status: TripIssueStatus,
    @field:Size(max = 1000) val resolutionNote: String? = null
)

data class TripIssueResponse(
    val id: Long,
    val tripId: Long,
    val tripCode: String,
    override val driverUsername: String,
    val category: TripIssueCategory,
    val severity: TripIssueSeverity,
    val status: TripIssueStatus,
    val description: String,
    val latitude: Double?,
    val longitude: Double?,
    val reportedBy: String,
    val reportedAt: Instant,
    val resolutionNote: String?,
    val resolvedBy: String?,
    val resolvedAt: Instant?
) : DriverScopedEvent {
    companion object {
        fun from(issue: TripIssue, trip: Trip) = TripIssueResponse(
            id = requireNotNull(issue.id),
            tripId = issue.tripId,
            tripCode = trip.code,
            driverUsername = trip.driverUsername,
            category = issue.category,
            severity = issue.severity,
            status = issue.status,
            description = issue.description,
            latitude = issue.latitude,
            longitude = issue.longitude,
            reportedBy = issue.reportedBy,
            reportedAt = issue.reportedAt,
            resolutionNote = issue.resolutionNote,
            resolvedBy = issue.resolvedBy,
            resolvedAt = issue.resolvedAt
        )
    }
}
