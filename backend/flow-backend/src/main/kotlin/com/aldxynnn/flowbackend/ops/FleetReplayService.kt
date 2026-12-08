package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.coldchain.ColdChainAlertSeverity
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.geofence.GeofenceEventRepository
import com.aldxynnn.flowbackend.geofence.GeofenceEventType
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Global Fleet Time-Machine Replay Service.
 *
 * Aggregates time-bucketed fleet telemetry across both the in-memory Digital Twin ring buffer
 * and persisted `trip_locations`, merged with hazard, rescue, cold-chain, anti-theft, and
 * geofence anomaly markers for synchronized multi-vehicle 3D playback.
 */
@Service
class FleetReplayService(
    private val simulatorService: FleetSimulatorService,
    private val tripLocationRepository: TripLocationRepository,
    private val tripRepository: TripRepository,
    private val geofenceEventRepository: GeofenceEventRepository,
    private val coldChainAnomalyService: ColdChainAnomalyService
) {
    @Transactional(readOnly = true)
    fun queryReplay(
        from: Instant?,
        to: Instant?,
        maxBuckets: Int = DEFAULT_MAX_BUCKETS
    ): FleetReplayResponse {
        val resolvedTo = to ?: Instant.now()
        val resolvedFrom = from ?: resolvedTo.minusSeconds(DEFAULT_WINDOW_SECONDS)

        require(resolvedFrom.isBefore(resolvedTo)) {
            "Replay 'from' timestamp must be strictly before 'to' timestamp"
        }

        val totalSpanSeconds = Duration.between(resolvedFrom, resolvedTo).seconds.coerceAtLeast(1L)
        require(totalSpanSeconds <= MAX_WINDOW_SECONDS) {
            "Replay window cannot exceed 24 hours (${MAX_WINDOW_SECONDS}s)"
        }

        val cappedBucketCount = maxBuckets.coerceIn(MIN_BUCKETS, MAX_BUCKETS)
        val bucketIntervalSeconds = ((totalSpanSeconds + cappedBucketCount - 1) / cappedBucketCount).coerceAtLeast(1L)
        val actualBucketCount = ((totalSpanSeconds / bucketIntervalSeconds).toInt() + 1).coerceIn(1, cappedBucketCount)

        // 1. Collect simulator recorded ticks in window
        val simTicks = simulatorService.getReplayHistory(resolvedFrom, resolvedTo)

        // 2. Collect persisted DB trip locations in window (bounded to MAX_DB_LOCATION_POINTS)
        val dbLocations = runCatching {
            tripLocationRepository
                .findAllByRecordedAtBetweenOrderByRecordedAtAsc(resolvedFrom, resolvedTo)
                .take(MAX_DB_LOCATION_POINTS)
        }.getOrDefault(emptyList())

        val tripsById = if (dbLocations.isNotEmpty()) {
            val tripIds = dbLocations.map { it.tripId }.distinct()
            runCatching { tripRepository.findAllById(tripIds).associateBy { it.id } }
                .getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        // 3. Collect anomalies across simulator, cold-chain/anti-theft, and geofence events
        val rawAnomalies = mutableListOf<RawAnomaly>()
        val seenAnomalyIds = mutableSetOf<String>()

        simulatorService.getReplayAnomalies(resolvedFrom, resolvedTo).forEach { a ->
            if (seenAnomalyIds.add(a.id)) {
                rawAnomalies += RawAnomaly(
                    id = a.id,
                    timestamp = a.timestamp,
                    type = a.type,
                    severity = a.severity,
                    label = a.label,
                    vehicleId = a.vehicleId,
                    latitude = a.latitude,
                    longitude = a.longitude
                )
            }
        }

        coldChainAnomalyService.listRecentAlerts(50)
            .filter { !it.occurredAt.isBefore(resolvedFrom) && !it.occurredAt.isAfter(resolvedTo) }
            .forEach { alert ->
                if (seenAnomalyIds.add(alert.id)) {
                    rawAnomalies += RawAnomaly(
                        id = alert.id,
                        timestamp = alert.occurredAt,
                        type = alert.type.name,
                        severity = when (alert.severity) {
                            ColdChainAlertSeverity.CRITICAL -> ReplayAnomalySeverity.CRITICAL
                            ColdChainAlertSeverity.WARNING -> ReplayAnomalySeverity.WARNING
                        },
                        label = alert.message,
                        vehicleId = alert.subjectId,
                        latitude = alert.latitude,
                        longitude = alert.longitude
                    )
                }
            }

        runCatching {
            geofenceEventRepository
                .findAllByOccurredAtBetweenOrderByOccurredAtAsc(resolvedFrom, resolvedTo)
                .take(MAX_ANOMALIES_RETURNED)
        }.getOrDefault(emptyList()).forEach { gfEvent ->
            val key = "GF-${gfEvent.id ?: "${gfEvent.geofenceId}-${gfEvent.subjectId}-${gfEvent.occurredAt.epochSecond}"}"
            if (seenAnomalyIds.add(key)) {
                val eventAction = if (gfEvent.eventType == GeofenceEventType.ENTER) "GEOFENCE_ENTER" else "GEOFENCE_EXIT"
                val severity = when {
                    gfEvent.zoneType == GeofenceZoneType.RESTRICTED -> ReplayAnomalySeverity.CRITICAL
                    gfEvent.eventType == GeofenceEventType.EXIT -> ReplayAnomalySeverity.WARNING
                    else -> ReplayAnomalySeverity.INFO
                }
                val dwellSuffix = gfEvent.dwellSeconds?.let { " (dwell ${it}s)" } ?: ""
                rawAnomalies += RawAnomaly(
                    id = key,
                    timestamp = gfEvent.occurredAt,
                    type = eventAction,
                    severity = severity,
                    label = "${gfEvent.vehiclePlate ?: gfEvent.subjectId} ${gfEvent.eventType.name} ${gfEvent.geofenceName}$dwellSuffix",
                    vehicleId = gfEvent.subjectId,
                    latitude = gfEvent.latitude,
                    longitude = gfEvent.longitude
                )
            }
        }

        // Helper to map any Instant within [resolvedFrom, resolvedTo] to a bucket index
        fun bucketIndexFor(ts: Instant): Int {
            val offsetSec = Duration.between(resolvedFrom, ts).seconds.coerceAtLeast(0L)
            return (offsetSec / bucketIntervalSeconds).toInt().coerceIn(0, actualBucketCount - 1)
        }

        // Group simulator ticks by bucket (keep latest tick per bucket)
        val simTickByBucket = mutableMapOf<Int, FleetSimulatorService.ReplayRecordedTick>()
        simTicks.forEach { tick ->
            val idx = bucketIndexFor(tick.timestamp)
            val existing = simTickByBucket[idx]
            if (existing == null || !tick.timestamp.isBefore(existing.timestamp)) {
                simTickByBucket[idx] = tick
            }
        }

        // Group DB locations by bucket and tripId (compute bearing & speed between consecutive points)
        val dbVehiclesByBucket = mutableMapOf<Int, MutableMap<String, ReplayVehicleSnapshot>>()
        val previousPointByTrip = mutableMapOf<Long, Pair<Instant, Pair<Double, Double>>>()

        dbLocations.forEach { loc ->
            val idx = bucketIndexFor(loc.recordedAt)
            val trip = tripsById[loc.tripId]
            val prev = previousPointByTrip[loc.tripId]
            val (bearing, speedKmh) = if (prev != null) {
                val dtSec = Duration.between(prev.first, loc.recordedAt).seconds.coerceAtLeast(1L)
                val distMeters = GeoMath.haversineMeters(
                    prev.second.first,
                    prev.second.second,
                    loc.latitude,
                    loc.longitude
                )
                val brg = if (distMeters > 1.0) {
                    GeoMath.bearingDegrees(prev.second.first, prev.second.second, loc.latitude, loc.longitude)
                } else {
                    0.0
                }
                val kmh = ((distMeters / dtSec.toDouble()) * 3.6).coerceIn(0.0, 140.0)
                brg to ((kmh * 10.0).roundToInt() / 10.0)
            } else {
                0.0 to 42.0
            }
            previousPointByTrip[loc.tripId] = loc.recordedAt to (loc.latitude to loc.longitude)

            val vehicleKey = "TRIP-${loc.tripId}"
            val isColdChain = loc.cargoTempCelsius != null
            val snap = ReplayVehicleSnapshot(
                id = vehicleKey,
                tripCode = trip?.code ?: vehicleKey,
                vehiclePlate = trip?.vehiclePlate ?: "TRIP-${loc.tripId}",
                corridor = if (trip != null) "${trip.origin} – ${trip.destination}" else "Recorded Route",
                cargoType = if (isColdChain) CargoType.COLD_CHAIN else CargoType.STANDARD,
                status = SimVehicleStatus.ACTIVE,
                latitude = loc.latitude,
                longitude = loc.longitude,
                bearing = bearing,
                speedKmh = speedKmh,
                etaMinutes = 0,
                progressPercent = 50,
                cargoTempCelsius = loc.cargoTempCelsius?.let { (it * 10.0).roundToInt() / 10.0 },
                doorOpen = loc.doorOpen == true,
                fuelPercent = loc.fuelPercent?.let { (it * 10.0).roundToInt() / 10.0 },
                source = "DATABASE"
            )
            dbVehiclesByBucket.computeIfAbsent(idx) { linkedMapOf() }[vehicleKey] = snap
        }

        // Map anomalies into buckets
        val anomaliesSorted = rawAnomalies
            .sortedBy { it.timestamp }
            .take(MAX_ANOMALIES_RETURNED)
            .map { a ->
                ReplayAnomalyMarker(
                    id = a.id,
                    bucketIndex = bucketIndexFor(a.timestamp),
                    timestamp = a.timestamp,
                    type = a.type,
                    severity = a.severity,
                    label = a.label,
                    vehicleId = a.vehicleId,
                    latitude = a.latitude,
                    longitude = a.longitude
                )
            }
        val anomaliesByBucket = anomaliesSorted.groupBy { it.bucketIndex }

        // Build chronological buckets, carrying forward last known state for smooth fleet playback
        val buckets = mutableListOf<ReplayBucketSnapshot>()
        val allTrackedVehicleIds = linkedSetOf<String>()
        val carryForwardVehicles = linkedMapOf<String, ReplayVehicleSnapshot>()
        var carryForwardHazards: List<HazardZone> = emptyList()

        val hasAnyData = simTickByBucket.isNotEmpty() || dbVehiclesByBucket.isNotEmpty() || anomaliesSorted.isNotEmpty()
        if (hasAnyData) {
            for (idx in 0 until actualBucketCount) {
                val bucketTs = resolvedFrom.plusSeconds(idx * bucketIntervalSeconds)
                    .let { if (it.isAfter(resolvedTo)) resolvedTo else it }

                simTickByBucket[idx]?.let { simTick ->
                    simTick.vehicles.forEach { v ->
                        carryForwardVehicles[v.id] = v
                    }
                    carryForwardHazards = simTick.hazards
                }

                dbVehiclesByBucket[idx]?.forEach { (id, v) ->
                    carryForwardVehicles[id] = v
                }

                val bucketVehicles = carryForwardVehicles.values.toList()
                bucketVehicles.forEach { allTrackedVehicleIds += it.id }

                val bucketAnomalies = anomaliesByBucket[idx].orEmpty()
                val movingVehicles = bucketVehicles.filter {
                    it.status != SimVehicleStatus.IDLE && it.status != SimVehicleStatus.BROKEN_DOWN
                }
                val avgSpeed = if (movingVehicles.isNotEmpty()) {
                    ((movingVehicles.map { it.speedKmh }.average() * 10.0).roundToInt() / 10.0)
                } else {
                    0.0
                }
                val coldTemps = bucketVehicles.mapNotNull { it.cargoTempCelsius }
                val avgTemp = if (coldTemps.isNotEmpty()) {
                    ((coldTemps.average() * 10.0).roundToInt() / 10.0)
                } else {
                    null
                }

                buckets += ReplayBucketSnapshot(
                    bucketIndex = idx,
                    timestamp = bucketTs,
                    vehicles = bucketVehicles,
                    hazards = carryForwardHazards,
                    anomalies = bucketAnomalies,
                    metrics = ReplayBucketMetrics(
                        activeVehicles = bucketVehicles.count { it.status != SimVehicleStatus.IDLE },
                        averageSpeedKmh = avgSpeed,
                        coldChainCount = bucketVehicles.count { it.cargoType == CargoType.COLD_CHAIN },
                        averageCargoTempCelsius = avgTemp,
                        anomalyCount = bucketAnomalies.size
                    )
                )
            }
        }

        return FleetReplayResponse(
            from = resolvedFrom,
            to = resolvedTo,
            bucketIntervalSeconds = bucketIntervalSeconds,
            totalBuckets = buckets.size,
            totalVehiclesTracked = allTrackedVehicleIds.size,
            totalAnomalies = anomaliesSorted.size,
            buckets = buckets,
            anomalies = anomaliesSorted
        )
    }

    private data class RawAnomaly(
        val id: String,
        val timestamp: Instant,
        val type: String,
        val severity: ReplayAnomalySeverity,
        val label: String,
        val vehicleId: String?,
        val latitude: Double,
        val longitude: Double
    )

    companion object {
        const val DEFAULT_WINDOW_SECONDS = 900L // 15 minutes
        const val MAX_WINDOW_SECONDS = 86_400L // 24 hours
        const val DEFAULT_MAX_BUCKETS = 90
        const val MIN_BUCKETS = 10
        const val MAX_BUCKETS = 120
        const val MAX_DB_LOCATION_POINTS = 10_000
        const val MAX_ANOMALIES_RETURNED = 200
    }
}
