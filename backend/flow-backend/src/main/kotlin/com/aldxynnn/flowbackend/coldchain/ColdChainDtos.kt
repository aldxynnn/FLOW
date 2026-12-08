package com.aldxynnn.flowbackend.coldchain

import com.aldxynnn.flowbackend.geofence.NearestGeofenceRecommendation
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Size
import java.time.Instant

enum class ColdChainAlertType {
    THERMAL_EXCURSION,
    CARGO_THEFT_RISK
}

enum class ColdChainAlertSeverity {
    WARNING,
    CRITICAL
}

data class ColdChainAlertEvent(
    val id: String,
    val type: ColdChainAlertType,
    val severity: ColdChainAlertSeverity,
    val subjectId: String,
    val vehiclePlate: String,
    val tripCode: String?,
    val latitude: Double,
    val longitude: Double,
    val cargoTempCelsius: Double?,
    val doorOpen: Boolean,
    val fuelPercent: Double?,
    val timeToSpoilageMinutes: Int?,
    val recommendedColdStorage: NearestGeofenceRecommendation?,
    val message: String,
    val acknowledged: Boolean = false,
    val occurredAt: Instant
)

data class ThermalSpikeRequest(
    @field:Size(max = 40) val vehicleId: String? = null,
    @field:DecimalMin("-20.0") @field:DecimalMax("40.0") val targetTempCelsius: Double = 11.4
)

data class DoorBreachRequest(
    @field:Size(max = 40) val vehicleId: String? = null
)
