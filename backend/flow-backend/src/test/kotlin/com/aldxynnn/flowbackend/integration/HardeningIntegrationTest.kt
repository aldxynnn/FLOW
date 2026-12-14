package com.aldxynnn.flowbackend.integration

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.geofence.CreateGeofenceRequest
import com.aldxynnn.flowbackend.geofence.GeofenceEventType
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceSpatialEvaluator
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.ops.TelemetryBatchWriter
import com.aldxynnn.flowbackend.safety.DriverSafetyService
import com.aldxynnn.flowbackend.safety.SafetyTelemetryDelta
import com.aldxynnn.flowbackend.trip.TripRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class HardeningIntegrationTest : AbstractPostgresIntegrationTest() {

    @Autowired
    private lateinit var spatialEvaluator: GeofenceSpatialEvaluator

    @Autowired
    private lateinit var geofenceService: GeofenceService

    @Autowired
    private lateinit var auditService: AuditService

    @Autowired
    private lateinit var driverSafetyService: DriverSafetyService

    @Autowired
    private lateinit var telemetryBatchWriter: TelemetryBatchWriter

    @Autowired
    private lateinit var tripRepository: TripRepository

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Test
    fun `postgis spatial evaluator is active and detects enter and exit via ST_Contains`() {
        assertTrue(
            spatialEvaluator.isPostGisEnabled(),
            "Expected PostGIS extension + geofences.geom column to be active in PostGIS container"
        )

        val zone = geofenceService.create(
            CreateGeofenceRequest(
                name = "Jakarta Port PostGIS Zone",
                zoneType = GeofenceZoneType.HUB,
                polygon = listOf(
                    listOf(106.85, -6.10),
                    listOf(106.95, -6.10),
                    listOf(106.95, -6.20),
                    listOf(106.85, -6.20),
                    listOf(106.85, -6.10)
                )
            ),
            actorUsername = "admin01"
        )

        val insideIds = spatialEvaluator.findContainingActiveGeofenceIds(-6.15, 106.90)
        assertNotNull(insideIds)
        assertTrue(zone.id in requireNotNull(insideIds))

        val t0 = Instant.now().minusSeconds(90)
        val containingOnEnter = geofenceService.evaluateTelemetry(
            subjectId = "trip-postgis-1",
            vehiclePlate = "B 8888 PG",
            tripCode = "TRP-PG-001",
            latitude = -6.15,
            longitude = 106.90,
            now = t0
        )
        assertEquals(1, containingOnEnter.size)
        assertEquals(zone.id, containingOnEnter.first().id)

        val containingOnExit = geofenceService.evaluateTelemetry(
            subjectId = "trip-postgis-1",
            vehiclePlate = "B 8888 PG",
            tripCode = "TRP-PG-001",
            latitude = -6.40,
            longitude = 107.20,
            now = t0.plusSeconds(75)
        )
        assertTrue(containingOnExit.isEmpty())

        val events = geofenceService.listRecentEvents(10).filter { it.subjectId == "trip-postgis-1" }
        assertEquals(2, events.size)
        val exitEvent = events.first { it.eventType == GeofenceEventType.EXIT }
        val enterEvent = events.first { it.eventType == GeofenceEventType.ENTER }
        assertEquals(zone.id, enterEvent.geofenceId)
        assertEquals(75L, exitEvent.dwellSeconds)
        geofenceService.clearSubject("trip-postgis-1")
    }

    @Test
    fun `concurrent audit writes across parallel threads maintain an unbroken SHA-256 hash chain`() {
        val threadCount = 8
        val writesPerThread = 4
        val executor = Executors.newFixedThreadPool(threadCount)
        val startGate = CountDownLatch(1)

        try {
            val futures = (1..threadCount).map { worker ->
                executor.submit {
                    startGate.await(5, TimeUnit.SECONDS)
                    repeat(writesPerThread) { step ->
                        auditService.record(
                            action = "TRIP_ASSIGNED",
                            entityType = "TRIP",
                            entityId = "$worker-$step",
                            details = "Concurrent chain test w=$worker s=$step",
                            actorUsername = "admin01"
                        )
                    }
                }
            }
            startGate.countDown()
            futures.forEach { it.get(15, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }

        val verification = auditService.verifyChain()
        assertTrue(verification.valid, "Expected valid audit chain after concurrent writes: ${verification.failureReason}")
        assertTrue(verification.totalRecordsChecked >= (threadCount * writesPerThread).toLong())
    }

    @Test
    fun `rolled-back safety telemetry transaction does not poison idempotency cache for retries`() {
        val managerToken = login("manager01")["accessToken"].asText()
        val tripId = createVehicleAndStartedTrip(managerToken)

        val txTemplate = TransactionTemplate(transactionManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }

        val retryKey = "loc-$tripId-rollback-safe-key"
        try {
            txTemplate.executeWithoutResult {
                val claimed = driverSafetyService.claimIdempotencyKey(retryKey, "driver01", tripId)
                assertTrue(claimed)
                driverSafetyService.recordTelemetrySafety(
                    driverUsername = "driver01",
                    delta = SafetyTelemetryDelta(harshBrakingCount = 1)
                )
                throw IllegalStateException("Simulated downstream failure forcing rollback")
            }
        } catch (_: IllegalStateException) {
            // Expected rollback
        }

        // Retry with the same key must succeed because the rolled-back tx did NOT populate afterCommit cache
        val reclaimed = txTemplate.execute {
            val claimed = driverSafetyService.claimIdempotencyKey(retryKey, "driver01", tripId)
            assertTrue(claimed, "Expected rolled-back idempotency key to remain claimable on retry")
            driverSafetyService.recordTelemetrySafety(
                driverUsername = "driver01",
                delta = SafetyTelemetryDelta(harshBrakingCount = 1)
            )
            claimed
        }
        assertEquals(true, reclaimed)

        // Duplicate retry AFTER commit must be rejected as idempotent duplicate
        val duplicateAfterCommit = driverSafetyService.claimIdempotencyKey(retryKey, "driver01", tripId)
        assertFalse(duplicateAfterCommit)
    }

    @Test
    fun `telemetry batch writer flushes via JDBC batchUpdate and expired tracking token auto-renews`() {
        val managerToken = login("manager01")["accessToken"].asText()
        val driverToken = login("driver01")["accessToken"].asText()
        val tripId = createVehicleAndStartedTrip(managerToken)

        // Send 3 GPS pings and flush via JdbcTemplate.batchUpdate()
        repeat(3) { idx ->
            mockMvc.perform(
                post("/api/trips/$tripId/location")
                    .header("Authorization", "Bearer $driverToken")
                    .header("Idempotency-Key", "batch-test-$tripId-$idx")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            mapOf(
                                "latitude" to (-6.20 - idx * 0.01),
                                "longitude" to (106.82 + idx * 0.01)
                            )
                        )
                    )
            ).andExpect(status().isOk)
        }

        val flushResult = telemetryBatchWriter.flushNow()
        assertTrue(flushResult.batchCommitted)
        val persistedCount = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM trip_locations WHERE trip_id = ?",
            Long::class.java,
            tripId
        ) ?: 0L
        assertEquals(3L, persistedCount)

        // Force tracking token expiry in DB, then verify POST /tracking-token auto-renews it
        val trip = tripRepository.findById(tripId).orElseThrow()
        val oldToken = "expired-token-$tripId"
        trip.trackingToken = oldToken
        trip.trackingTokenExpiresAt = Instant.now().minus(2, ChronoUnit.HOURS)
        tripRepository.save(trip)

        val renewRes = mockMvc.perform(
            post("/api/trips/$tripId/tracking-token")
                .header("Authorization", "Bearer $managerToken")
        )
            .andExpect(status().isOk)
            .andReturn()
        val renewedJson = objectMapper.readTree(renewRes.response.contentAsString)
        val newToken = renewedJson["trackingToken"].asText()
        val newExpiresAt = Instant.parse(renewedJson["trackingTokenExpiresAt"].asText())

        assertNotEquals(oldToken, newToken)
        assertTrue(newExpiresAt.isAfter(Instant.now().plus(24, ChronoUnit.HOURS)))
    }

    private fun createVehicleAndStartedTrip(managerToken: String): Long {
        val plate = "B ${(1000..9999).random()} FL"
        mockMvc.perform(
            post("/api/vehicles")
                .header("Authorization", "Bearer $managerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("plateNumber" to plate, "model" to "Elf", "type" to "Truck")))
        ).andExpect(status().isOk)

        val tripRes = mockMvc.perform(
            post("/api/trips")
                .header("Authorization", "Bearer $managerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        mapOf(
                            "origin" to "Jakarta Hub",
                            "destination" to "Bekasi Hub",
                            "vehiclePlate" to plate,
                            "driverUsername" to "driver01",
                            "etaMinutes" to 45
                        )
                    )
                )
        ).andExpect(status().isOk).andReturn()
        val tripId = objectMapper.readTree(tripRes.response.contentAsString)["id"].asLong()

        val driverToken = login("driver01")["accessToken"].asText()
        mockMvc.perform(
            post("/api/trips/$tripId/start")
                .header("Authorization", "Bearer $driverToken")
        ).andExpect(status().isOk)
        return tripId
    }
}
