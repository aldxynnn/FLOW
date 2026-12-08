package com.aldxynnn.flowbackend.ops

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

data class LatLng(
    val lat: Double,
    val lng: Double
)

enum class CargoType {
    STANDARD,
    COLD_CHAIN
}

enum class SimVehicleStatus {
    ACTIVE,
    REROUTED,
    BROKEN_DOWN,
    RESCUE_EN_ROUTE,
    STALE,
    IDLE
}

enum class HazardType {
    FLOOD,
    ROADBLOCK
}

data class RouteResult(
    val coordinates: List<LatLng>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val source: String // "OSRM" or "FALLBACK"
)

data class HazardZone(
    val id: String,
    val label: String,
    val type: HazardType,
    val centerLat: Double,
    val centerLng: Double,
    val radiusMeters: Double,
    val polygon: List<List<Double>>, // GeoJSON [lng, lat] ring
    val createdAt: Instant,
    val affectedVehicleIds: List<String> = emptyList()
)

data class SimVehicleSnapshot(
    val id: String,
    val tripCode: String,
    val vehiclePlate: String,
    val corridor: String,
    val origin: String,
    val destination: String,
    val cargoType: CargoType,
    val capacityKg: Int,
    val cargoWeightKg: Int,
    val status: SimVehicleStatus,
    val latitude: Double,
    val longitude: Double,
    val bearing: Double,
    val speedKmh: Double,
    val etaMinutes: Int,
    val progressPercent: Int,
    val routeCoordinates: List<List<Double>>, // [lng, lat] pairs for deck.gl PathLayer
    val rescueForVehicleId: String? = null,
    val deadzoneRemainingSeconds: Int? = null,
    val cargoTempCelsius: Double? = null,
    val doorOpen: Boolean = false,
    val fuelPercent: Double = 80.0,
    val lastUpdatedAt: Instant
)

data class SimulatorStats(
    val totalVehicles: Int,
    val activeVehicles: Int,
    val coldChainVehicles: Int,
    val reroutedVehicles: Int,
    val brokenDownVehicles: Int,
    val rescueVehicles: Int,
    val staleVehicles: Int,
    val idleVehicles: Int,
    val bufferedPingsPending: Int,
    val batchesFlushed: Long
)

data class SimulatorTickEvent(
    val running: Boolean,
    val tickNumber: Long,
    val timestamp: Instant,
    val vehicles: List<SimVehicleSnapshot>,
    val hazards: List<HazardZone>,
    val stats: SimulatorStats
)

data class SimulatorStartRequest(
    @field:Min(20) @field:Max(50) val vehicleCount: Int = 30
)

data class HazardRequest(
    @field:NotBlank @field:Size(max = 120) val label: String,
    val type: HazardType = HazardType.FLOOD,
    @field:DecimalMin("-90.0") @field:DecimalMax("90.0") val latitude: Double,
    @field:DecimalMin("-180.0") @field:DecimalMax("180.0") val longitude: Double,
    @field:DecimalMin("500.0") @field:DecimalMax("50000.0") val radiusMeters: Double = 6_000.0,
    val polygon: List<List<Double>>? = null
)

data class ReroutedTripSummary(
    val vehicleId: String,
    val tripCode: String,
    val previousEtaMinutes: Int,
    val newEtaMinutes: Int,
    val detourDistanceKm: Double,
    val routingSource: String
)

data class HazardRerouteEvent(
    val hazard: HazardZone,
    val affectedCount: Int,
    val reroutedTrips: List<ReroutedTripSummary>,
    val timestamp: Instant
)

data class BreakdownRequest(
    @field:Size(max = 40) val vehicleId: String? = null,
    @field:Size(max = 200) val reason: String? = null
)

data class RescueDispatchedEvent(
    val brokenVehicleId: String,
    val brokenTripCode: String,
    val reason: String,
    val rescueVehicleId: String,
    val rescueVehiclePlate: String,
    val rescueCapacityKg: Int,
    val cargoWeightKg: Int,
    val cargoType: CargoType,
    val distanceToBreakdownKm: Double,
    val rescueEtaMinutes: Int,
    val handoffTripCode: String,
    val breakdownLat: Double,
    val breakdownLng: Double,
    val timestamp: Instant
)

data class DeadzoneRequest(
    @field:Size(max = 40) val vehicleId: String? = null,
    @field:Min(5) @field:Max(30) val durationSeconds: Int = 15
)

data class DeadzoneStartedResponse(
    val vehicleId: String,
    val tripCode: String,
    val durationSeconds: Int,
    val status: SimVehicleStatus,
    val startedAt: Instant,
    val expectedSyncAt: Instant
)

data class BufferedTelemetryPoint(
    val idempotencyKey: String,
    val latitude: Double,
    val longitude: Double,
    val bearing: Double,
    val speedKmh: Double,
    val recordedAt: Instant
)

data class DeadzoneSyncedEvent(
    val vehicleId: String,
    val tripCode: String,
    val bufferedPointsCount: Int,
    val uniqueSyncedCount: Int,
    val duplicatesIgnored: Int,
    val trajectory: List<List<Double>>, // [lng, lat]
    val syncedAt: Instant
)

data class SimulatorStateResponse(
    val running: Boolean,
    val tickNumber: Long,
    val vehicleCount: Int,
    val vehicles: List<SimVehicleSnapshot>,
    val hazards: List<HazardZone>,
    val stats: SimulatorStats
)

data class PrioritizedColdChainVehicle(
    val vehicleId: String,
    val tripCode: String,
    val vehiclePlate: String,
    val corridor: String,
    val cargoTempCelsius: Double?,
    val previousEtaMinutes: Int,
    val newEtaMinutes: Int,
    val prioritySpeedKmh: Double,
    val thermalRisk: Boolean,
    val latitude: Double,
    val longitude: Double
)

data class ColdChainPriorityResult(
    val prioritizedCount: Int,
    val thermalRiskCount: Int,
    val vehicles: List<PrioritizedColdChainVehicle>,
    val timestamp: Instant
)

data class RescueCandidateResult(
    val targetVehicleId: String,
    val targetTripCode: String,
    val targetVehiclePlate: String,
    val targetStatus: SimVehicleStatus,
    val cargoType: CargoType,
    val cargoWeightKg: Int,
    val targetLat: Double,
    val targetLng: Double,
    val rescueVehicleId: String,
    val rescueVehiclePlate: String,
    val rescueHub: String,
    val rescueCapacityKg: Int,
    val rescueCargoType: CargoType,
    val distanceKm: Double,
    val estimatedArrivalMinutes: Int,
    val rescueLat: Double,
    val rescueLng: Double,
    val alternativeCount: Int
)
