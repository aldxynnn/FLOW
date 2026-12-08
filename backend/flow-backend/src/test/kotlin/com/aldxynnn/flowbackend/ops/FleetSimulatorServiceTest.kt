package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.atLeastOnce
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.access.prepost.PreAuthorize
import java.time.Instant

@ExtendWith(MockitoExtension::class)
class FleetSimulatorServiceTest {

    @Mock
    lateinit var broadcaster: OpsEventBroadcaster

    @Mock
    lateinit var auditService: AuditService

    @Mock
    lateinit var tripRepository: TripRepository

    @Mock
    lateinit var tripLocationRepository: TripLocationRepository

    private lateinit var routingService: OsrmRoutingService
    private lateinit var simulator: FleetSimulatorService

    @BeforeEach
    fun setUp() {
        routingService = OsrmRoutingService(
            objectMapper = ObjectMapper(),
            baseUrl = "http://127.0.0.1:1",
            timeoutMs = 500L,
            externalEnabled = false
        )
        simulator = FleetSimulatorService(
            routingService = routingService,
            broadcaster = broadcaster,
            auditService = auditService,
            tripRepository = tripRepository,
            tripLocationRepository = tripLocationRepository,
            meterRegistry = SimpleMeterRegistry(),
            autoStart = false
        )
    }

    @AfterEach
    fun tearDown() {
        simulator.shutdown()
    }

    private fun <T> anyNonNull(): T {
        any<T>()
        @Suppress("UNCHECKED_CAST")
        return Unit as T
    }

    private fun <T> eqNonNull(value: T): T {
        eq(value)
        return value
    }

    @Test
    fun `start initializes 20-50 active vehicles, advances on tick, and flushes buffered telemetry in batches`() {
        `when`(tripRepository.findAllByOrderByIdDesc()).thenReturn(emptyList())

        val state = simulator.start(25)
        assertTrue(state.running)
        assertEquals(25, state.vehicleCount)
        assertTrue(state.stats.coldChainVehicles > 0)
        assertTrue(state.stats.idleVehicles >= 6)

        val before = state.vehicles.first { it.id == "SIM-01" }
        val tickEvent = simulator.tick(Instant.now())
        val after = tickEvent.vehicles.first { it.id == "SIM-01" }

        assertEquals(1L, tickEvent.tickNumber)
        assertTrue(
            before.latitude != after.latitude || before.longitude != after.longitude,
            "Vehicle should advance smoothly along corridor route on tick"
        )
        assertTrue(tickEvent.stats.bufferedPingsPending >= 25)

        val flushed = simulator.flushTelemetryBatch()
        assertTrue(flushed >= 25)
        assertEquals(1L, simulator.getState().stats.batchesFlushed)

        val stopped = simulator.stop()
        assertFalse(stopped.running)
    }

    @Test
    fun `chaos hazard detects affected active trips, recomputes detours, updates ETAs, and broadcasts HAZARD_REROUTE`() {
        val state = simulator.start(30)
        val sampleVehicle = state.vehicles.first { it.status == SimVehicleStatus.ACTIVE }
        // Place hazard directly on the sample vehicle's next route point
        val targetCoord = sampleVehicle.routeCoordinates.last()

        val result = simulator.injectHazard(
            HazardRequest(
                label = "Test Corridor Flood",
                type = HazardType.FLOOD,
                latitude = targetCoord[1],
                longitude = targetCoord[0],
                radiusMeters = 10_000.0
            )
        )

        assertTrue(result.affectedCount >= 1, "At least one active vehicle should be affected by the hazard")
        assertTrue(result.reroutedTrips.any { it.vehicleId == sampleVehicle.id })
        val reroutedSummary = result.reroutedTrips.first { it.vehicleId == sampleVehicle.id }
        assertTrue(reroutedSummary.newEtaMinutes > reroutedSummary.previousEtaMinutes)

        val updatedVehicle = simulator.getState().vehicles.first { it.id == sampleVehicle.id }
        assertEquals(SimVehicleStatus.REROUTED, updatedVehicle.status)

        verify(broadcaster, atLeastOnce()).broadcast(eqNonNull("HAZARD_REROUTE"), anyNonNull())
    }

