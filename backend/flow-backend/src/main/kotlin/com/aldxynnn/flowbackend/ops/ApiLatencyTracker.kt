package com.aldxynnn.flowbackend.ops

import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Lightweight rolling API latency tracker that records `/api/` request durations
 * in a bounded ring buffer and exposes `flow.api.latency.p95` via Micrometer.
 *
 * Long-lived SSE streams (`/api/ops/xray/metrics`) are excluded so open streams
 * never distort request latency percentiles.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
class ApiLatencyTracker(
    meterRegistry: MeterRegistry
) : OncePerRequestFilter() {

    private val samplesMicros = AtomicLongArray(RING_SIZE)
    private val writeIndex = AtomicInteger(0)
    private val totalRecorded = AtomicInteger(0)
    private val requestTimer: Timer = Timer.builder("flow.api.request.duration")
        .description("HTTP API request duration")
        .register(meterRegistry)

    init {
        Gauge.builder("flow.api.latency.p95", this) { it.p95Ms() }
            .baseUnit("milliseconds")
            .description("Rolling p95 API latency in milliseconds")
            .register(meterRegistry)
    }

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val uri = request.requestURI ?: return true
        if (!uri.startsWith("/api/")) return true
        if (uri == "/api/ops/xray/metrics") return true
        return false
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val startNanos = System.nanoTime()
        try {
            filterChain.doFilter(request, response)
        } finally {
            val elapsedNanos = (System.nanoTime() - startNanos).coerceAtLeast(0L)
            recordNanos(elapsedNanos)
        }
    }

    fun recordNanos(elapsedNanos: Long) {
        requestTimer.record(elapsedNanos, TimeUnit.NANOSECONDS)
        val micros = (elapsedNanos / 1_000L).coerceAtLeast(1L)
        val idx = Math.floorMod(writeIndex.getAndIncrement(), RING_SIZE)
        samplesMicros.set(idx, micros)
        totalRecorded.updateAndGet { current -> (current + 1).coerceAtMost(RING_SIZE) }
    }

    fun p95Ms(): Double = percentileMs(0.95)

    fun p50Ms(): Double = percentileMs(0.50)

    fun sampleCount(): Int = totalRecorded.get()

    private fun percentileMs(percentile: Double): Double {
        val count = totalRecorded.get()
        if (count == 0) return 0.0
        val snapshot = LongArray(count) { i -> samplesMicros.get(i) }
        snapshot.sort()
        val rank = (ceil(percentile * count).toInt() - 1).coerceIn(0, count - 1)
        val ms = snapshot[rank] / 1_000.0
        return (ms * 10.0).roundToInt() / 10.0
    }

    companion object {
        private const val RING_SIZE = 512
    }
}
