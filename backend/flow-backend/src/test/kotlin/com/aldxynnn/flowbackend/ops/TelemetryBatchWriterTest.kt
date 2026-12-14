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
import org.springframework.dao.DataIntegrityViolationException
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
    fun `isolates poison-pill constraint violation rows so valid rows still persist without infinite retry`() {
        val repo = mock(TripLocationRepository::class.java)
        `when`(repo.saveAll(Mockito.anyList<TripLocation>()))
            .thenThrow(DataIntegrityViolationException("FK violation on trip 999"))
        `when`(repo.save(Mockito.any(TripLocation::class.java))).thenAnswer { inv ->
            val loc = inv.getArgument<TripLocation>(0)
            if (loc.tripId == 999L) {
                throw DataIntegrityViolationException("FK violation on trip 999")
            }
            loc
        }

        val registry = SimpleMeterRegistry()
        val writer = TelemetryBatchWriter(
            tripLocationRepository = repo,
            meterRegistry = registry,
            flushIntervalSeconds = 3L,
            bufferCapacity = 256,
            autoSchedule = false
        )

        writer.enqueue(BufferedTelemetryEntry(source = "DRIVER_API", tripId = 10L, latitude = -6.2, longitude = 106.8))
        writer.enqueue(BufferedTelemetryEntry(source = "DRIVER_API", tripId = 999L, latitude = -6.21, longitude = 106.81))
        writer.enqueue(BufferedTelemetryEntry(source = "DRIVER_API", tripId = 11L, latitude = -6.22, longitude = 106.82))

        val result = writer.flushNow()
        assertTrue(result.batchCommitted)
        assertEquals(3, result.drainedCount)
        assertEquals(2, result.persistedRows)
        assertEquals(0, writer.bufferDepth())
        assertEquals(1L, writer.droppedPingsTotal())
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
