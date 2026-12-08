package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.web.socket.WebSocketSession
import java.time.Instant

class TelemetryBatchWriterAndXrayTest {

    @Test
    fun `TelemetryBatchWriter coalesces pings into single DB batch and updates Micrometer metrics`() {
        val repo = mock(TripLocationRepository::class.java)
        `when`(repo.saveAll(Mockito.anyList<TripLocation>())).thenAnswer { it.arguments[0] }
        val registry = SimpleMeterRegistry()

        val writer = TelemetryBatchWriter(
            tripLocationRepository = repo,
            meterRegistry = registry,
            flushIntervalSeconds = 3L,
            bufferCapacity = 512,
            autoSchedule = false
        )

        repeat(25) { i ->
            assertTrue(
                writer.enqueue(
                    BufferedTelemetryEntry(
                        source = "DRIVER_API",
                        tripId = 42L,
                        latitude = -6.20 + i * 0.0001,
                        longitude = 106.84 + i * 0.0001,
                        recordedAt = Instant.now()
                    )
                )
            )
        }

        // Read-your-writes consistency before flush
        assertEquals(25, writer.pendingLocationsForTrip(42L).size)
        assertEquals(25, writer.bufferDepth())
        assertEquals(25.0, registry.counter("flow.telemetry.pings.received").count())

        val flushResult = writer.flushNow()
        assertTrue(flushResult.batchCommitted)
        assertEquals(25, flushResult.drainedCount)
        assertEquals(25, flushResult.persistedRows)
        assertEquals(0, writer.bufferDepth())
        assertEquals(1.0, registry.counter("flow.telemetry.db.batches.written").count())
        assertEquals(25.0, writer.dbCompressionRatio())
        verify(repo, times(1)).saveAll(Mockito.anyList<TripLocation>())
    }

    @Test
    fun `TelemetryBatchWriter drops pings cleanly when bounded buffer reaches capacity`() {
        val repo = mock(TripLocationRepository::class.java)
        val registry = SimpleMeterRegistry()
        val writer = TelemetryBatchWriter(
            tripLocationRepository = repo,
            meterRegistry = registry,
            flushIntervalSeconds = 3L,
            bufferCapacity = 256,
            autoSchedule = false
        )

        var accepted = 0
        var rejected = 0
        repeat(270) {
            val ok = writer.enqueue(
                BufferedTelemetryEntry(
                    source = "SIMULATOR",
                    tripId = null,
                    latitude = -6.2,
                    longitude = 106.8
                )
            )
            if (ok) accepted++ else rejected++
        }

        assertEquals(256, accepted)
        assertEquals(14, rejected)
        assertEquals(14L, writer.droppedPingsTotal())
    }

    @Test
    fun `ApiLatencyTracker computes p95 and exposes flow api latency p95 gauge`() {
        val registry = SimpleMeterRegistry()
        val tracker = ApiLatencyTracker(registry)

        // 18 fast requests (10ms) + 2 slower requests (120ms) -> p95 is 120ms
        repeat(18) { tracker.recordNanos(10_000_000L) }
        repeat(2) { tracker.recordNanos(120_000_000L) }

        assertEquals(20, tracker.sampleCount())
        assertTrue(tracker.p95Ms() >= 100.0)
        assertTrue(tracker.p50Ms() <= 15.0)
        val gaugeValue = registry.get("flow.api.latency.p95").gauge().value()
        assertEquals(tracker.p95Ms(), gaugeValue)
    }

    @Test
    fun `XrayMetricsService emits 5 architecture stages, tracks WS sessions, and enforces burst cooldown`() {
        val repo = mock(TripLocationRepository::class.java)
        val tripRepo = mock(TripRepository::class.java)
        val auditService = mock(AuditService::class.java)
        val registry = SimpleMeterRegistry()
        val broadcaster = OpsEventBroadcaster(ObjectMapper())
        val wsSession = mock(WebSocketSession::class.java)
        `when`(wsSession.id).thenReturn("ws-1")
        `when`(wsSession.isOpen).thenReturn(true)
        broadcaster.register(wsSession)

        val writer = TelemetryBatchWriter(repo, registry, flushIntervalSeconds = 3L, autoSchedule = false)
        val latency = ApiLatencyTracker(registry)
        val routing = mock(OsrmRoutingService::class.java)
        val sim = FleetSimulatorService(routing, broadcaster, auditService, tripRepo, repo, registry, autoStart = false, telemetryBatchWriter = writer)
        val xray = XrayMetricsService(writer, latency, broadcaster, sim, auditService, registry)

        val burst = xray.runBurstTest(vehicleCount = 200, triggeredBy = "admin")
        assertEquals(200, burst.vehicleCount)
        assertEquals(600, burst.pingsEnqueued)
        assertEquals(1, burst.batchesFlushed)
        assertTrue(burst.dbCompressionRatio >= 100.0)

        // Immediate second burst should be rejected by free-tier cooldown guard
        assertThrows(ConflictException::class.java) {
            xray.runBurstTest(vehicleCount = 200, triggeredBy = "admin")
        }

        val snapshot = xray.snapshot()
        assertEquals(1, snapshot.activeWsSessions)
        assertEquals(1.0, registry.get("flow.ws.sessions.active").gauge().value())
        assertEquals(
            listOf("Drivers", "WS Broker", "Batch Buffer", "PostGIS", "3D Canvas"),
            snapshot.pipelineStages.map { it.label }
        )
        assertFalse(snapshot.jvmHeapMaxMb <= 0.0)
    }
}
