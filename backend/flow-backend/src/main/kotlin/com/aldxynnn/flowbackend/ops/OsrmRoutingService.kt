package com.aldxynnn.flowbackend.ops

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Fetches real road geometries from OSRM with strict 4-second timeout, in-memory TTL caching,
 * and deterministic waypoint interpolation fallback so demos and tests never crash when OSRM
 * is unreachable or rate-limited.
 */
@Service
class OsrmRoutingService(
    private val objectMapper: ObjectMapper,
    @Value("\${flow.routing.osrm.base-url:https://router.project-osrm.org}") private val baseUrl: String = "https://router.project-osrm.org",
    @Value("\${flow.routing.osrm.timeout-ms:4000}") private val timeoutMs: Long = 4000L,
    @Value("\${flow.routing.osrm.enabled:true}") private val externalEnabled: Boolean = true
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(timeoutMs.coerceIn(500L, 10_000L)))
        .build()

    private data class CacheEntry(
        val route: RouteResult,
        val expiresAt: Instant
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun getRoute(
        waypoints: List<LatLng>,
        avoidZone: HazardZone? = null
    ): RouteResult {
        require(waypoints.size >= 2) { "At least two waypoints are required to compute a route" }

        val effectiveWaypoints = if (avoidZone != null && waypoints.size == 2) {
            val detour = GeoMath.computeDetourWaypoint(
                waypoints.first().lat,
                waypoints.first().lng,
                waypoints.last().lat,
                waypoints.last().lng,
                avoidZone
            )
            listOf(waypoints.first(), detour, waypoints.last())
        } else {
            waypoints
        }

        val cacheKey = buildCacheKey(effectiveWaypoints)
        val now = Instant.now()
        cache[cacheKey]?.let { entry ->
            if (entry.expiresAt.isAfter(now)) {
                return entry.route
            }
            cache.remove(cacheKey)
        }

        val computed = if (externalEnabled) {
            fetchFromOsrm(effectiveWaypoints) ?: buildFallbackRoute(effectiveWaypoints)
        } else {
            buildFallbackRoute(effectiveWaypoints)
        }

        if (cache.size >= MAX_CACHE_ENTRIES) {
            evictExpired(now)
            if (cache.size >= MAX_CACHE_ENTRIES) {
                cache.keys.take(MAX_CACHE_ENTRIES / 4).forEach { cache.remove(it) }
            }
        }
        cache[cacheKey] = CacheEntry(computed, now.plusSeconds(CACHE_TTL_SECONDS))
        return computed
    }

    fun clearCache() {
        cache.clear()
    }

    fun cacheSize(): Int = cache.size

    private fun fetchFromOsrm(waypoints: List<LatLng>): RouteResult? {
        val coordsParam = waypoints.joinToString(";") { wp ->
            String.format(Locale.US, "%.5f,%.5f", wp.lng, wp.lat)
        }
        val normalizedBase = baseUrl.trimEnd('/')
        val url = "$normalizedBase/route/v1/driving/$coordsParam?overview=simplified&geometries=geojson"

        return runCatching {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs.coerceIn(500L, 10_000L)))
                .header("Accept", "application/json")
                .header("User-Agent", "FLOW-Fleet-OS/2.0")
                .GET()
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                log.debug("OSRM returned HTTP {} for {}; using fallback interpolation", response.statusCode(), url)
                return null
            }

            val root = objectMapper.readTree(response.body())
            val routes = root.path("routes")
            if (!routes.isArray || routes.isEmpty) return null

            val firstRoute = routes[0]
            val coordsNode = firstRoute.path("geometry").path("coordinates")
            if (!coordsNode.isArray || coordsNode.size() < 2) return null

            val coords = mutableListOf<LatLng>()
            for (node in coordsNode) {
                if (node.isArray && node.size() >= 2) {
                    coords += LatLng(lat = node[1].asDouble(), lng = node[0].asDouble())
                }
            }
            if (coords.size < 2) return null

            RouteResult(
                coordinates = resampleRoute(coords, targetStepMeters = 2_000.0),
                distanceMeters = firstRoute.path("distance").asDouble(0.0).coerceAtLeast(100.0),
                durationSeconds = firstRoute.path("duration").asDouble(0.0).coerceAtLeast(30.0),
                source = "OSRM"
            )
        }.onFailure { err ->
            log.debug("OSRM request failed ({}); falling back to deterministic interpolation", err.message)
        }.getOrNull()
    }

    internal fun buildFallbackRoute(waypoints: List<LatLng>): RouteResult {
        val points = mutableListOf<LatLng>()
        var totalDistance = 0.0

        for (segIndex in 0 until waypoints.size - 1) {
            val start = waypoints[segIndex]
            val end = waypoints[segIndex + 1]
            val segDistance = GeoMath.haversineMeters(start.lat, start.lng, end.lat, end.lng)
            totalDistance += segDistance
            val steps = ceil(segDistance / 2_200.0).toInt().coerceIn(8, 80)

            for (i in 0..steps) {
                if (segIndex > 0 && i == 0) continue
                val t = i.toDouble() / steps.toDouble()
                // Subtle deterministic highway curvature so fallback routes look road-like rather than rigid straight lines
                val curve = sin(t * Math.PI) * 0.012 * (if (segIndex % 2 == 0) 1.0 else -1.0)
                val lat = start.lat + (end.lat - start.lat) * t + curve * 0.5
                val lng = start.lng + (end.lng - start.lng) * t - curve * 0.35
                points += LatLng(lat, lng)
            }
        }

        // Assume 62 km/h average Indonesian toll-road speed (17.22 m/s)
        val durationSeconds = (totalDistance / 17.22).coerceAtLeast(60.0)
        return RouteResult(
            coordinates = points,
            distanceMeters = totalDistance.coerceAtLeast(100.0),
            durationSeconds = durationSeconds,
            source = "FALLBACK"
        )
    }

    private fun resampleRoute(raw: List<LatLng>, targetStepMeters: Double): List<LatLng> {
        if (raw.size <= 2) return raw
        val result = mutableListOf(raw.first())
        var accumulated = 0.0
        for (i in 1 until raw.size) {
            val prev = raw[i - 1]
            val curr = raw[i]
            accumulated += GeoMath.haversineMeters(prev.lat, prev.lng, curr.lat, curr.lng)
            if (accumulated >= targetStepMeters || i == raw.lastIndex) {
                result += curr
                accumulated = 0.0
            }
        }
        return result
    }

    private fun buildCacheKey(waypoints: List<LatLng>): String =
        waypoints.joinToString("|") { wp ->
            val qLat = (wp.lat * 1000.0).roundToInt()
            val qLng = (wp.lng * 1000.0).roundToInt()
            "$qLat,$qLng"
        }

    private fun evictExpired(now: Instant) {
        cache.entries.removeIf { it.value.expiresAt.isBefore(now) }
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 500
        private const val CACHE_TTL_SECONDS = 1800L
    }
}
