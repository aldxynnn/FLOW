package com.aldxynnn.flowbackend.ops

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

class OsrmRoutingServiceTest {

    private val objectMapper = ObjectMapper()

    @Test
    fun `fallback interpolation produces deterministic route and caches result in memory`() {
        val service = OsrmRoutingService(
            objectMapper = objectMapper,
            baseUrl = "http://127.0.0.1:1",
            timeoutMs = 500L,
            externalEnabled = false
        )

        val waypoints = listOf(
            LatLng(-6.1754, 106.8272), // Jakarta
            LatLng(-6.9175, 107.6191)  // Bandung
        )

        val first = service.getRoute(waypoints)
        val second = service.getRoute(waypoints)

        assertEquals("FALLBACK", first.source)
        assertTrue(first.coordinates.size >= 10)
        assertTrue(first.distanceMeters > 100_000.0)
        assertTrue(first.durationSeconds > 3_600.0)
        assertEquals(1, service.cacheSize())
        assertEquals(first.coordinates, second.coordinates)
    }

    @Test
    fun `falls back gracefully when OSRM host is unreachable within timeout`() {
        val service = OsrmRoutingService(
            objectMapper = objectMapper,
            baseUrl = "http://127.0.0.1:1",
            timeoutMs = 500L,
            externalEnabled = true
        )

        val route = service.getRoute(
            listOf(LatLng(-6.2, 106.8), LatLng(-6.35, 107.15))
        )

        assertEquals("FALLBACK", route.source)
        assertTrue(route.coordinates.size >= 8)
    }

    @Test
    fun `avoidZone computes detour waypoint curving around hazard center`() {
        val service = OsrmRoutingService(
            objectMapper = objectMapper,
            baseUrl = "http://127.0.0.1:1",
            timeoutMs = 500L,
            externalEnabled = false
        )

        val start = LatLng(-6.2560, 106.9890)
        val end = LatLng(-6.4530, 107.4480)
        val hazard = HazardZone(
            id = "HZ-TEST",
            label = "Cikampek Flood",
            type = HazardType.FLOOD,
            centerLat = -6.355,
            centerLng = 107.22,
            radiusMeters = 8_000.0,
            polygon = GeoMath.circlePolygon(-6.355, 107.22, 8_000.0),
            createdAt = Instant.now()
        )

        val direct = service.getRoute(listOf(start, end))
        val detour = service.getRoute(listOf(start, end), avoidZone = hazard)

        assertNotEquals(direct.coordinates, detour.coordinates)
        assertTrue(detour.distanceMeters > direct.distanceMeters)
    }
}
