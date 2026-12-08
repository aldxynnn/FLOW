package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.coldchain.ColdChainAlertEvent
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.coldchain.DoorBreachRequest
import com.aldxynnn.flowbackend.coldchain.ThermalSpikeRequest
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.MeterRegistry
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * In-memory Real-Road Digital Twin Fleet Simulator & God-Mode Chaos Engine.
 *
 * Keeps all virtual fleet telemetry in memory at 1-second WebSocket ticks over `/ws/ops`,
 * and flushes telemetry snapshots in bounded batches every 5 seconds to avoid DB bloat.
 */
@Service
class FleetSimulatorService(
    private val routingService: OsrmRoutingService,
    private val broadcaster: OpsEventBroadcaster,
    private val auditService: AuditService,
    private val tripRepository: TripRepository,
    private val tripLocationRepository: TripLocationRepository,
    private val meterRegistry: MeterRegistry,
    @Value("\${flow.simulator.auto-start:false}") private val autoStart: Boolean = false,
    private val geofenceService: GeofenceService? = null,
    private val coldChainAnomalyService: ColdChainAnomalyService? = null,
    private val telemetryBatchWriter: TelemetryBatchWriter? = null
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private data class CorridorSpec(
        val name: String,
        val origin: String,
        val destination: String,
        val waypoints: List<LatLng>
    )

    internal class SimVehicleState(
        val id: String,
        val tripCode: String,
        val vehiclePlate: String,
        val corridor: String,
        var origin: String,
        var destination: String,
        val cargoType: CargoType,
        val capacityKg: Int,
        var cargoWeightKg: Int,
        var status: SimVehicleStatus,
        var route: List<LatLng>,
        var routeIndex: Int,
        var latitude: Double,
        var longitude: Double,
        var bearing: Double,
        var speedKmh: Double,
        var etaMinutes: Int,
        var rescueForVehicleId: String? = null,
        var deadzoneUntil: Instant? = null,
        var reportedLatitude: Double = latitude,
        var reportedLongitude: Double = longitude,
        var reportedBearing: Double = bearing,
        var deadzoneSeq: Long = 0L,
        val deadzoneBuffer: MutableList<BufferedTelemetryPoint> = mutableListOf(),
        var cargoTempCelsius: Double? = null,
        var doorOpen: Boolean = false,
        var fuelPercent: Double = 82.0,
        var lastUpdatedAt: Instant = Instant.now()
    ) {
        fun progressPercent(): Int {
            if (status == SimVehicleStatus.IDLE) return 0
            if (route.size <= 1) return 100
            return ((routeIndex.toDouble() / (route.size - 1).toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }

        fun toSnapshot(now: Instant): SimVehicleSnapshot {
            val isStale = status == SimVehicleStatus.STALE && deadzoneUntil != null
            val lat = if (isStale) reportedLatitude else latitude
            val lng = if (isStale) reportedLongitude else longitude
            val brg = if (isStale) reportedBearing else bearing
            val dzRemaining = if (isStale && deadzoneUntil != null) {
                ((deadzoneUntil!!.toEpochMilli() - now.toEpochMilli()) / 1000L).toInt().coerceAtLeast(0)
            } else {
                null
            }

            return SimVehicleSnapshot(
                id = id,
                tripCode = tripCode,
                vehiclePlate = vehiclePlate,
                corridor = corridor,
                origin = origin,
                destination = destination,
                cargoType = cargoType,
                capacityKg = capacityKg,
                cargoWeightKg = cargoWeightKg,
                status = status,
                latitude = lat,
                longitude = lng,
                bearing = brg,
                speedKmh = if (status == SimVehicleStatus.BROKEN_DOWN || status == SimVehicleStatus.IDLE) 0.0 else speedKmh,
                etaMinutes = etaMinutes,
                progressPercent = progressPercent(),
                routeCoordinates = route.map { listOf(it.lng, it.lat) },
                rescueForVehicleId = rescueForVehicleId,
                deadzoneRemainingSeconds = dzRemaining,
                cargoTempCelsius = cargoTempCelsius?.let { (it * 10.0).roundToInt() / 10.0 },
                doorOpen = doorOpen,
                fuelPercent = (fuelPercent * 10.0).roundToInt() / 10.0,
                lastUpdatedAt = lastUpdatedAt
            )
        }
    }

    private data class TelemetrySnapshotRecord(
        val vehicleId: String,
        val latitude: Double,
        val longitude: Double,
        val recordedAt: Instant,
        val idempotencyKey: String? = null
    )

    internal data class ReplayRecordedTick(
        val timestamp: Instant,
        val vehicles: List<ReplayVehicleSnapshot>,
        val hazards: List<HazardZone>
    )

    internal data class ReplayRecordedAnomaly(
        val id: String,
        val timestamp: Instant,
        val type: String,
        val severity: ReplayAnomalySeverity,
        val label: String,
        val vehicleId: String?,
        val latitude: Double,
        val longitude: Double
    )

    private val running = AtomicBoolean(false)
    private val tickCounter = AtomicLong(0L)
    private val batchesFlushed = AtomicLong(0L)
    private val vehicles = ConcurrentHashMap<String, SimVehicleState>()
    private val hazards = ConcurrentHashMap<String, HazardZone>()
    private val pendingBatchBuffer = ConcurrentLinkedQueue<TelemetrySnapshotRecord>()
    private val processedIdempotencyKeys = ConcurrentHashMap.newKeySet<String>()
    private val replayHistory = ConcurrentLinkedDeque<ReplayRecordedTick>()
    private val replayAnomalies = ConcurrentLinkedDeque<ReplayRecordedAnomaly>()

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "flow-fleet-simulator").apply { isDaemon = true }
    }

    @Volatile
    private var tickFuture: ScheduledFuture<*>? = null

    @Volatile
    private var batchFlushFuture: ScheduledFuture<*>? = null

    @PostConstruct
    fun maybeAutoStart() {
        if (autoStart) {
            log.info("Auto-starting FLOW Digital Twin Fleet Simulator (30 vehicles)")
            start(30)
        }
    }

    @PreDestroy
    fun shutdown() {
        stop()
        scheduler.shutdownNow()
    }

    @Synchronized
    fun start(vehicleCount: Int = 30): SimulatorStateResponse {
        val clampedCount = vehicleCount.coerceIn(MIN_VEHICLES, MAX_VEHICLES)
        if (running.get() && vehicles.values.count { it.status != SimVehicleStatus.IDLE } == clampedCount) {
            return getState()
        }

        stopLoopsOnly()
        hazards.clear()
        vehicles.clear()
        pendingBatchBuffer.clear()
        processedIdempotencyKeys.clear()
        replayHistory.clear()
        replayAnomalies.clear()
        tickCounter.set(0L)

        initializeFleet(clampedCount)
        seedInitialReplayTrail(Instant.now())
        running.set(true)

        tickFuture = scheduler.scheduleAtFixedRate(
            { runCatching { tick(Instant.now()) }.onFailure { log.warn("Simulator tick error: {}", it.message) } },
            1L,
            1L,
            TimeUnit.SECONDS
        )
        batchFlushFuture = scheduler.scheduleAtFixedRate(
            { runCatching { flushTelemetryBatch() }.onFailure { log.warn("Simulator batch flush error: {}", it.message) } },
            5L,
            5L,
            TimeUnit.SECONDS
        )

        auditService.record(
            action = "SIMULATOR_STARTED",
            entityType = "SIMULATOR",
            details = "Started Digital Twin simulator with $clampedCount active vehicles + ${RESERVE_HUBS.size} standby rescue hubs"
        )

        val state = getState()
        broadcaster.broadcast("simulator.tick", toTickEvent(Instant.now()))
        return state
    }

    @Synchronized
    fun stop(): SimulatorStateResponse {
        val wasRunning = running.getAndSet(false)
        stopLoopsOnly()
        if (wasRunning) {
            flushTelemetryBatch()
            auditService.record(
                action = "SIMULATOR_STOPPED",
                entityType = "SIMULATOR",
                details = "Stopped Digital Twin simulator at tick ${tickCounter.get()}"
            )
            broadcaster.broadcast("simulator.tick", toTickEvent(Instant.now()))
        }
        return getState()
    }

    fun getState(now: Instant = Instant.now()): SimulatorStateResponse {
        val snapshots = vehicles.values
            .sortedBy { it.id }
            .map { it.toSnapshot(now) }
        return SimulatorStateResponse(
            running = running.get(),
            tickNumber = tickCounter.get(),
            vehicleCount = snapshots.count { it.status != SimVehicleStatus.IDLE },
            vehicles = snapshots,
            hazards = hazards.values.sortedByDescending { it.createdAt },
            stats = buildStats(snapshots)
        )
    }

    fun isRunning(): Boolean = running.get()

    internal fun getReplayHistory(from: Instant, to: Instant): List<ReplayRecordedTick> =
        replayHistory.filter { !it.timestamp.isBefore(from) && !it.timestamp.isAfter(to) }

    internal fun getReplayAnomalies(from: Instant, to: Instant): List<ReplayRecordedAnomaly> =
        replayAnomalies.filter { !it.timestamp.isBefore(from) && !it.timestamp.isAfter(to) }

    internal fun recordReplaySnapshot(now: Instant = Instant.now()) {
        val vehicleSnaps = vehicles.values
            .sortedBy { it.id }
            .map { v ->
                val snap = v.toSnapshot(now)
                ReplayVehicleSnapshot(
                    id = snap.id,
                    tripCode = snap.tripCode,
                    vehiclePlate = snap.vehiclePlate,
                    corridor = snap.corridor,
                    cargoType = snap.cargoType,
                    status = snap.status,
                    latitude = snap.latitude,
                    longitude = snap.longitude,
                    bearing = snap.bearing,
                    speedKmh = snap.speedKmh,
                    etaMinutes = snap.etaMinutes,
                    progressPercent = snap.progressPercent,
                    cargoTempCelsius = snap.cargoTempCelsius,
                    doorOpen = snap.doorOpen,
                    fuelPercent = snap.fuelPercent,
                    source = "SIMULATOR"
                )
            }
        replayHistory.addLast(
            ReplayRecordedTick(
                timestamp = now,
                vehicles = vehicleSnaps,
                hazards = hazards.values.sortedByDescending { it.createdAt }
            )
        )
        while (replayHistory.size > MAX_REPLAY_TICKS) {
            replayHistory.pollFirst()
        }
    }

    private fun recordReplayAnomaly(anomaly: ReplayRecordedAnomaly) {
        replayAnomalies.addLast(anomaly)
        while (replayAnomalies.size > MAX_REPLAY_ANOMALIES) {
            replayAnomalies.pollFirst()
        }
    }

    private fun seedInitialReplayTrail(now: Instant) {
        // Seed 12 compact historical frames (past 60s at 5s intervals) along each active vehicle's corridor
        // so Time-Machine Replay is immediately scrubbable once the simulator starts.
        val stepsBack = 12
        for (step in stepsBack downTo 0) {
            val ts = now.minusSeconds(step * 5L)
            val frameVehicles = vehicles.values.sortedBy { it.id }.map { v ->
                val idx = if (v.status == SimVehicleStatus.IDLE || v.route.size <= 1) {
                    v.routeIndex
                } else {
                    (v.routeIndex - step).coerceAtLeast(0)
                }
                val pos = v.route.getOrElse(idx) { LatLng(v.latitude, v.longitude) }
                val nextPos = v.route.getOrElse((idx + 1).coerceAtMost(v.route.lastIndex)) { pos }
                val brg = if (pos != nextPos) GeoMath.bearingDegrees(pos.lat, pos.lng, nextPos.lat, nextPos.lng) else v.bearing
                val progress = if (v.status == SimVehicleStatus.IDLE || v.route.size <= 1) {
                    0
                } else {
                    ((idx.toDouble() / (v.route.size - 1).toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
                }
                ReplayVehicleSnapshot(
                    id = v.id,
                    tripCode = v.tripCode,
                    vehiclePlate = v.vehiclePlate,
                    corridor = v.corridor,
                    cargoType = v.cargoType,
                    status = v.status,
                    latitude = pos.lat,
                    longitude = pos.lng,
                    bearing = brg,
                    speedKmh = if (v.status == SimVehicleStatus.IDLE) 0.0 else v.speedKmh,
                    etaMinutes = (v.etaMinutes + step).coerceAtLeast(1),
                    progressPercent = progress,
                    cargoTempCelsius = v.cargoTempCelsius?.let { ((it * 10.0).roundToInt() / 10.0) },
                    doorOpen = v.doorOpen,
                    fuelPercent = ((v.fuelPercent + step * 0.05).coerceAtMost(100.0) * 10.0).roundToInt() / 10.0,
                    source = "SIMULATOR"
                )
            }
            replayHistory.addLast(
                ReplayRecordedTick(
                    timestamp = ts,
                    vehicles = frameVehicles,
                    hazards = emptyList()
                )
            )
        }
    }

    /** Advances all simulated vehicles by one 1-second tick. Visible for unit testing. */
    internal fun tick(now: Instant = Instant.now()): SimulatorTickEvent {
        val currentTick = tickCounter.incrementAndGet()
        meterRegistry.counter("flow.simulator.ticks.total").increment()

        vehicles.values.forEach { vehicle ->
            synchronized(vehicle) {
                when (vehicle.status) {
                    SimVehicleStatus.ACTIVE,
                    SimVehicleStatus.REROUTED,
                    SimVehicleStatus.RESCUE_EN_ROUTE -> {
                        advanceVehicle(vehicle, now)
                        updateSimulatedIotSensors(vehicle, currentTick)
                        enqueueSnapshot(vehicle, now)
                        evaluateSpatialAndColdChain(vehicle, now)
                    }
                    SimVehicleStatus.STALE -> {
                        // Continue moving internally while buffering GPS pings offline with idempotency keys
                        advanceVehicle(vehicle, now)
                        vehicle.deadzoneSeq += 1
                        val key = "dz-${vehicle.id}-${vehicle.deadzoneSeq}-${now.epochSecond}"
                        vehicle.deadzoneBuffer += BufferedTelemetryPoint(
                            idempotencyKey = key,
                            latitude = vehicle.latitude,
                            longitude = vehicle.longitude,
                            bearing = vehicle.bearing,
                            speedKmh = vehicle.speedKmh,
                            recordedAt = now
                        )
                        val until = vehicle.deadzoneUntil
                        if (until != null && !now.isBefore(until)) {
                            flushDeadzoneBufferLocked(vehicle, now)
                        }
                    }
                    SimVehicleStatus.BROKEN_DOWN,
                    SimVehicleStatus.IDLE -> {
                        // Stationary
                    }
                }
            }
        }

        val event = toTickEvent(now, currentTick)
        recordReplaySnapshot(now)
        broadcaster.broadcast("simulator.tick", event)
        return event
    }

    /**
     * Flushes buffered telemetry snapshots every 5 seconds in a single bounded batch
     * to prevent per-ping write amplification on Neon PostgreSQL.
     */
    internal fun flushTelemetryBatch(): Int {
        val batch = mutableListOf<TelemetrySnapshotRecord>()
        while (batch.size < MAX_BATCH_FLUSH_SIZE) {
            val next = pendingBatchBuffer.poll() ?: break
            batch += next
        }
        if (batch.isEmpty()) return 0

        // Persist a compact representative snapshot if there is a live IN_PROGRESS DB trip
        // without spamming the database with thousands of virtual rows.
        runCatching {
            val activeDbTrips = tripRepository.findAllByOrderByIdDesc()
                .filter { it.status == TripStatus.IN_PROGRESS }
            if (activeDbTrips.isNotEmpty()) {
                val idempotentPoints = batch.filter { it.idempotencyKey != null }
                if (idempotentPoints.isNotEmpty()) {
                    val targetTripId = activeDbTrips.first().id
                    if (targetTripId != null) {
                        val toPersist = idempotentPoints.mapNotNull { rec ->
                            val key = rec.idempotencyKey ?: return@mapNotNull null
                            if (tripLocationRepository.existsByIdempotencyKey(key)) {
                                null
                            } else {
                                TripLocation(
                                    tripId = targetTripId,
                                    latitude = rec.latitude,
                                    longitude = rec.longitude,
                                    recordedAt = rec.recordedAt,
                                    idempotencyKey = key
                                )
                            }
                        }
                        if (toPersist.isNotEmpty()) {
                            tripLocationRepository.saveAll(toPersist)
                        }
                    }
                }
            }
        }.onFailure { err ->
            log.debug("Optional DB batch sync skipped: {}", err.message)
        }

        batchesFlushed.incrementAndGet()
        meterRegistry.counter("flow.simulator.batches.flushed").increment()
        return batch.size
    }

    fun injectHazard(request: HazardRequest, now: Instant = Instant.now()): HazardRerouteEvent {
        ensureFleetInitialized()

        val polygon = if (!request.polygon.isNullOrEmpty() && request.polygon.size >= 3) {
            request.polygon
        } else {
            GeoMath.circlePolygon(request.latitude, request.longitude, request.radiusMeters)
        }

        val hazardId = "HZ-${UUID.randomUUID().toString().take(8).uppercase()}"
        val baseHazard = HazardZone(
            id = hazardId,
            label = request.label.trim(),
            type = request.type,
            centerLat = request.latitude,
            centerLng = request.longitude,
            radiusMeters = request.radiusMeters,
            polygon = polygon,
            createdAt = now
        )

        val reroutedSummaries = mutableListOf<ReroutedTripSummary>()
        val affectedIds = mutableListOf<String>()

        vehicles.values
            .sortedBy { it.id }
            .forEach { vehicle ->
                synchronized(vehicle) {
                    if (vehicle.status != SimVehicleStatus.ACTIVE && vehicle.status != SimVehicleStatus.REROUTED) {
                        return@forEach
                    }
                    val remainingPoints = vehicle.route.drop(vehicle.routeIndex.coerceAtMost(vehicle.route.lastIndex))
                    val intersects = remainingPoints.any { pt ->
                        GeoMath.isPointInHazard(pt.lat, pt.lng, baseHazard)
                    }
                    if (!intersects) return@forEach

                    val currentPos = LatLng(vehicle.latitude, vehicle.longitude)
                    val destinationPos = vehicle.route.last()
                    val previousEta = vehicle.etaMinutes

                    val detourRoute = routingService.getRoute(listOf(currentPos, destinationPos), avoidZone = baseHazard)
                    val newEta = ceil(detourRoute.durationSeconds / 60.0).toInt().coerceAtLeast(previousEta + 8)

                    vehicle.route = detourRoute.coordinates
                    vehicle.routeIndex = 0
                    vehicle.etaMinutes = newEta
                    vehicle.status = SimVehicleStatus.REROUTED
                    vehicle.lastUpdatedAt = now
                    if (detourRoute.coordinates.size >= 2) {
                        vehicle.bearing = GeoMath.bearingDegrees(
                            detourRoute.coordinates[0].lat,
                            detourRoute.coordinates[0].lng,
                            detourRoute.coordinates[1].lat,
                            detourRoute.coordinates[1].lng
                        )
                    }

                    affectedIds += vehicle.id
                    reroutedSummaries += ReroutedTripSummary(
                        vehicleId = vehicle.id,
                        tripCode = vehicle.tripCode,
                        previousEtaMinutes = previousEta,
                        newEtaMinutes = newEta,
                        detourDistanceKm = ((detourRoute.distanceMeters / 100.0).roundToInt() / 10.0),
                        routingSource = detourRoute.source
                    )
                }
            }

        val finalHazard = baseHazard.copy(affectedVehicleIds = affectedIds)
        hazards[hazardId] = finalHazard

        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "hazard").increment()
        auditService.record(
            action = "HAZARD_REROUTE",
            entityType = "SIMULATOR",
            entityId = hazardId,
            details = "Injected ${finalHazard.type} hazard '${finalHazard.label}' (${finalHazard.radiusMeters.toInt()}m); rerouted ${reroutedSummaries.size} trips"
        )

        val event = HazardRerouteEvent(
            hazard = finalHazard,
            affectedCount = reroutedSummaries.size,
            reroutedTrips = reroutedSummaries,
            timestamp = now
        )
        recordReplayAnomaly(
            ReplayRecordedAnomaly(
                id = finalHazard.id,
                timestamp = now,
                type = "HAZARD_REROUTE",
                severity = ReplayAnomalySeverity.CRITICAL,
                label = "${finalHazard.type}: ${finalHazard.label} (${reroutedSummaries.size} rerouted)",
                vehicleId = affectedIds.firstOrNull(),
                latitude = finalHazard.centerLat,
                longitude = finalHazard.centerLng
            )
        )
        recordReplaySnapshot(now)
        broadcaster.broadcast("HAZARD_REROUTE", event)
        broadcaster.broadcast("simulator.tick", toTickEvent(now))
        return event
    }

    fun clearHazards(now: Instant = Instant.now()): SimulatorStateResponse {
        hazards.clear()
        broadcaster.broadcast("simulator.tick", toTickEvent(now))
        return getState(now)
    }

    /**
     * Registers a hazard zone on the Digital Twin map and identifies intersecting active vehicles
     * without immediately rerouting them (used by agentic tool `create_hazard_zone` so
     * `reroute_affected_trips(hazardId)` can execute as an explicit, traceable second step).
     */
    fun registerHazardZone(request: HazardRequest, now: Instant = Instant.now()): HazardZone {
        ensureFleetInitialized()

        val polygon = if (!request.polygon.isNullOrEmpty() && request.polygon.size >= 3) {
            request.polygon
        } else {
            GeoMath.circlePolygon(request.latitude, request.longitude, request.radiusMeters)
        }

        val hazardId = "HZ-${UUID.randomUUID().toString().take(8).uppercase()}"
        val baseHazard = HazardZone(
            id = hazardId,
            label = request.label.trim(),
            type = request.type,
            centerLat = request.latitude,
            centerLng = request.longitude,
            radiusMeters = request.radiusMeters,
            polygon = polygon,
            createdAt = now
        )

        val intersectingIds = vehicles.values
            .sortedBy { it.id }
            .filter { vehicle ->
                synchronized(vehicle) {
                    if (vehicle.status != SimVehicleStatus.ACTIVE && vehicle.status != SimVehicleStatus.REROUTED) {
                        return@filter false
                    }
                    val remainingPoints = vehicle.route.drop(vehicle.routeIndex.coerceAtMost(vehicle.route.lastIndex))
                    remainingPoints.any { pt -> GeoMath.isPointInHazard(pt.lat, pt.lng, baseHazard) }
                }
            }
            .map { it.id }

        val finalHazard = baseHazard.copy(affectedVehicleIds = intersectingIds)
        hazards[hazardId] = finalHazard

        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "hazard_zone").increment()
        auditService.record(
            action = "HAZARD_ZONE_CREATED",
            entityType = "SIMULATOR",
            entityId = hazardId,
            details = "Created ${finalHazard.type} hazard '${finalHazard.label}' (${finalHazard.radiusMeters.toInt()}m); ${intersectingIds.size} vehicle(s) intersecting"
        )
        broadcaster.broadcast("simulator.tick", toTickEvent(now))
        return finalHazard
    }

    /**
     * Reroutes all active/rerouted vehicles whose remaining corridor intersects the specified hazard zone.
     */
    fun rerouteTripsForHazard(hazardId: String, now: Instant = Instant.now()): HazardRerouteEvent {
        ensureFleetInitialized()
        val normalizedId = hazardId.trim().uppercase()
        val existing = hazards[normalizedId]
            ?: throw NoSuchElementException("Hazard zone $hazardId not found")

        val reroutedSummaries = mutableListOf<ReroutedTripSummary>()
        val affectedIds = mutableListOf<String>()

        vehicles.values
            .sortedBy { it.id }
            .forEach { vehicle ->
                synchronized(vehicle) {
                    if (vehicle.status != SimVehicleStatus.ACTIVE && vehicle.status != SimVehicleStatus.REROUTED) {
                        return@forEach
                    }
                    val remainingPoints = vehicle.route.drop(vehicle.routeIndex.coerceAtMost(vehicle.route.lastIndex))
                    val intersects = remainingPoints.any { pt ->
                        GeoMath.isPointInHazard(pt.lat, pt.lng, existing)
                    }
                    if (!intersects) return@forEach

                    val currentPos = LatLng(vehicle.latitude, vehicle.longitude)
                    val destinationPos = vehicle.route.last()
                    val previousEta = vehicle.etaMinutes

                    val detourRoute = routingService.getRoute(listOf(currentPos, destinationPos), avoidZone = existing)
                    val newEta = ceil(detourRoute.durationSeconds / 60.0).toInt().coerceAtLeast(previousEta + 8)

                    vehicle.route = detourRoute.coordinates
                    vehicle.routeIndex = 0
                    vehicle.etaMinutes = newEta
                    vehicle.status = SimVehicleStatus.REROUTED
                    vehicle.lastUpdatedAt = now
                    if (detourRoute.coordinates.size >= 2) {
                        vehicle.bearing = GeoMath.bearingDegrees(
                            detourRoute.coordinates[0].lat,
                            detourRoute.coordinates[0].lng,
                            detourRoute.coordinates[1].lat,
                            detourRoute.coordinates[1].lng
                        )
                    }

                    affectedIds += vehicle.id
                    reroutedSummaries += ReroutedTripSummary(
                        vehicleId = vehicle.id,
                        tripCode = vehicle.tripCode,
                        previousEtaMinutes = previousEta,
                        newEtaMinutes = newEta,
                        detourDistanceKm = ((detourRoute.distanceMeters / 100.0).roundToInt() / 10.0),
                        routingSource = detourRoute.source
                    )
                }
            }

        val updatedHazard = existing.copy(
            affectedVehicleIds = (existing.affectedVehicleIds + affectedIds).distinct()
        )
        hazards[normalizedId] = updatedHazard

        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "hazard_reroute").increment()
        auditService.record(
            action = "HAZARD_REROUTE",
            entityType = "SIMULATOR",
            entityId = normalizedId,
            details = "Rerouted ${reroutedSummaries.size} trip(s) around hazard '${updatedHazard.label}'"
        )

        val event = HazardRerouteEvent(
            hazard = updatedHazard,
            affectedCount = reroutedSummaries.size,
            reroutedTrips = reroutedSummaries,
            timestamp = now
        )
        broadcaster.broadcast("HAZARD_REROUTE", event)
        broadcaster.broadcast("simulator.tick", toTickEvent(now))
        return event
    }

    /**
     * Prioritizes all active COLD_CHAIN vehicles by granting express lane speed boost,
     * tightening ETAs, and flagging any units currently experiencing thermal excursion risk.
     */
    fun prioritizeColdChainFleet(now: Instant = Instant.now()): ColdChainPriorityResult {
        ensureFleetInitialized()
        val prioritized = mutableListOf<PrioritizedColdChainVehicle>()

        vehicles.values
            .sortedBy { it.id }
            .forEach { vehicle ->
                synchronized(vehicle) {
                    if (vehicle.cargoType != CargoType.COLD_CHAIN) return@forEach
                    if (vehicle.status == SimVehicleStatus.IDLE || vehicle.status == SimVehicleStatus.BROKEN_DOWN) {
                        return@forEach
                    }
                    val prevEta = vehicle.etaMinutes
                    val boostedSpeed = (vehicle.speedKmh * 1.12).coerceIn(72.0, 88.0)
                    val newEta = (prevEta * 0.85).roundToInt().coerceAtLeast(5)
                    vehicle.speedKmh = (boostedSpeed * 10.0).roundToInt() / 10.0
                    vehicle.etaMinutes = newEta
                    vehicle.lastUpdatedAt = now

                    val temp = vehicle.cargoTempCelsius
                    val thermalRisk = temp != null && (temp > 8.0 || temp < 2.0)
                    prioritized += PrioritizedColdChainVehicle(
                        vehicleId = vehicle.id,
                        tripCode = vehicle.tripCode,
                        vehiclePlate = vehicle.vehiclePlate,
                        corridor = vehicle.corridor,
                        cargoTempCelsius = temp?.let { (it * 10.0).roundToInt() / 10.0 },
                        previousEtaMinutes = prevEta,
                        newEtaMinutes = newEta,
                        prioritySpeedKmh = vehicle.speedKmh,
                        thermalRisk = thermalRisk,
                        latitude = vehicle.latitude,
                        longitude = vehicle.longitude
                    )
                }
            }

        auditService.record(
            action = "COLD_CHAIN_PRIORITIZED",
            entityType = "SIMULATOR",
            details = "Prioritized ${prioritized.size} active cold-chain vehicles (${prioritized.count { it.thermalRisk }} with thermal risk)"
        )
        broadcaster.broadcast("simulator.tick", toTickEvent(now))

        return ColdChainPriorityResult(
            prioritizedCount = prioritized.size,
            thermalRiskCount = prioritized.count { it.thermalRisk },
            vehicles = prioritized,
            timestamp = now
        )
    }

    /**
     * Finds the nearest available standby IDLE rescue vehicle with sufficient capacity
     * (and matching COLD_CHAIN capability when required) for a given simulated vehicle ID or trip code.
     */
    fun findRescueCandidate(tripOrVehicleRef: String? = null, now: Instant = Instant.now()): RescueCandidateResult {
        ensureFleetInitialized()
        val ref = tripOrVehicleRef?.trim()?.takeIf { it.isNotEmpty() && !it.equals("auto", ignoreCase = true) }

        val target = if (ref != null) {
            vehicles.values.firstOrNull {
                it.id.equals(ref, ignoreCase = true) ||
                    it.tripCode.equals(ref, ignoreCase = true) ||
                    it.vehiclePlate.equals(ref, ignoreCase = true)
            } ?: throw NoSuchElementException("Trip or vehicle '$ref' not found in active fleet")
        } else {
            vehicles.values.sortedBy { it.id }.firstOrNull { it.status == SimVehicleStatus.BROKEN_DOWN }
                ?: vehicles.values.sortedBy { it.id }.firstOrNull {
                    it.status == SimVehicleStatus.ACTIVE || it.status == SimVehicleStatus.REROUTED
                }
                ?: throw IllegalStateException("No active or broken-down vehicle available for rescue lookup")
        }

        val targetSnapshot = synchronized(target) { target.toSnapshot(now) }
        val requiredCapacity = targetSnapshot.cargoWeightKg.coerceAtLeast(1_000)

        val idleCandidates = vehicles.values.filter {
            it.status == SimVehicleStatus.IDLE && it.capacityKg >= requiredCapacity
        }
        val preferred = if (targetSnapshot.cargoType == CargoType.COLD_CHAIN) {
            idleCandidates.filter { it.cargoType == CargoType.COLD_CHAIN }.ifEmpty { idleCandidates }
        } else {
            idleCandidates
        }

        val ranked = preferred
            .map { candidate ->
                val distMeters = GeoMath.haversineMeters(
                    candidate.latitude,
                    candidate.longitude,
                    targetSnapshot.latitude,
                    targetSnapshot.longitude
                )
                candidate to distMeters
            }
            .sortedBy { it.second }

        val bestPair = ranked.firstOrNull()
            ?: throw IllegalStateException("No standby rescue vehicle with capacity >= ${requiredCapacity}kg is available")

        val (best, distMeters) = bestPair
        val etaMinutes = ceil((distMeters / 18.0) / 60.0).toInt().coerceAtLeast(6)

        return RescueCandidateResult(
            targetVehicleId = targetSnapshot.id,
            targetTripCode = targetSnapshot.tripCode,
            targetVehiclePlate = targetSnapshot.vehiclePlate,
            targetStatus = targetSnapshot.status,
            cargoType = targetSnapshot.cargoType,
            cargoWeightKg = requiredCapacity,
            targetLat = targetSnapshot.latitude,
            targetLng = targetSnapshot.longitude,
            rescueVehicleId = best.id,
            rescueVehiclePlate = best.vehiclePlate,
            rescueHub = best.corridor,
            rescueCapacityKg = best.capacityKg,
            rescueCargoType = best.cargoType,
            distanceKm = ((distMeters / 100.0).roundToInt() / 10.0),
            estimatedArrivalMinutes = etaMinutes,
            rescueLat = best.latitude,
            rescueLng = best.longitude,
            alternativeCount = (ranked.size - 1).coerceAtLeast(0)
        )
    }

    fun getLatestHazard(): HazardZone? =
        hazards.values.maxByOrNull { it.createdAt }

    fun triggerBreakdown(request: BreakdownRequest, now: Instant = Instant.now()): RescueDispatchedEvent {
        ensureFleetInitialized()

        val target = if (!request.vehicleId.isNullOrBlank()) {
            vehicles[request.vehicleId.trim().uppercase()]
                ?: throw NoSuchElementException("Simulated vehicle ${request.vehicleId} not found")
        } else {
            vehicles.values
                .sortedBy { it.id }
                .firstOrNull { it.status == SimVehicleStatus.ACTIVE || it.status == SimVehicleStatus.REROUTED }
                ?: throw IllegalStateException("No active simulated vehicle available for breakdown")
        }

        val breakdownLat: Double
        val breakdownLng: Double
        val destinationPos: LatLng
        val originalDestination: String
        val requiredCapacity: Int
        val brokenCargoType: CargoType
        val brokenId: String
        val brokenTripCode: String

        synchronized(target) {
            if (target.status == SimVehicleStatus.IDLE) {
                throw IllegalStateException("Cannot trigger breakdown on idle standby vehicle ${target.id}")
            }
            target.status = SimVehicleStatus.BROKEN_DOWN
            target.speedKmh = 0.0
            target.lastUpdatedAt = now
            breakdownLat = target.latitude
            breakdownLng = target.longitude
            destinationPos = target.route.last()
            originalDestination = target.destination
            requiredCapacity = target.cargoWeightKg
            brokenCargoType = target.cargoType
            brokenId = target.id
            brokenTripCode = target.tripCode
        }

        // Autonomous Rescue Optimizer: select nearest IDLE vehicle with sufficient capacity
        // (preferring matching COLD_CHAIN capability if cargo is COLD_CHAIN).
        val idleCandidates = vehicles.values.filter {
            it.status == SimVehicleStatus.IDLE && it.capacityKg >= requiredCapacity
        }
        val preferredCandidates = if (brokenCargoType == CargoType.COLD_CHAIN) {
            idleCandidates.filter { it.cargoType == CargoType.COLD_CHAIN }.ifEmpty { idleCandidates }
        } else {
            idleCandidates
        }

        val rescueVehicle = preferredCandidates.minByOrNull { candidate ->
            GeoMath.haversineMeters(candidate.latitude, candidate.longitude, breakdownLat, breakdownLng)
        } ?: throw IllegalStateException(
            "No idle rescue vehicle with capacity >= ${requiredCapacity}kg is currently available"
        )

        val distanceToBreakdownMeters = GeoMath.haversineMeters(
            rescueVehicle.latitude,
            rescueVehicle.longitude,
            breakdownLat,
            breakdownLng
        )
        val interceptRoute = routingService.getRoute(
            listOf(
                LatLng(rescueVehicle.latitude, rescueVehicle.longitude),
                LatLng(breakdownLat, breakdownLng),
                destinationPos
            )
        )
        val rescueEtaMinutes = ceil((distanceToBreakdownMeters / 18.0) / 60.0).toInt().coerceAtLeast(6)
        val handoffTripCode = "RSC-${brokenTripCode.takeLast(6)}-${UUID.randomUUID().toString().take(4).uppercase()}"

        synchronized(rescueVehicle) {
            rescueVehicle.status = SimVehicleStatus.RESCUE_EN_ROUTE
            rescueVehicle.rescueForVehicleId = brokenId
            rescueVehicle.cargoWeightKg = requiredCapacity
            rescueVehicle.origin = "Rescue Handoff @ ${String.format("%.3f, %.3f", breakdownLat, breakdownLng)}"
            rescueVehicle.destination = originalDestination
            rescueVehicle.route = interceptRoute.coordinates
            rescueVehicle.routeIndex = 0
            rescueVehicle.speedKmh = 76.0
            rescueVehicle.etaMinutes = rescueEtaMinutes
            rescueVehicle.lastUpdatedAt = now
            if (interceptRoute.coordinates.size >= 2) {
                rescueVehicle.bearing = GeoMath.bearingDegrees(
                    interceptRoute.coordinates[0].lat,
                    interceptRoute.coordinates[0].lng,
                    interceptRoute.coordinates[1].lat,
                    interceptRoute.coordinates[1].lng
                )
            }
        }

        val reason = request.reason?.trim()?.takeIf { it.isNotEmpty() } ?: "Engine overheating / ECU fault"
        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "breakdown").increment()
        auditService.record(
            action = "RESCUE_DISPATCHED",
            entityType = "SIMULATOR",
            entityId = brokenId,
            details = "Vehicle $brokenId broke down ($reason); dispatched ${rescueVehicle.id} (${rescueVehicle.capacityKg}kg) for handoff $handoffTripCode"
        )

        val event = RescueDispatchedEvent(
            brokenVehicleId = brokenId,
            brokenTripCode = brokenTripCode,
            reason = reason,
            rescueVehicleId = rescueVehicle.id,
            rescueVehiclePlate = rescueVehicle.vehiclePlate,
            rescueCapacityKg = rescueVehicle.capacityKg,
            cargoWeightKg = requiredCapacity,
            cargoType = brokenCargoType,
            distanceToBreakdownKm = ((distanceToBreakdownMeters / 100.0).roundToInt() / 10.0),
            rescueEtaMinutes = rescueEtaMinutes,
            handoffTripCode = handoffTripCode,
            breakdownLat = breakdownLat,
            breakdownLng = breakdownLng,
            timestamp = now
        )
        recordReplayAnomaly(
            ReplayRecordedAnomaly(
                id = "RSC-$brokenId-${now.epochSecond}",
                timestamp = now,
                type = "RESCUE_DISPATCHED",
                severity = ReplayAnomalySeverity.WARNING,
                label = "Breakdown $brokenId -> Rescue ${rescueVehicle.id} (${rescueEtaMinutes}m ETA)",
                vehicleId = brokenId,
                latitude = breakdownLat,
                longitude = breakdownLng
            )
        )
        recordReplaySnapshot(now)
        broadcaster.broadcast("RESCUE_DISPATCHED", event)
        broadcaster.broadcast("simulator.tick", toTickEvent(now))
        return event
    }

    fun triggerDeadzone(request: DeadzoneRequest, now: Instant = Instant.now()): DeadzoneStartedResponse {
        ensureFleetInitialized()
        val durationSeconds = request.durationSeconds.coerceIn(5, 30)

        val target = if (!request.vehicleId.isNullOrBlank()) {
            vehicles[request.vehicleId.trim().uppercase()]
                ?: throw NoSuchElementException("Simulated vehicle ${request.vehicleId} not found")
        } else {
            vehicles.values
                .sortedBy { it.id }
                .firstOrNull { it.status == SimVehicleStatus.ACTIVE || it.status == SimVehicleStatus.REROUTED }
                ?: throw IllegalStateException("No active simulated vehicle available for deadzone test")
        }

        val expectedSyncAt = now.plusSeconds(durationSeconds.toLong())
        synchronized(target) {
            target.status = SimVehicleStatus.STALE
            target.deadzoneUntil = expectedSyncAt
            target.reportedLatitude = target.latitude
            target.reportedLongitude = target.longitude
            target.reportedBearing = target.bearing
            target.deadzoneBuffer.clear()
            target.lastUpdatedAt = now
        }

        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "deadzone").increment()
        auditService.record(
            action = "DEADZONE_STARTED",
            entityType = "SIMULATOR",
            entityId = target.id,
            details = "Entered ${durationSeconds}s GPS deadzone for ${target.id} (${target.tripCode})"
        )

        broadcaster.broadcast("simulator.tick", toTickEvent(now))
        return DeadzoneStartedResponse(
            vehicleId = target.id,
            tripCode = target.tripCode,
            durationSeconds = durationSeconds,
            status = SimVehicleStatus.STALE,
            startedAt = now,
            expectedSyncAt = expectedSyncAt
        )
    }

    /**
     * Chaos injector: spikes a COLD_CHAIN vehicle's cargo temperature (e.g. > 8.0°C or < 2.0°C)
     * and triggers a live THERMAL_EXCURSION alert with spoilage estimate & nearest cold storage.
     */
    fun triggerThermalSpike(
        request: ThermalSpikeRequest = ThermalSpikeRequest(),
        now: Instant = Instant.now()
    ): ColdChainAlertEvent {
        ensureFleetInitialized()
        val target = if (!request.vehicleId.isNullOrBlank()) {
            vehicles[request.vehicleId.trim().uppercase()]
                ?: throw NoSuchElementException("Simulated vehicle ${request.vehicleId} not found")
        } else {
            vehicles.values
                .sortedBy { it.id }
                .firstOrNull {
                    it.cargoType == CargoType.COLD_CHAIN &&
                        (it.status == SimVehicleStatus.ACTIVE || it.status == SimVehicleStatus.REROUTED)
                }
                ?: vehicles.values.sortedBy { it.id }.firstOrNull { it.cargoType == CargoType.COLD_CHAIN }
                ?: throw IllegalStateException("No cold-chain simulated vehicle available for thermal spike")
        }

        val alertTemp = request.targetTempCelsius
        val containing = synchronized(target) {
            target.cargoTempCelsius = alertTemp
            target.lastUpdatedAt = now
            geofenceService?.evaluateTelemetry(
                subjectId = target.id,
                vehiclePlate = target.vehiclePlate,
                tripCode = target.tripCode,
                latitude = target.latitude,
                longitude = target.longitude,
                now = now
            ) ?: emptyList()
        }

        val alerts = coldChainAnomalyService?.evaluateTelemetry(
            subjectId = target.id,
            vehiclePlate = target.vehiclePlate,
            tripCode = target.tripCode,
            isColdChain = true,
            latitude = target.latitude,
            longitude = target.longitude,
            cargoTempCelsius = alertTemp,
            doorOpen = target.doorOpen,
            fuelPercent = target.fuelPercent,
            containingGeofences = containing,
            forceEmit = true,
            now = now
        ).orEmpty()

        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "thermal_spike").increment()
        broadcaster.broadcast("simulator.tick", toTickEvent(now))

        return alerts.firstOrNull()
            ?: throw IllegalStateException("Thermal spike of ${alertTemp}°C is within safe 2.0°C–8.0°C range")
    }

    /**
     * Chaos injector: opens a vehicle's cargo door outside any authorized WAREHOUSE/HUB geofence
     * to trigger a critical CARGO_THEFT_RISK alert.
     */
    fun triggerDoorBreach(
        request: DoorBreachRequest = DoorBreachRequest(),
        now: Instant = Instant.now()
    ): ColdChainAlertEvent {
        ensureFleetInitialized()
        val target = if (!request.vehicleId.isNullOrBlank()) {
            vehicles[request.vehicleId.trim().uppercase()]
                ?: throw NoSuchElementException("Simulated vehicle ${request.vehicleId} not found")
        } else {
            val activeCandidates = vehicles.values
                .sortedBy { it.id }
                .filter { it.status == SimVehicleStatus.ACTIVE || it.status == SimVehicleStatus.REROUTED }

            // Prefer a vehicle currently outside any WAREHOUSE/HUB geofence so the theft alert triggers deterministically
            activeCandidates.firstOrNull { candidate ->
                val zones = geofenceService?.evaluateTelemetry(
                    subjectId = candidate.id,
                    vehiclePlate = candidate.vehiclePlate,
                    tripCode = candidate.tripCode,
                    latitude = candidate.latitude,
                    longitude = candidate.longitude,
                    now = now
                ) ?: emptyList()
                zones.none { it.zoneType == GeofenceZoneType.WAREHOUSE || it.zoneType == GeofenceZoneType.HUB }
            } ?: activeCandidates.firstOrNull()
                ?: throw IllegalStateException("No active simulated vehicle available for door breach test")
        }

        val containing = synchronized(target) {
            target.doorOpen = true
            target.lastUpdatedAt = now
            geofenceService?.evaluateTelemetry(
                subjectId = target.id,
                vehiclePlate = target.vehiclePlate,
                tripCode = target.tripCode,
                latitude = target.latitude,
                longitude = target.longitude,
                now = now
            ) ?: emptyList()
        }

        // If the explicitly chosen vehicle happened to be inside a hub, nudge evaluation context or throw clear message
        val alerts = coldChainAnomalyService?.evaluateTelemetry(
            subjectId = target.id,
            vehiclePlate = target.vehiclePlate,
            tripCode = target.tripCode,
            isColdChain = target.cargoType == CargoType.COLD_CHAIN,
            latitude = target.latitude,
            longitude = target.longitude,
            cargoTempCelsius = target.cargoTempCelsius,
            doorOpen = true,
            fuelPercent = target.fuelPercent,
            containingGeofences = containing,
            forceEmit = true,
            now = now
        ).orEmpty()

        meterRegistry.counter("flow.simulator.chaos.events.total", "type", "door_breach").increment()
        broadcaster.broadcast("simulator.tick", toTickEvent(now))

        return alerts.firstOrNull { it.type == com.aldxynnn.flowbackend.coldchain.ColdChainAlertType.CARGO_THEFT_RISK }
            ?: throw IllegalStateException("Vehicle ${target.id} is currently inside an authorized warehouse/hub geofence")
    }

    /**
     * Burst-syncs buffered deadzone telemetry with idempotency deduplication.
     * Also callable directly in tests with duplicate points to verify idempotency guarantees.
     */
    internal fun burstSyncDeadzonePoints(
        vehicleId: String,
        points: List<BufferedTelemetryPoint>,
        now: Instant = Instant.now()
    ): DeadzoneSyncedEvent {
        val vehicle = vehicles[vehicleId]
            ?: throw NoSuchElementException("Simulated vehicle $vehicleId not found")
        synchronized(vehicle) {
            return applyBurstSyncLocked(vehicle, points, now)
        }
    }

    private fun flushDeadzoneBufferLocked(vehicle: SimVehicleState, now: Instant): DeadzoneSyncedEvent {
        val points = vehicle.deadzoneBuffer.toList()
        vehicle.deadzoneBuffer.clear()
        return applyBurstSyncLocked(vehicle, points, now)
    }

    private fun applyBurstSyncLocked(
        vehicle: SimVehicleState,
        points: List<BufferedTelemetryPoint>,
        now: Instant
    ): DeadzoneSyncedEvent {
        var uniqueCount = 0
        var duplicatesIgnored = 0
        val syncedTrajectory = mutableListOf<List<Double>>()

        points.forEach { pt ->
            if (processedIdempotencyKeys.add(pt.idempotencyKey)) {
                uniqueCount++
                syncedTrajectory += listOf(pt.longitude, pt.latOrFallback(pt.latitude))
                pendingBatchBuffer.add(
                    TelemetrySnapshotRecord(
                        vehicleId = vehicle.id,
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        recordedAt = pt.recordedAt,
                        idempotencyKey = pt.idempotencyKey
                    )
                )
            } else {
                duplicatesIgnored++
            }
        }

        vehicle.status = SimVehicleStatus.ACTIVE
        vehicle.deadzoneUntil = null
        vehicle.reportedLatitude = vehicle.latitude
        vehicle.reportedLongitude = vehicle.longitude
        vehicle.reportedBearing = vehicle.bearing
        vehicle.lastUpdatedAt = now

        val event = DeadzoneSyncedEvent(
            vehicleId = vehicle.id,
            tripCode = vehicle.tripCode,
            bufferedPointsCount = points.size,
            uniqueSyncedCount = uniqueCount,
            duplicatesIgnored = duplicatesIgnored,
            trajectory = syncedTrajectory,
            syncedAt = now
        )
        broadcaster.broadcast("DEADZONE_SYNCED", event)
        return event
    }

    private fun BufferedTelemetryPoint.latOrFallback(lat: Double): Double = lat

    private fun ensureFleetInitialized() {
        if (vehicles.isEmpty()) {
            initializeFleet(30)
        }
    }

    private fun initializeFleet(activeCount: Int) {
        val now = Instant.now()
        val corridorRoutes = INDONESIAN_CORRIDORS.map { corridor ->
            corridor to routingService.getRoute(corridor.waypoints)
        }

        for (i in 0 until activeCount) {
            val (corridor, routeResult) = corridorRoutes[i % corridorRoutes.size]
            val coords = routeResult.coordinates
            val startIdx = if (coords.size > 4) {
                ((i * 7) % (coords.size - 2)).coerceAtLeast(0)
            } else {
                0
            }
            val pos = coords[startIdx]
            val nextPos = coords[(startIdx + 1).coerceAtMost(coords.lastIndex)]
            val bearing = GeoMath.bearingDegrees(pos.lat, pos.lng, nextPos.lat, nextPos.lng)
            val isColdChain = (i % 3 == 0)
            val capacityKg = when (i % 3) {
                0 -> 8_000
                1 -> 12_000
                else -> 6_000
            }
            val cargoWeightKg = (capacityKg * 0.7).roundToInt()
            val speedKmh = 54.0 + ((i * 5) % 24)
            val remainingRatio = 1.0 - (startIdx.toDouble() / (coords.size - 1).coerceAtLeast(1).toDouble())
            val etaMinutes = ceil((routeResult.durationSeconds * remainingRatio) / 60.0).toInt().coerceAtLeast(12)

            val id = "SIM-${(i + 1).toString().padStart(2, '0')}"
            val plateRegion = PLATE_REGIONS[i % PLATE_REGIONS.size]
            val vehicle = SimVehicleState(
                id = id,
                tripCode = "SIM-TRP-${(i + 1).toString().padStart(3, '0')}",
                vehiclePlate = "$plateRegion ${9200 + i} FLW",
                corridor = corridor.name,
                origin = corridor.origin,
                destination = corridor.destination,
                cargoType = if (isColdChain) CargoType.COLD_CHAIN else CargoType.STANDARD,
                capacityKg = capacityKg,
                cargoWeightKg = cargoWeightKg,
                status = SimVehicleStatus.ACTIVE,
                route = coords,
                routeIndex = startIdx,
                latitude = pos.lat,
                longitude = pos.lng,
                bearing = bearing,
                speedKmh = speedKmh,
                etaMinutes = etaMinutes,
                cargoTempCelsius = if (isColdChain) 3.8 + ((i % 5) * 0.35) else null,
                doorOpen = false,
                fuelPercent = 68.0 + ((i * 3) % 28),
                lastUpdatedAt = now
            )
            vehicles[id] = vehicle
        }

        // Seed standby IDLE rescue vehicles at major Java logistics hubs
        RESERVE_HUBS.forEachIndexed { idx, hub ->
            val id = "RSC-${(idx + 1).toString().padStart(2, '0')}"
            vehicles[id] = SimVehicleState(
                id = id,
                tripCode = "STANDBY-${idx + 1}",
                vehiclePlate = "${hub.platePrefix} ${8801 + idx} RSC",
                corridor = hub.hubName,
                origin = hub.hubName,
                destination = "Standby Pool",
                cargoType = hub.cargoType,
                capacityKg = hub.capacityKg,
                cargoWeightKg = 0,
                status = SimVehicleStatus.IDLE,
                route = listOf(hub.location),
                routeIndex = 0,
                latitude = hub.location.lat,
                longitude = hub.location.lng,
                bearing = 90.0,
                speedKmh = 0.0,
                etaMinutes = 0,
                cargoTempCelsius = if (hub.cargoType == CargoType.COLD_CHAIN) 4.0 else null,
                doorOpen = false,
                fuelPercent = 96.0,
                lastUpdatedAt = now
            )
        }
    }

    private fun advanceVehicle(vehicle: SimVehicleState, now: Instant) {
        val route = vehicle.route
        if (route.size < 2) return

        val nextIdx = if (vehicle.routeIndex + 1 < route.size) {
            vehicle.routeIndex + 1
        } else {
            // Loop cleanly along the corridor for continuous digital twin demonstration
            if (vehicle.status == SimVehicleStatus.RESCUE_EN_ROUTE) {
                vehicle.routeIndex = route.lastIndex
                vehicle.etaMinutes = 0
                vehicle.lastUpdatedAt = now
                return
            }
            0
        }

        val prev = route[vehicle.routeIndex.coerceIn(0, route.lastIndex)]
        val next = route[nextIdx]
        vehicle.routeIndex = nextIdx
        vehicle.latitude = next.lat
        vehicle.longitude = next.lng
        vehicle.bearing = GeoMath.bearingDegrees(prev.lat, prev.lng, next.lat, next.lng)
        val remainingSteps = (route.size - 1 - nextIdx).coerceAtLeast(0)
        vehicle.etaMinutes = if (remainingSteps == 0) 1 else (remainingSteps * 2).coerceAtLeast(2)
        vehicle.lastUpdatedAt = now
    }

    private fun updateSimulatedIotSensors(vehicle: SimVehicleState, tickNumber: Long) {
        vehicle.fuelPercent = (vehicle.fuelPercent - 0.03).coerceAtLeast(12.0)
        if (vehicle.cargoType == CargoType.COLD_CHAIN) {
            val current = vehicle.cargoTempCelsius ?: 4.2
            // Keep healthy baseline oscillating gently within 3.2°C–5.8°C; if chaos spiked it, hold excursion slowly drifting
            if (current in 2.2..7.8) {
                val drift = if (((tickNumber + vehicle.id.hashCode()) % 2L) == 0L) 0.08 else -0.07
                vehicle.cargoTempCelsius = (current + drift).coerceIn(3.0, 6.2)
            }
        }
    }

    private fun evaluateSpatialAndColdChain(vehicle: SimVehicleState, now: Instant) {
        val containing = runCatching {
            geofenceService?.evaluateTelemetry(
                subjectId = vehicle.id,
                vehiclePlate = vehicle.vehiclePlate,
                tripCode = vehicle.tripCode,
                latitude = vehicle.latitude,
                longitude = vehicle.longitude,
                now = now
            ) ?: emptyList()
        }.getOrDefault(emptyList())

        runCatching {
            coldChainAnomalyService?.evaluateTelemetry(
                subjectId = vehicle.id,
                vehiclePlate = vehicle.vehiclePlate,
                tripCode = vehicle.tripCode,
                isColdChain = vehicle.cargoType == CargoType.COLD_CHAIN,
                latitude = vehicle.latitude,
                longitude = vehicle.longitude,
                cargoTempCelsius = vehicle.cargoTempCelsius,
                doorOpen = vehicle.doorOpen,
                fuelPercent = vehicle.fuelPercent,
                containingGeofences = containing,
                forceEmit = false,
                now = now
            )
        }
    }

    private fun enqueueSnapshot(vehicle: SimVehicleState, now: Instant) {
        if (pendingBatchBuffer.size < MAX_BUFFER_CAPACITY) {
            pendingBatchBuffer.add(
                TelemetrySnapshotRecord(
                    vehicleId = vehicle.id,
                    latitude = vehicle.latitude,
                    longitude = vehicle.longitude,
                    recordedAt = now
                )
            )
        }
        telemetryBatchWriter?.enqueue(
            BufferedTelemetryEntry(
                source = "SIMULATOR",
                tripId = null,
                subjectId = vehicle.id,
                latitude = vehicle.latitude,
                longitude = vehicle.longitude,
                recordedAt = now,
                cargoTempCelsius = vehicle.cargoTempCelsius,
                doorOpen = vehicle.doorOpen,
                fuelPercent = vehicle.fuelPercent
            )
        )
    }

    private fun toTickEvent(now: Instant, tickNumber: Long = tickCounter.get()): SimulatorTickEvent {
        val snapshots = vehicles.values
            .sortedBy { it.id }
            .map { it.toSnapshot(now) }
        return SimulatorTickEvent(
            running = running.get(),
            tickNumber = tickNumber,
            timestamp = now,
            vehicles = snapshots,
            hazards = hazards.values.sortedByDescending { it.createdAt },
            stats = buildStats(snapshots)
        )
    }

    private fun buildStats(snapshots: List<SimVehicleSnapshot>): SimulatorStats = SimulatorStats(
        totalVehicles = snapshots.size,
        activeVehicles = snapshots.count { it.status == SimVehicleStatus.ACTIVE },
        coldChainVehicles = snapshots.count { it.cargoType == CargoType.COLD_CHAIN && it.status != SimVehicleStatus.IDLE },
        reroutedVehicles = snapshots.count { it.status == SimVehicleStatus.REROUTED },
        brokenDownVehicles = snapshots.count { it.status == SimVehicleStatus.BROKEN_DOWN },
        rescueVehicles = snapshots.count { it.status == SimVehicleStatus.RESCUE_EN_ROUTE },
        staleVehicles = snapshots.count { it.status == SimVehicleStatus.STALE },
        idleVehicles = snapshots.count { it.status == SimVehicleStatus.IDLE },
        bufferedPingsPending = pendingBatchBuffer.size,
        batchesFlushed = batchesFlushed.get()
    )

    private fun stopLoopsOnly() {
        tickFuture?.cancel(false)
        tickFuture = null
        batchFlushFuture?.cancel(false)
        batchFlushFuture = null
    }

    private data class ReserveHub(
        val hubName: String,
        val platePrefix: String,
        val location: LatLng,
        val capacityKg: Int,
        val cargoType: CargoType
    )

    companion object {
        private const val MIN_VEHICLES = 20
        private const val MAX_VEHICLES = 50
        private const val MAX_BUFFER_CAPACITY = 5_000
        private const val MAX_BATCH_FLUSH_SIZE = 500
        private const val MAX_REPLAY_TICKS = 900
        private const val MAX_REPLAY_ANOMALIES = 250
        private val PLATE_REGIONS = listOf("B", "D", "H", "L", "AB", "AD")

        private val RESERVE_HUBS = listOf(
            ReserveHub("Jakarta Cakung Reserve Hub", "B", LatLng(-6.1865, 106.9420), 14_000, CargoType.COLD_CHAIN),
            ReserveHub("Cikarang Industrial Reserve", "B", LatLng(-6.2940, 107.1480), 12_000, CargoType.STANDARD),
            ReserveHub("Bandung Padalarang Reserve", "D", LatLng(-6.8440, 107.4900), 12_000, CargoType.COLD_CHAIN),
            ReserveHub("Cirebon Pantura Reserve", "E", LatLng(-6.7320, 108.5523), 14_000, CargoType.STANDARD),
            ReserveHub("Semarang Tanjung Emas Reserve", "H", LatLng(-6.9667, 110.4167), 14_000, CargoType.COLD_CHAIN),
            ReserveHub("Surabaya Tanjung Perak Reserve", "L", LatLng(-7.2100, 112.7280), 14_000, CargoType.STANDARD)
        )

        private val INDONESIAN_CORRIDORS = listOf(
            CorridorSpec(
                name = "Jakarta – Bandung (Tol Cipularang)",
                origin = "Tanjung Priok Logistics Hub, Jakarta",
                destination = "Bandung Central Warehouse, Soekarno-Hatta",
                waypoints = listOf(
                    LatLng(-6.1045, 106.8805),
                    LatLng(-6.2560, 106.9890),
                    LatLng(-6.3180, 107.1450),
                    LatLng(-6.4530, 107.4480),
                    LatLng(-6.8450, 107.4920),
                    LatLng(-6.9415, 107.6185)
                )
            ),
            CorridorSpec(
                name = "Bandung – Jakarta (Tol Purbaleunyi)",
                origin = "Bandung Distribution Center",
                destination = "Jakarta Cakung Logistics Park",
                waypoints = listOf(
                    LatLng(-6.9415, 107.6185),
                    LatLng(-6.8450, 107.4920),
                    LatLng(-6.5560, 107.4430),
                    LatLng(-6.3640, 107.3020),
                    LatLng(-6.2560, 106.9890),
                    LatLng(-6.1865, 106.9420)
                )
            ),
            CorridorSpec(
                name = "Jakarta – Semarang (Trans-Java Cipali)",
                origin = "Jakarta Marunda Logistics Hub",
                destination = "Semarang Tanjung Emas Port",
                waypoints = listOf(
                    LatLng(-6.1200, 106.9600),
                    LatLng(-6.3500, 107.3500),
                    LatLng(-6.5600, 107.8200),
                    LatLng(-6.7320, 108.5523),
                    LatLng(-6.8797, 109.1256),
                    LatLng(-6.8898, 109.6746),
                    LatLng(-6.9667, 110.4167)
                )
            ),
            CorridorSpec(
                name = "Semarang – Surabaya (Trans-Java North)",
                origin = "Semarang Industrial Estate",
                destination = "Surabaya Tanjung Perak Terminal",
                waypoints = listOf(
                    LatLng(-6.9667, 110.4167),
                    LatLng(-6.8915, 110.6396),
                    LatLng(-6.8048, 110.8405),
                    LatLng(-6.8976, 112.0649),
                    LatLng(-7.1566, 112.6555),
                    LatLng(-7.2100, 112.7280)
                )
            ),
            CorridorSpec(
                name = "Surabaya – Semarang (Solo–Ngawi Toll)",
                origin = "Surabaya Rungkut Distribution Hub",
                destination = "Semarang Central Cold Storage",
                waypoints = listOf(
                    LatLng(-7.3260, 112.7680),
                    LatLng(-7.4722, 112.4336),
                    LatLng(-7.5600, 111.6500),
                    LatLng(-7.5561, 110.8317),
                    LatLng(-7.3305, 110.5084),
                    LatLng(-6.9932, 110.4203)
                )
            ),
            CorridorSpec(
                name = "Bandung – Semarang (Southern–Central Corridor)",
                origin = "Bandung Gedebage Freight Yard",
                destination = "Semarang Kaligawe Hub",
                waypoints = listOf(
                    LatLng(-6.9500, 107.6900),
                    LatLng(-7.0500, 108.1500),
                    LatLng(-7.3274, 108.2207),
                    LatLng(-7.4243, 109.2302),
                    LatLng(-7.4706, 110.2178),
                    LatLng(-6.9700, 110.4500)
                )
            )
        )
    }
}
