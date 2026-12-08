package com.aldxynnn.flowbackend.ops

import java.time.Instant

enum class ReplayAnomalySeverity {
    INFO,
    WARNING,
    CRITICAL
}

data class ReplayVehicleSnapshot(
    val id: String,
    val tripCode: String,
    val vehiclePlate: String,
    val corridor: String,
    val cargoType: CargoType,
    val status: SimVehicleStatus,
    val latitude: Double,
    val longitude: Double,
    val bearing: Double,
    val speedKmh: Double,
    val etaMinutes: Int,
    val progressPercent: Int,
    val cargoTempCelsius: Double?,
    val doorOpen: Boolean,
    val fuelPercent: Double?,
    val source: String = "SIMULATOR"
)

data class ReplayAnomalyMarker(
    val id: String,
    val bucketIndex: Int,
    val timestamp: Instant,
    val type: String,
    val severity: ReplayAnomalySeverity,
    val label: String,
    val vehicleId: String?,
    val latitude: Double,
    val longitude: Double
)

data class ReplayBucketMetrics(
    val activeVehicles: Int,
    val averageSpeedKmh: Double,
    val coldChainCount: Int,
    val averageCargoTempCelsius: Double?,
    val anomalyCount: Int
)

data class ReplayBucketSnapshot(
    val bucketIndex: Int,
    val timestamp: Instant,
    val vehicles: List<ReplayVehicleSnapshot>,
    val hazards: List<HazardZone>,
    val anomalies: List<ReplayAnomalyMarker>,
    val metrics: ReplayBucketMetrics
)

data class FleetReplayResponse(
    val from: Instant,
    val to: Instant,
    val bucketIntervalSeconds: Long,
    val totalBuckets: Int,
    val totalVehiclesTracked: Int,
    val totalAnomalies: Int,
    val buckets: List<ReplayBucketSnapshot>,
    val anomalies: List<ReplayAnomalyMarker>
)
