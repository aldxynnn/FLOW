package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Service
import java.sql.Timestamp
import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

data class BufferedTelemetryEntry(
    val source: String,
    val tripId: Long? = null,
    val subjectId: String? = null,
    val latitude: Double,
    val longitude: Double,
    val recordedAt: Instant = Instant.now(),
    val retryCount: Int = 0
)

data class TelemetryFlushResult(
    val drainedCount: Int,
    val persistedRows: Int,
    val batchCommitted: Boolean,
    val flushedAt: Instant
)

/**
 * Bounded in-memory telemetry buffer that coalesces GPS pings and persists them via
 * genuine JDBC batch inserts (`JdbcTemplate.batchUpdate`) every 3 seconds, bypassing
 * Hibernate's single-row IDENTITY insert limitation.
 *
 * Keeps an `inFlight` snapshot during flushes so read-your-writes queries have no gap
 * between `drainTo()` and commit, and isolates per-row integrity failures so one bad row
 * never becomes a poison pill.
 */
@Service
class TelemetryBatchWriter @Autowired constructor(
    private val tripLocationRepository: TripLocationRepository,
    meterRegistry: MeterRegistry,
    @Value("\${flow.telemetry.batch.flush-interval-seconds:3}")
    private val flushIntervalSeconds: Long = DEFAULT_FLUSH_INTERVAL_SECONDS,
    @Value("\${flow.telemetry.batch.capacity:10000}")
    private val bufferCapacity: Int = DEFAULT_BUFFER_CAPACITY,
    @Value("\${flow.telemetry.batch.auto-schedule:true}")
    private val autoSchedule: Boolean = true,
    private val jdbcTemplate: JdbcTemplate? = null
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val queue = ArrayBlockingQueue<BufferedTelemetryEntry>(bufferCapacity.coerceIn(256, 50_000))

    @Volatile
    private var inFlight: List<BufferedTelemetryEntry> = emptyList()

    private val pingsReceivedCounter: Counter = Counter.builder("flow.telemetry.pings.received")
        .description("Total GPS telemetry pings ingested into FLOW")
        .register(meterRegistry)

    private val dbBatchesWrittenCounter: Counter = Counter.builder("flow.telemetry.db.batches.written")
        .description("Total batched telemetry flushes written to PostgreSQL")
        .register(meterRegistry)

    private val droppedPingsCounter: Counter = Counter.builder("flow.telemetry.pings.dropped")
        .description("Telemetry pings dropped due to backpressure or permanent DB constraint errors")
        .register(meterRegistry)

    private val pingsReceivedTotal = AtomicLong(0L)
    private val dbBatchesWrittenTotal = AtomicLong(0L)
    private val droppedPingsTotal = AtomicLong(0L)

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
     * Returns `true` if accepted, `false` if dropped under backpressure.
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
        return true
    }

    /**
     * Returns both queued and currently-flushing locations for a specific trip so
     * immediate read-your-writes queries (`GET /api/trips/{id}/locations`, `/route`, and public tracking)
     * never observe a gap during a flush.
     */
    fun pendingLocationsForTrip(tripId: Long): List<TripLocation> {
        val flushing = inFlight.asSequence().filter { it.tripId == tripId }
        val queued = queue.asSequence().filter { it.tripId == tripId }
        return (flushing + queued)
            .map { it.toTripLocation() }
            .toList()
    }

    /**
     * Drains up to [MAX_FLUSH_CHUNK] entries and persists them in a real JDBC batch.
     * On batch error, isolates rows individually so permanent constraint violations are dropped
     * instead of trapping the whole queue in an infinite retry loop.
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

        val tripEntries = drained.filter { it.tripId != null }
        inFlight = tripEntries

        try {
            if (tripEntries.isEmpty()) {
                return TelemetryFlushResult(
                    drainedCount = drained.size,
                    persistedRows = 0,
                    batchCommitted = true,
                    flushedAt = now
                )
            }

            val persistedCount = try {
                persistBatch(tripEntries)
                tripEntries.size
            } catch (batchEx: Exception) {
                log.warn(
                    "Batch telemetry insert failed for {} rows ({}); falling back to per-row isolation",
                    tripEntries.size,
                    batchEx.message
                )
                persistWithRowIsolation(tripEntries)
            }

            if (persistedCount > 0) {
                dbBatchesWrittenTotal.incrementAndGet()
                dbBatchesWrittenCounter.increment()
            }

            return TelemetryFlushResult(
                drainedCount = drained.size,
                persistedRows = persistedCount,
                batchCommitted = persistedCount > 0,
                flushedAt = now
            )
        } finally {
            inFlight = emptyList()
        }
    }

    fun bufferDepth(): Int = queue.size + inFlight.size
    fun droppedPingsTotal(): Long = droppedPingsTotal.get()

    fun dbCompressionRatio(): Double {
        val pings = pingsReceivedTotal.get()
        if (pings == 0L) return 1.0
        val batches = dbBatchesWrittenTotal.get().coerceAtLeast(1L)
        val ratio = pings.toDouble() / batches.toDouble()
        return (ratio * 10.0).roundToInt() / 10.0
    }

    private fun persistBatch(entries: List<BufferedTelemetryEntry>) {
        if (jdbcTemplate != null) {
            jdbcTemplate.batchUpdate(INSERT_SQL, entries, JDBC_BATCH_SIZE) { ps, entry ->
                ps.setLong(1, requireNotNull(entry.tripId))
                ps.setDouble(2, entry.latitude)
                ps.setDouble(3, entry.longitude)
                ps.setTimestamp(4, Timestamp.from(entry.recordedAt))
            }
        } else {
            tripLocationRepository.saveAll(entries.map { it.toTripLocation() })
        }
    }

    private fun persistWithRowIsolation(entries: List<BufferedTelemetryEntry>): Int {
        var persisted = 0
        for (entry in entries) {
            try {
                if (jdbcTemplate != null) {
                    jdbcTemplate.update(
                        INSERT_SQL,
                        requireNotNull(entry.tripId),
                        entry.latitude,
                        entry.longitude,
                        Timestamp.from(entry.recordedAt)
                    )
                } else {
                    tripLocationRepository.save(entry.toTripLocation())
                }
                persisted++
            } catch (ex: DataIntegrityViolationException) {
                // Permanent error (e.g., deleted trip_id FK violation): drop poison row instead of infinite retry.
                droppedPingsTotal.incrementAndGet()
                droppedPingsCounter.increment()
                log.warn("Dropped poison telemetry row for tripId={}: {}", entry.tripId, ex.message)
            } catch (ex: Exception) {
                if (entry.retryCount < MAX_REQUEUE_ATTEMPTS) {
                    if (!queue.offer(entry.copy(retryCount = entry.retryCount + 1))) {
                        droppedPingsTotal.incrementAndGet()
                        droppedPingsCounter.increment()
                    }
                } else {
                    droppedPingsTotal.incrementAndGet()
                    droppedPingsCounter.increment()
                    log.warn(
                        "Dropped telemetry row for tripId={} after {} retries: {}",
                        entry.tripId,
                        MAX_REQUEUE_ATTEMPTS,
                        ex.message
                    )
                }
            }
        }
        return persisted
    }

    private fun BufferedTelemetryEntry.toTripLocation(): TripLocation = TripLocation(
        tripId = requireNotNull(tripId),
        latitude = latitude,
        longitude = longitude,
        recordedAt = recordedAt
    )

    companion object {
        const val DEFAULT_FLUSH_INTERVAL_SECONDS = 3L
        const val DEFAULT_BUFFER_CAPACITY = 10_000
        private const val MAX_FLUSH_CHUNK = 2_000
        private const val JDBC_BATCH_SIZE = 200
        private const val MAX_REQUEUE_ATTEMPTS = 3
        private const val INSERT_SQL =
            "INSERT INTO trip_locations (trip_id, latitude, longitude, recorded_at) VALUES (?, ?, ?, ?)"
    }
}
