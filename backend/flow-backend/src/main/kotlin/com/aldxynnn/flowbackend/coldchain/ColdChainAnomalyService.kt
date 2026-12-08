package com.aldxynnn.flowbackend.coldchain

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.geofence.GeofenceResponse
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import kotlin.math.roundToInt

/**
 * Cold-Chain IoT Telemetry & Anti-Theft Anomaly Engine.
 *
 * Evaluates incoming cargo temperature and door sensor telemetry in real time:
 * - `THERMAL_EXCURSION`: triggered when cargo temp > 8.0°C (or < 2.0°C for pharma freeze risk),
 *   calculating estimated `timeToSpoilageMinutes` and recommending the nearest `COLD_STORAGE` geofence.
 * - `CARGO_THEFT_RISK`: critical alert triggered when `doorOpen == true` while outside any
 *   authorized `WAREHOUSE` or `HUB` geofence.
 */
@Service
class ColdChainAnomalyService(
    private val geofenceService: GeofenceService,
    private val broadcaster: OpsEventBroadcaster,
    private val auditService: AuditService,
    private val meterRegistry: MeterRegistry
) {
    private val recentAlerts = ConcurrentLinkedDeque<ColdChainAlertEvent>()
    private val alertCooldowns = ConcurrentHashMap<String, Instant>()

    fun evaluateTelemetry(
        subjectId: String,
        vehiclePlate: String,
        tripCode: String?,
        isColdChain: Boolean,
        latitude: Double,
        longitude: Double,
        cargoTempCelsius: Double?,
        doorOpen: Boolean?,
        fuelPercent: Double?,
        containingGeofences: List<GeofenceResponse>,
        forceEmit: Boolean = false,
        now: Instant = Instant.now()
    ): List<ColdChainAlertEvent> {
        val triggered = mutableListOf<ColdChainAlertEvent>()

        // 1. Cold-Chain Thermal Excursion Check (> 8.0°C or < 2.0°C pharma band)
        if (cargoTempCelsius != null && (isColdChain || cargoTempCelsius > MAX_SAFE_TEMP_C || cargoTempCelsius < MIN_SAFE_TEMP_C)) {
            val isOverTemp = cargoTempCelsius > MAX_SAFE_TEMP_C
            val isUnderTemp = cargoTempCelsius < MIN_SAFE_TEMP_C
            if ((isOverTemp || isUnderTemp) && shouldEmit(subjectId, ColdChainAlertType.THERMAL_EXCURSION, forceEmit, now)) {
                val spoilageMinutes = estimateTimeToSpoilageMinutes(cargoTempCelsius)
                val nearestColdStorage = geofenceService.findNearestActiveByType(
                    latitude = latitude,
                    longitude = longitude,
                    zoneType = GeofenceZoneType.COLD_STORAGE
                )
                val severity = if (cargoTempCelsius >= CRITICAL_HIGH_TEMP_C || cargoTempCelsius <= CRITICAL_LOW_TEMP_C) {
                    ColdChainAlertSeverity.CRITICAL
                } else {
                    ColdChainAlertSeverity.WARNING
                }
                val excursionLabel = if (isOverTemp) {
                    "exceeded 8.0°C threshold (${formatTemp(cargoTempCelsius)})"
                } else {
                    "dropped below 2.0°C pharma freeze floor (${formatTemp(cargoTempCelsius)})"
                }
                val recommendationSuffix = nearestColdStorage?.let {
                    " Nearest cold storage: ${it.name} (${it.distanceKm} km)."
                } ?: ""

                val alert = ColdChainAlertEvent(
                    id = "CC-${UUID.randomUUID().toString().take(8).uppercase()}",
                    type = ColdChainAlertType.THERMAL_EXCURSION,
                    severity = severity,
                    subjectId = subjectId,
                    vehiclePlate = vehiclePlate,
                    tripCode = tripCode,
                    latitude = latitude,
                    longitude = longitude,
                    cargoTempCelsius = roundOneDecimal(cargoTempCelsius),
                    doorOpen = doorOpen == true,
                    fuelPercent = fuelPercent?.let(::roundOneDecimal),
                    timeToSpoilageMinutes = spoilageMinutes,
                    recommendedColdStorage = nearestColdStorage,
                    message = "$vehiclePlate cargo temperature $excursionLabel. Est. spoilage in ${spoilageMinutes} min.$recommendationSuffix",
                    occurredAt = now
                )
                recordAndBroadcast(alert)
                triggered += alert
            }
        }

        // 2. Anti-Theft Unauthorized Door Open Check (outside WAREHOUSE / HUB geofences)
        if (doorOpen == true) {
            val insideAuthorizedZone = containingGeofences.any {
                it.zoneType == GeofenceZoneType.WAREHOUSE || it.zoneType == GeofenceZoneType.HUB
            }
            if (!insideAuthorizedZone && shouldEmit(subjectId, ColdChainAlertType.CARGO_THEFT_RISK, forceEmit, now)) {
                val zoneContext = if (containingGeofences.isEmpty()) {
                    "outside all authorized warehouse/hub geofences"
                } else {
                    "inside unauthorized ${containingGeofences.first().zoneType} zone '${containingGeofences.first().name}'"
                }
                val alert = ColdChainAlertEvent(
                    id = "SEC-${UUID.randomUUID().toString().take(8).uppercase()}",
                    type = ColdChainAlertType.CARGO_THEFT_RISK,
                    severity = ColdChainAlertSeverity.CRITICAL,
                    subjectId = subjectId,
                    vehiclePlate = vehiclePlate,
                    tripCode = tripCode,
                    latitude = latitude,
                    longitude = longitude,
                    cargoTempCelsius = cargoTempCelsius?.let(::roundOneDecimal),
                    doorOpen = true,
                    fuelPercent = fuelPercent?.let(::roundOneDecimal),
                    timeToSpoilageMinutes = null,
                    recommendedColdStorage = null,
                    message = "CRITICAL: Cargo door opened on $vehiclePlate $zoneContext.",
                    occurredAt = now
                )
                recordAndBroadcast(alert)
                triggered += alert
            }
        }

        return triggered
    }

    fun listRecentAlerts(limit: Int = 30): List<ColdChainAlertEvent> =
        recentAlerts.take(limit.coerceIn(1, MAX_RECENT_ALERTS))

    fun acknowledgeAlert(alertId: String): ColdChainAlertEvent {
        val snapshot = recentAlerts.toList()
        val match = snapshot.firstOrNull { it.id == alertId }
            ?: throw NoSuchElementException("Cold-chain alert $alertId not found")
        val updated = match.copy(acknowledged = true)
        recentAlerts.clear()
        snapshot.forEach { item ->
            recentAlerts.addLast(if (item.id == alertId) updated else item)
        }
        return updated
    }

    internal fun clearState() {
        recentAlerts.clear()
        alertCooldowns.clear()
    }

    private fun shouldEmit(
        subjectId: String,
        type: ColdChainAlertType,
        forceEmit: Boolean,
        now: Instant
    ): Boolean {
        val key = "$subjectId:${type.name}"
        if (forceEmit) {
            alertCooldowns[key] = now
            return true
        }
        val last = alertCooldowns[key]
        if (last != null && Duration.between(last, now).seconds < ALERT_COOLDOWN_SECONDS) {
            return false
        }
        alertCooldowns[key] = now
        return true
    }

    private fun recordAndBroadcast(alert: ColdChainAlertEvent) {
        recentAlerts.addFirst(alert)
        while (recentAlerts.size > MAX_RECENT_ALERTS) {
            recentAlerts.pollLast()
        }

        meterRegistry.counter(
            "flow.coldchain.alerts.total",
            "type", alert.type.name.lowercase(),
            "severity", alert.severity.name.lowercase()
        ).increment()

        broadcaster.broadcast(alert.type.name, alert)
        runCatching {
            auditService.record(
                action = alert.type.name,
                entityType = "TELEMETRY",
                entityId = alert.subjectId,
                details = alert.message
            )
        }
    }

    companion object {
        const val MAX_SAFE_TEMP_C = 8.0
        const val MIN_SAFE_TEMP_C = 2.0
        private const val CRITICAL_HIGH_TEMP_C = 10.5
        private const val CRITICAL_LOW_TEMP_C = 0.5
        private const val ALERT_COOLDOWN_SECONDS = 30L
        private const val MAX_RECENT_ALERTS = 50

        internal fun estimateTimeToSpoilageMinutes(tempCelsius: Double): Int {
            return if (tempCelsius > MAX_SAFE_TEMP_C) {
                val excess = (tempCelsius - MAX_SAFE_TEMP_C).coerceAtLeast(0.1)
                (90.0 / (1.0 + excess * 0.45)).roundToInt().coerceIn(8, 90)
            } else {
                val deficit = (MIN_SAFE_TEMP_C - tempCelsius).coerceAtLeast(0.1)
                (75.0 / (1.0 + deficit * 0.55)).roundToInt().coerceIn(6, 75)
            }
        }

        private fun roundOneDecimal(value: Double): Double = (value * 10.0).roundToInt() / 10.0
        private fun formatTemp(value: Double): String = "${roundOneDecimal(value)}°C"
    }
}
