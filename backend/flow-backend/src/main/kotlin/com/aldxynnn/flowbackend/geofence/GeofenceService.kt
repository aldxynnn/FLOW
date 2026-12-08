package com.aldxynnn.flowbackend.geofence

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.ops.GeoMath
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

@Service
class GeofenceService(
    private val geofenceRepository: GeofenceRepository,
    private val geofenceEventRepository: GeofenceEventRepository,
    private val spatialEvaluator: GeofenceSpatialEvaluator,
    private val objectMapper: ObjectMapper,
    private val broadcaster: OpsEventBroadcaster,
    private val auditService: AuditService,
    private val meterRegistry: MeterRegistry
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private data class CachedGeofence(
        val id: Long,
        val name: String,
        val zoneType: GeofenceZoneType,
        val active: Boolean,
        val polygon: List<List<Double>>,
        val centerLat: Double,
        val centerLng: Double
    )

    private val activeCache = AtomicReference<List<CachedGeofence>?>(null)

    /** Tracks active geofence occupancy per subjectId -> (geofenceId -> enteredAt). */
    private val subjectOccupancy = ConcurrentHashMap<String, MutableMap<Long, Instant>>()

    @Transactional(readOnly = true)
    fun listAll(): List<GeofenceResponse> =
        geofenceRepository.findAllByOrderByIdAsc().map(::toResponse)

    @Transactional(readOnly = true)
    fun get(id: Long): GeofenceResponse {
        val geofence = geofenceRepository.findById(id)
            .orElseThrow { NoSuchElementException("Geofence $id not found") }
        return toResponse(geofence)
    }

    @Transactional
    fun create(request: CreateGeofenceRequest, actorUsername: String?): GeofenceResponse {
        val cleanName = request.name.trim()
        require(cleanName.isNotEmpty() && cleanName.length <= 120) {
            "Geofence name must be between 1 and 120 characters"
        }
        if (geofenceRepository.existsByNameIgnoreCase(cleanName)) {
            throw ConflictException("A geofence named '$cleanName' already exists")
        }

        val normalizedRing = normalizeAndValidatePolygon(request.polygon)
        val (centerLat, centerLng) = computeCentroid(normalizedRing)
        val now = Instant.now()

        val saved = geofenceRepository.save(
            Geofence(
                name = cleanName,
                zoneType = request.zoneType,
                active = request.active,
                polygonJson = objectMapper.writeValueAsString(normalizedRing),
                centerLat = centerLat,
                centerLng = centerLng,
                createdBy = actorUsername,
                createdAt = now,
                updatedAt = now
            )
        )
        val savedId = requireNotNull(saved.id)
        spatialEvaluator.syncGeometry(savedId, normalizedRing)
        invalidateCache()

        auditService.record(
            action = "GEOFENCE_CREATED",
            entityType = "GEOFENCE",
            entityId = savedId.toString(),
            details = "Created ${saved.zoneType} geofence '${saved.name}' (${normalizedRing.size - 1} vertices)"
        )
        return toResponse(saved)
    }

    @Transactional
    fun update(id: Long, request: UpdateGeofenceRequest): GeofenceResponse {
        val geofence = geofenceRepository.findById(id)
            .orElseThrow { NoSuchElementException("Geofence $id not found") }

        request.name?.trim()?.let { newName ->
            require(newName.isNotEmpty() && newName.length <= 120) {
                "Geofence name must be between 1 and 120 characters"
            }
            val existing = geofenceRepository.findByNameIgnoreCase(newName)
            if (existing != null && existing.id != id) {
                throw ConflictException("A geofence named '$newName' already exists")
            }
            geofence.name = newName
        }

        request.zoneType?.let { geofence.zoneType = it }
        request.active?.let { geofence.active = it }

        var updatedRing: List<List<Double>>? = null
        request.polygon?.let { rawPolygon ->
            val normalized = normalizeAndValidatePolygon(rawPolygon)
            val (centerLat, centerLng) = computeCentroid(normalized)
            geofence.polygonJson = objectMapper.writeValueAsString(normalized)
            geofence.centerLat = centerLat
            geofence.centerLng = centerLng
            updatedRing = normalized
        }

        geofence.updatedAt = Instant.now()
        val saved = geofenceRepository.save(geofence)
        updatedRing?.let { spatialEvaluator.syncGeometry(id, it) }
        invalidateCache()

        auditService.record(
            action = "GEOFENCE_UPDATED",
            entityType = "GEOFENCE",
            entityId = id.toString(),
            details = "Updated geofence '${saved.name}' (active=${saved.active}, type=${saved.zoneType})"
        )
        return toResponse(saved)
    }

    @Transactional
    fun toggleActive(id: Long, active: Boolean): GeofenceResponse {
        val geofence = geofenceRepository.findById(id)
            .orElseThrow { NoSuchElementException("Geofence $id not found") }
        geofence.active = active
        geofence.updatedAt = Instant.now()
        val saved = geofenceRepository.save(geofence)
        invalidateCache()

        if (!active) {
            subjectOccupancy.values.forEach { it.remove(id) }
        }

        auditService.record(
            action = "GEOFENCE_TOGGLED",
            entityType = "GEOFENCE",
            entityId = id.toString(),
            details = "Set geofence '${saved.name}' active=$active"
        )
        return toResponse(saved)
    }

    @Transactional
    fun delete(id: Long) {
        val geofence = geofenceRepository.findById(id)
            .orElseThrow { NoSuchElementException("Geofence $id not found") }
        geofenceRepository.delete(geofence)
        subjectOccupancy.values.forEach { it.remove(id) }
        invalidateCache()

        auditService.record(
            action = "GEOFENCE_DELETED",
            entityType = "GEOFENCE",
            entityId = id.toString(),
            details = "Deleted geofence '${geofence.name}'"
        )
    }

    @Transactional(readOnly = true)
    fun listRecentEvents(limit: Int = 50): List<GeofenceEventResponse> {
        val safeLimit = limit.coerceIn(1, 200)
        return geofenceEventRepository
            .findAllByOrderByOccurredAtDesc(PageRequest.of(0, safeLimit))
            .map(GeofenceEventResponse::from)
    }

    /**
     * Evaluates an incoming GPS coordinate against all active geofences using PostGIS `ST_Contains`
     * (with automatic ray-casting fallback when PostGIS is unavailable), records ENTER/EXIT transitions
     * with automatic dwell-time computation, and broadcasts `GEOFENCE_ENTER` / `GEOFENCE_EXIT` via WebSocket.
     *
     * @return List of currently containing active geofences (used by ColdChainAnomalyService for theft checks).
     */
    fun evaluateTelemetry(
        subjectId: String,
        vehiclePlate: String?,
        tripCode: String?,
        latitude: Double,
        longitude: Double,
        now: Instant = Instant.now()
    ): List<GeofenceResponse> {
        val activeGeofences = loadActiveGeofences()
        if (activeGeofences.isEmpty()) return emptyList()

        val activeById = activeGeofences.associateBy { it.id }

        val containingIds: Set<Long> = spatialEvaluator
            .findContainingActiveGeofenceIds(latitude, longitude)
            ?: activeGeofences
                .filter { GeoMath.pointInPolygon(latitude, longitude, it.polygon) }
                .map { it.id }
                .toSet()

        val occupancy = subjectOccupancy.computeIfAbsent(subjectId) { ConcurrentHashMap() }

        synchronized(occupancy) {
            val previousIds = occupancy.keys.toSet()

            // Newly entered geofences
            val enteredIds = containingIds - previousIds
            enteredIds.forEach { gfId ->
                val gf = activeById[gfId] ?: return@forEach
                occupancy[gfId] = now
                recordAndBroadcastTransition(
                    geofence = gf,
                    subjectId = subjectId,
                    vehiclePlate = vehiclePlate,
                    tripCode = tripCode,
                    eventType = GeofenceEventType.ENTER,
                    dwellSeconds = null,
                    latitude = latitude,
                    longitude = longitude,
                    occurredAt = now
                )
            }

            // Exited geofences (with automatic dwell-time computation)
            val exitedIds = previousIds - containingIds
            exitedIds.forEach { gfId ->
                val enteredAt = occupancy.remove(gfId) ?: now
                val gf = activeById[gfId] ?: return@forEach
                val dwellSeconds = Duration.between(enteredAt, now).seconds.coerceAtLeast(0L)
                recordAndBroadcastTransition(
                    geofence = gf,
                    subjectId = subjectId,
                    vehiclePlate = vehiclePlate,
                    tripCode = tripCode,
                    eventType = GeofenceEventType.EXIT,
                    dwellSeconds = dwellSeconds,
                    latitude = latitude,
                    longitude = longitude,
                    occurredAt = now
                )
            }
        }

        return containingIds.mapNotNull { activeById[it] }.map { cached ->
            GeofenceResponse(
                id = cached.id,
                name = cached.name,
                zoneType = cached.zoneType,
                active = cached.active,
                polygon = cached.polygon,
                centerLat = cached.centerLat,
                centerLng = cached.centerLng,
                createdBy = null,
                createdAt = now,
                updatedAt = now
            )
        }
    }

    /**
     * Finds the nearest active geofence matching `zoneType` (e.g., `COLD_STORAGE` for thermal excursion rerouting).
     */
    fun findNearestActiveByType(
        latitude: Double,
        longitude: Double,
        zoneType: GeofenceZoneType
    ): NearestGeofenceRecommendation? {
        val candidates = loadActiveGeofences().filter { it.zoneType == zoneType }
        if (candidates.isEmpty()) return null

        val nearest = candidates.minByOrNull { gf ->
            GeoMath.haversineMeters(latitude, longitude, gf.centerLat, gf.centerLng)
        } ?: return null

        val distMeters = GeoMath.haversineMeters(latitude, longitude, nearest.centerLat, nearest.centerLng)
        return NearestGeofenceRecommendation(
            geofenceId = nearest.id,
            name = nearest.name,
            zoneType = nearest.zoneType,
            distanceKm = ((distMeters / 100.0).roundToInt() / 10.0),
            centerLat = nearest.centerLat,
            centerLng = nearest.centerLng
        )
    }

    /** Idempotent helper used by DemoDataSeeder to seed geofences and sync PostGIS geometry. */
    @Transactional
    fun seedGeofenceIfMissing(
        name: String,
        zoneType: GeofenceZoneType,
        polygon: List<List<Double>>,
        createdBy: String = "demo_admin"
    ): GeofenceResponse {
        val existing = geofenceRepository.findByNameIgnoreCase(name.trim())
        if (existing != null) {
            val existingId = requireNotNull(existing.id)
            spatialEvaluator.syncGeometry(existingId, parsePolygon(existing.polygonJson))
            return toResponse(existing)
        }
        return create(
            CreateGeofenceRequest(
                name = name,
                zoneType = zoneType,
                polygon = polygon,
                active = true
            ),
            actorUsername = createdBy
        )
    }

    internal fun invalidateCache() {
        activeCache.set(null)
    }

    internal fun clearOccupancyState() {
        subjectOccupancy.clear()
    }

    private fun recordAndBroadcastTransition(
        geofence: CachedGeofence,
        subjectId: String,
        vehiclePlate: String?,
        tripCode: String?,
        eventType: GeofenceEventType,
        dwellSeconds: Long?,
        latitude: Double,
        longitude: Double,
        occurredAt: Instant
    ) {
        val entity = GeofenceEvent(
            geofenceId = geofence.id,
            geofenceName = geofence.name,
            zoneType = geofence.zoneType,
            subjectId = subjectId,
            vehiclePlate = vehiclePlate,
            tripCode = tripCode,
            eventType = eventType,
            dwellSeconds = dwellSeconds,
            latitude = latitude,
            longitude = longitude,
            occurredAt = occurredAt
        )
        val persisted = runCatching { geofenceEventRepository.save(entity) }
            .onFailure { err ->
                log.debug("Geofence event persistence skipped: {}", err.message)
            }
            .getOrDefault(entity)

        val wsType = if (eventType == GeofenceEventType.ENTER) "GEOFENCE_ENTER" else "GEOFENCE_EXIT"
        val payload = GeofenceEventResponse.from(persisted)

        meterRegistry.counter("flow.geofence.events.total", "type", eventType.name.lowercase()).increment()
        broadcaster.broadcast(wsType, payload)

        val dwellText = dwellSeconds?.let { " (dwell ${it}s)" } ?: ""
        runCatching {
            auditService.record(
                action = wsType,
                entityType = "GEOFENCE",
                entityId = geofence.id.toString(),
                details = "${vehiclePlate ?: subjectId} ${eventType.name} '${geofence.name}' [${geofence.zoneType}]$dwellText"
            )
        }
    }

    private fun loadActiveGeofences(): List<CachedGeofence> {
        activeCache.get()?.let { return it }
        val loaded = runCatching {
            geofenceRepository.findAllByActiveTrueOrderByIdAsc().mapNotNull { gf ->
                val id = gf.id ?: return@mapNotNull null
                val polygon = parsePolygon(gf.polygonJson)
                if (polygon.size < 3) return@mapNotNull null
                CachedGeofence(
                    id = id,
                    name = gf.name,
                    zoneType = gf.zoneType,
                    active = gf.active,
                    polygon = polygon,
                    centerLat = gf.centerLat,
                    centerLng = gf.centerLng
                )
            }
        }.getOrDefault(emptyList())
        activeCache.set(loaded)
        return loaded
    }

    private fun toResponse(geofence: Geofence): GeofenceResponse = GeofenceResponse(
        id = requireNotNull(geofence.id),
        name = geofence.name,
        zoneType = geofence.zoneType,
        active = geofence.active,
        polygon = parsePolygon(geofence.polygonJson),
        centerLat = geofence.centerLat,
        centerLng = geofence.centerLng,
        createdBy = geofence.createdBy,
        createdAt = geofence.createdAt,
        updatedAt = geofence.updatedAt
    )

    private fun parsePolygon(json: String): List<List<Double>> =
        runCatching {
            objectMapper.readValue(json, object : TypeReference<List<List<Double>>>() {})
        }.getOrDefault(emptyList())

    companion object {
        internal fun normalizeAndValidatePolygon(raw: List<List<Double>>): List<List<Double>> {
            require(raw.size >= 3) { "Geofence polygon must contain at least 3 vertices" }
            val cleaned = raw.map { pair ->
                require(pair.size >= 2) { "Each polygon vertex must be a [lng, lat] pair" }
                val lng = pair[0]
                val lat = pair[1]
                require(lng.isFinite() && lat.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0) {
                    "Polygon vertex coordinates out of valid WGS84 bounds"
                }
                listOf(lng, lat)
            }.toMutableList()

            val first = cleaned.first()
            val last = cleaned.last()
            if (first[0] != last[0] || first[1] != last[1]) {
                cleaned.add(first)
            }
            require(cleaned.size >= 4) { "Geofence polygon must have at least 3 distinct vertices" }
            return cleaned
        }

        internal fun computeCentroid(closedRing: List<List<Double>>): Pair<Double, Double> {
            val vertices = if (closedRing.size > 1 && closedRing.first() == closedRing.last()) {
                closedRing.dropLast(1)
            } else {
                closedRing
            }
            val avgLng = vertices.map { it[0] }.average()
            val avgLat = vertices.map { it[1] }.average()
            return avgLat to avgLng
        }
    }
}