    @Test
    fun `chaos breakdown runs autonomous rescue optimizer selecting nearest capable idle vehicle`() {
        simulator.start(30)

        val event = simulator.triggerBreakdown(
            BreakdownRequest(vehicleId = "SIM-01", reason = "Alternator failure")
        )

        assertEquals("SIM-01", event.brokenVehicleId)
        assertNotNull(event.rescueVehicleId)
        assertTrue(event.rescueVehicleId.startsWith("RSC-"))
        assertTrue(event.rescueCapacityKg >= event.cargoWeightKg)
        assertTrue(event.rescueEtaMinutes >= 6)

        val afterState = simulator.getState()
        val broken = afterState.vehicles.first { it.id == "SIM-01" }
        val rescue = afterState.vehicles.first { it.id == event.rescueVehicleId }

        assertEquals(SimVehicleStatus.BROKEN_DOWN, broken.status)
        assertEquals(0.0, broken.speedKmh)
        assertEquals(SimVehicleStatus.RESCUE_EN_ROUTE, rescue.status)
        assertEquals("SIM-01", rescue.rescueForVehicleId)

        verify(broadcaster, atLeastOnce()).broadcast(eqNonNull("RESCUE_DISPATCHED"), anyNonNull())
    }

    @Test
    fun `chaos deadzone marks vehicle STALE for 15s, buffers pings, and burst-syncs cleanly with idempotency`() {
        simulator.start(20)
        val t0 = Instant.parse("2026-12-08T10:00:00Z")

        val started = simulator.triggerDeadzone(
            DeadzoneRequest(vehicleId = "SIM-02", durationSeconds = 15),
            now = t0
        )
        assertEquals("SIM-02", started.vehicleId)
        assertEquals(SimVehicleStatus.STALE, started.status)

        val staleSnapshot = simulator.getState(t0).vehicles.first { it.id == "SIM-02" }
        val frozenLat = staleSnapshot.latitude
        val frozenLng = staleSnapshot.longitude

        // Simulate 14 ticks while in deadzone: reported position stays frozen and status stays STALE
        for (sec in 1..14) {
            val tick = simulator.tick(t0.plusSeconds(sec.toLong()))
            val v = tick.vehicles.first { it.id == "SIM-02" }
            assertEquals(SimVehicleStatus.STALE, v.status)
            assertEquals(frozenLat, v.latitude)
            assertEquals(frozenLng, v.longitude)
        }

        // At 15s, deadzone expires -> burst-syncs missed trajectory and restores ACTIVE
        val recoveredTick = simulator.tick(t0.plusSeconds(15))
        val recovered = recoveredTick.vehicles.first { it.id == "SIM-02" }
        assertEquals(SimVehicleStatus.ACTIVE, recovered.status)
        verify(broadcaster, atLeastOnce()).broadcast(eqNonNull("DEADZONE_SYNCED"), anyNonNull())

        // Verify idempotency deduplication when duplicate keys are replayed
        val duplicateKey = "dz-SIM-02-replay-test"
        val pts = listOf(
            BufferedTelemetryPoint(duplicateKey, -6.21, 106.85, 90.0, 60.0, t0.plusSeconds(20)),
            BufferedTelemetryPoint(duplicateKey, -6.21, 106.85, 90.0, 60.0, t0.plusSeconds(20)),
            BufferedTelemetryPoint("dz-SIM-02-unique-test", -6.22, 106.86, 90.0, 60.0, t0.plusSeconds(21))
        )
        val syncEvent = simulator.burstSyncDeadzonePoints("SIM-02", pts, t0.plusSeconds(22))
        assertEquals(3, syncEvent.bufferedPointsCount)
        assertEquals(2, syncEvent.uniqueSyncedCount)
        assertEquals(1, syncEvent.duplicatesIgnored)
    }

    @Test
    fun `controller enforces ADMIN and DISPATCHER RBAC on simulator and chaos endpoints`() {
        val methods = listOf("start", "stop", "injectHazard", "clearHazards", "triggerBreakdown", "triggerDeadzone")
        methods.forEach { methodName ->
            val method = OpsSimulatorController::class.java.methods.first { it.name == methodName }
            val preAuthorize = method.getAnnotation(PreAuthorize::class.java)
            assertNotNull(preAuthorize, "Method $methodName must declare @PreAuthorize")
            assertEquals("hasAnyRole('ADMIN','DISPATCHER')", preAuthorize.value)
        }
    }
}
