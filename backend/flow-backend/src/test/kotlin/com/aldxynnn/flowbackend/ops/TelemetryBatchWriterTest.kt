package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.time.Instant

class TelemetryBatchWriterTest {

    @Test
    fun `coalesces pings into a single DB batch and preserves read-your-writes visibility`() {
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

        // Read-your-writes consistency before scheduled flush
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
    fun `drops pings cleanly when bounded buffer reaches capacity`() {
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
                    source = "DRIVER_API",
                    tripId = 99L,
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
}
