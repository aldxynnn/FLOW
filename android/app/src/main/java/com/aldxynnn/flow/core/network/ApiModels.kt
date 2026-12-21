package com.aldxynnn.flow.core.network

data class LoginRequest(val username: String, val password: String)

data class LoginResponse(
    val accessToken: String,
    val refreshToken: String = "",
    val tokenType: String = "Bearer",
    val expiresIn: Long = 0L,
    val role: String,
    val username: String
)

data class RefreshTokenRequest(val refreshToken: String)

data class LogoutRequest(
    val refreshToken: String? = null,
    val allDevices: Boolean? = null
)

data class Trip(
    val id: Long,
    val code: String,
    val origin: String,
    val destination: String,
    val vehiclePlate: String,
    val driverUsername: String,
    val status: String,
    val etaMinutes: Int,
    val startedAt: String?,
    val completedAt: String?,
    val latitude: Double?,
    val longitude: Double?,
    val lastLocationAt: String?,
    val originLatitude: Double? = null,
    val originLongitude: Double? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null
)

data class LocationRequest(
    val latitude: Double,
    val longitude: Double,
    val recordedAt: String? = null,
    val speedKmh: Double? = null,
    val harshBrakingCount: Int? = null,
    val rapidAccelerationCount: Int? = null,
    val overspeedCount: Int? = null
)
data class TripLocation(val latitude: Double, val longitude: Double, val recordedAt: String)

data class TripRoute(
    val tripId: Long,
    val tripCode: String,
    val status: String,
    val pointCount: Int,
    val totalDistanceMeters: Double,
    val startedAt: String?,
    val completedAt: String?,
    val coordinates: List<List<Double>>,
    val points: List<TripLocation>
)

data class TripPod(
    val id: Long,
    val tripId: Long,
    val driverUsername: String,
    val recipientName: String,
    val notes: String?,
    val hasPhoto: Boolean,
    val photoUrl: String?,
    val photoContentType: String?,
    val photoSizeBytes: Long?,
    val latitude: Double?,
    val longitude: Double?,
    val submittedBy: String,
    val submittedAt: String
)

enum class TripIssueCategory(val label: String) {
    VEHICLE_BREAKDOWN("Vehicle Breakdown"),
    TRAFFIC_DELAY("Traffic Delay"),
    ROUTE_BLOCKED("Route Blocked"),
    CARGO_DAMAGE("Cargo Damage"),
    CUSTOMER_UNAVAILABLE("Customer Unavailable"),
    OTHER("Other")
}

enum class TripIssueSeverity(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical")
}

enum class TripIssueStatus {
    OPEN,
    ACKNOWLEDGED,
    RESOLVED
}

data class ReportTripIssueRequest(
    val category: TripIssueCategory,
    val severity: TripIssueSeverity = TripIssueSeverity.MEDIUM,
    val description: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class TripIssue(
    val id: Long,
    val tripId: Long,
    val tripCode: String,
    val driverUsername: String,
    val category: TripIssueCategory,
    val severity: TripIssueSeverity,
    val status: TripIssueStatus,
    val description: String,
    val latitude: Double?,
    val longitude: Double?,
    val reportedBy: String,
    val reportedAt: String,
    val resolutionNote: String?,
    val resolvedBy: String?,
    val resolvedAt: String?
)

data class CreateTripRequest(
    val origin: String,
    val destination: String,
    val vehiclePlate: String,
    val driverUsername: String,
    val etaMinutes: Int,
    val originLatitude: Double? = null,
    val originLongitude: Double? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null
)
data class AssignTripRequest(val driverUsername: String)

data class DriverSummary(
    val username: String,
    val role: String,
    val enabled: Boolean,
    val safetyScore: Int = 100
)
data class Vehicle(val id: Long, val plateNumber: String, val model: String, val type: String, val status: String)
data class VehicleRequest(val plateNumber: String, val model: String, val type: String, val status: String = "AVAILABLE")
data class DashboardSummary(
    val activeTrips: Long,
    val assignedTrips: Long,
    val completedTrips: Long,
    val totalTrips: Long,
    val activeDrivers: Long,
    val activeVehicles: Long,
    val availableVehicles: Long
)
data class UserSummary(val id: Long, val username: String, val role: String, val enabled: Boolean)
data class CreateUserRequest(val username: String, val password: String, val role: String, val enabled: Boolean = true)
data class SetUserEnabledRequest(val enabled: Boolean)

data class ApiError(val message: String?)
