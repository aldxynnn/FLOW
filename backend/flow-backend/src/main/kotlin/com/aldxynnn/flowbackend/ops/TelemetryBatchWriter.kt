package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

data class BufferedTelemetryEntry(
    val source: String,
    val tripId: Long? = null,
    val subjectId: String? = null,
    val latitude: Double,
    val longitude: Double,
    val recordedAt: Instant = Instant.now(),
    val cargoTempCelsius: Double? = null,
    val doorOpen: Boolean? = null,
    val fuelPercent: Double? = null
)

data class TelemetryFlushResult(
    val drainedCount: Int,
    val persistedRows: Int,
    val batchCommitted: Boolean,
    val flushedAt: Instant
)

/**
 * Bounded in-memory telemetry buffer that coalesces high-frequency GPS pings
 * and flushes them in batches to PostgreSQL every 3 seconds.
 *
 * Exposes live Micrometer metrics:
 * - `flow.telemetry.pings.received`
 * - `flow.telemetry.db.batches.written`
 * - `flow.telemetry.buffer.size`
 */
@Service
class TelemetryBatchWriter(
    private val tripLocationRepository: TripLocationRepository,
    meterRegistry: MeterRegistry,
    @Value("\${flow.telemetry.batch.flush-interval-seconds:3}")
    private val flushIntervalSeconds: Long = DEFAULT_FLUSH_INTERVAL_SECONDS,
    @Value("\${flow.telemetry.batch.capacity:10000}")
    private val bufferCapacity: Int = DEFAULT_BUFFER_CAPACITY,
    @Value("\${flow.telemetry.batch.auto-schedule:true}")
    private val autoSchedule: Boolean = true
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val queue = ArrayBlockingQueue<BufferedTelemetryEntry>(bufferCapacity.coerceIn(256, 50_000))
    private val recentPingTimestamps = ConcurrentLinkedDeque<Long>()

    private val pingsReceivedCounter: Counter = Counter.builder("flow.telemetry.pings.received")
        .description("Total GPS telemetry pings ingested into FLOW")
        .register(meterRegistry)

    private val dbBatchesWrittenCounter: Counter = Counter.builder("flow.telemetry.db.batches.written")
        .description("Total batched telemetry flushes written to PostgreSQL")
        .register(meterRegistry)

    private val droppedPingsCounter: Counter = Counter.builder("flow.telemetry.pings.dropped")
        .description("Telemetry pings dropped due to bounded buffer backpressure")
        .register(meterRegistry)

    private val pingsReceivedTotal = AtomicLong(0L)
    private val dbBatchesWrittenTotal = AtomicLong(0L)
    private val persistedRowsTotal = AtomicLong(0L)
    private val droppedPingsTotal = AtomicLong(0L)
    private val lastFlushBatchSize = AtomicInteger(0)

    @Volatile
    private var lastFlushAt: Instant? = null

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "flow-telemetry-batch-writer").apply { isDaemon = true }
    }

    @Volatile
    private var flushFuture: ScheduledFuture<*>? = null

    init {
        Gauge.builder("flow.telemetry.buffer.size", this) { it.bufferDepth().toDouble() }
            .description("Current number of buffered telemetry pings awaiting batch flush")
            .register(meterRegistry)
    }

    @PostConstruct
    fun start() {
        if (!autoSchedule) return
        val interval = flushIntervalSeconds.coerceIn(1L, 30L)
        flushFuture = scheduler.scheduleAtFixedRate(
            {
                runCatching { flushNow() }
                    .onFailure { ex -> log.warn("TelemetryBatchWriter flush error: {}", ex.message) }
            },
            interval,
            interval,
            TimeUnit.SECONDS
        )
    }

    @PreDestroy
    fun shutdown() {
        flushFuture?.cancel(false)
        runCatching { flushNow() }
        scheduler.shutdownNow()
    }

    /**
     * Enqueues a telemetry ping into the bounded in-memory buffer.
     * Returns `true` if accepted, `false` if dropped under extreme backpressure.
     */
    fun enqueue(entry: BufferedTelemetryEntry): Boolean {
        val accepted = queue.offer(entry)
        if (!accepted) {
            droppedPingsTotal.incrementAndGet()
            droppedPingsCounter.increment()
            return false
        }
        pingsReceivedTotal.incrementAndGet()
        pingsReceivedCounter.increment()
        recordPingRateSample(System.currentTimeMillis())
        return true
    }

    /**
     * Returns any not-yet-flushed buffered locations for a specific trip so
     * immediate read-your-writes queries (`GET /api/trips/{id}/locations`) stay consistent.
     */
    fun pendingLocationsForTrip(tripId: Long): List<TripLocation> =
        queue.asSequence()
            .filter { it.tripId == tripId }
            .map { it.toTripLocation() }
            .toList()

    /**
     * Drains up to [MAX_FLUSH_CHUNK] entries from the bounded queue and persists
     * real trip locations in a single PostgreSQL batch (`saveAll`).
     */
    fun flushNow(): TelemetryFlushResult {
        val drained = ArrayList<BufferedTelemetryEntry>(minOf(queue.size.coerceAtLeast(16), MAX_FLUSH_CHUNK))
        queue.drainTo(drained, MAX_FLUSH_CHUNK)
        val now = Instant.now()
        if (drained.isEmpty()) {
            return TelemetryFlushResult(
                drainedCount = 0,
                persistedRows = 0,
                batchCommitted = false,
                flushedAt = now
            )
        }

        val tripRows = drained.mapNotNull { entry ->
            entry.tripId?.let { entry.toTripLocation() }
        }

        if (tripRows.isNotEmpty()) {
            runCatching {
                tripLocationRepository.saveAll(tripRows)
            }.onFailure { ex ->
                log.warn("Failed to persist {} buffered trip locations: {}", tripRows.size, ex.message)
                // Re-offer bounded rows on transient failure so data is not silently lost
                drained.filter { it.tripId != null }.forEach { queue.offer(it) }
                return TelemetryFlushResult(
                    drainedCount = drained.size,
                    persistedRows = 0,
                    batchCommitted = false,
                    flushedAt = now
                )
            }
            persistedRowsTotal.addAndGet(tripRows.size.toLong())
        }

        dbBatchesWrittenTotal.incrementAndGet()
        dbBatchesWrittenCounter.increment()
        lastFlushBatchSize.set(drained.size)
        lastFlushAt = now

        return TelemetryFlushResult(
            drainedCount = drained.size,
            persistedRows = tripRows.size,
            batchCommitted = true,
            flushedAt = now
        )
    }

    fun pingsReceivedTotal(): Long = pingsReceivedTotal.get()
    fun dbBatchesWrittenTotal(): Long = dbBatchesWrittenTotal.get()
    fun persistedRowsTotal(): Long = persistedRowsTotal.get()
    fun droppedPingsTotal(): Long = droppedPingsTotal.get()
    fun bufferDepth(): Int = queue.size
    fun bufferCapacity(): Int = bufferCapacity.coerceIn(256, 50_000)
    fun flushIntervalSeconds(): Int = flushIntervalSeconds.coerceIn(1L, 30L).toInt()
    fun lastFlushBatchSize(): Int = lastFlushBatchSize.get()
    fun lastFlushAt(): Instant? = lastFlushAt

    /**
     * Rolling pings/sec over the last 3-second sliding window for smooth live throughput display.
     */
    fun pingsPerSecond(): Double {
        val nowMs = System.currentTimeMillis()
        val cutoff = nowMs - RATE_WINDOW_MS
        while (true) {
            val head = recentPingTimestamps.peekFirst() ?: break
            if (head < cutoff) {
                recentPingTimestamps.pollFirst()
            } else {
                break
            }
        }
        val rate = recentPingTimestamps.size.toDouble() / (RATE_WINDOW_MS / 1000.0)
        return (rate * 10.0).roundToInt() / 10.0
    }

    /**
     * Ratio of ingested GPS pings to batched DB writes (e.g., 45.0 means 45 pings per DB write).
     */
    fun dbCompressionRatio(): Double {
        val pings = pingsReceivedTotal.get()
        if (pings == 0L) return 1.0
        val batches = dbBatchesWrittenTotal.get().coerceAtLeast(1L)
        val ratio = pings.toDouble() / batches.toDouble()
        return (ratio * 10.0).roundToInt() / 10.0
    }

    private fun recordPingRateSample(nowMs: Long) {
        recentPingTimestamps.addLast(nowMs)
        val cutoff = nowMs - RATE_WINDOW_MS
        while (recentPingTimestamps.size > MAX_RATE_SAMPLES) {
            recentPingTimestamps.pollFirst()
        }
        while (true) {
            val head = recentPingTimestamps.peekFirst() ?: break
            if (head < cutoff) {
                recentPingTimestamps.pollFirst()
            } else {
                break
            }
        }
    }

    private fun BufferedTelemetryEntry.toTripLocation(): TripLocation = TripLocation(
        tripId = requireNotNull(tripId),
        latitude = latitude,
        longitude = longitude,
        recordedAt = recordedAt,
        cargoTempCelsius = cargoTempCelsius,
        doorOpen = doorOpen,
        fuelPercent = fuelPercent
    )

    companion object {
        const val DEFAULT_FLUSH_INTERVAL_SECONDS = 3L
        const val DEFAULT_BUFFER_CAPACITY = 10_000
        private const val MAX_FLUSH_CHUNK = 2_000
        private const val RATE_WINDOW_MS = 3_000L
        private const val MAX_RATE_SAMPLES = 20_000
    }
}
