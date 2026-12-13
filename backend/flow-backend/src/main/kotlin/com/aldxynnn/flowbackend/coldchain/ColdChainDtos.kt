package com.aldxynnn.flowbackend.coldchain

import com.aldxynnn.flowbackend.geofence.NearestGeofenceRecommendation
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
