package com.aldxynnn.flowbackend.ops

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.annotation.PreDestroy
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RestController
@RequestMapping("/api/ops/xray")
@Tag(name = "Engineering X-Ray Observability")
class XrayObservabilityController(
    private val xrayMetricsService: XrayMetricsService
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val sseScheduler: ScheduledExecutorService = Executors.newScheduledThreadPool(2) { runnable ->
        Thread(runnable, "flow-xray-sse").apply { isDaemon = true }
    }

    @PreDestroy
    fun shutdown() {
        sseScheduler.shutdownNow()
    }

    @Operation(summary = "Stream live Engineering X-Ray metrics every 1 second (Admin only, SSE)")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/metrics", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun streamMetrics(): SseEmitter {
        val emitter = SseEmitter(SSE_TIMEOUT_MS)
        val closed = AtomicBoolean(false)

        val task = sseScheduler.scheduleAtFixedRate(
            {
                if (closed.get()) return@scheduleAtFixedRate
                runCatching {
                    val snapshot = xrayMetricsService.snapshot()
                    emitter.send(
                        SseEmitter.event()
                            .name("xray-metrics")
                            .data(snapshot, MediaType.APPLICATION_JSON)
                    )
                }.onFailure { ex ->
                    if (closed.compareAndSet(false, true)) {
                        log.debug("Closing X-Ray SSE stream: {}", ex.message)
                        runCatching { emitter.complete() }
                    }
                }
            },
            0L,
            1L,
            TimeUnit.SECONDS
        )

        val cleanup = {
            if (closed.compareAndSet(false, true)) {
                task.cancel(false)
            }
        }
        emitter.onCompletion(cleanup)
        emitter.onTimeout {
            cleanup()
            runCatching { emitter.complete() }
        }
        emitter.onError {
            cleanup()
        }
        return emitter
    }

    @Operation(summary = "Fetch a single Engineering X-Ray metrics snapshot (Admin only)")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/snapshot")
    fun snapshot(): XrayMetricsSnapshot = xrayMetricsService.snapshot()

    @Operation(summary = "Run a bounded 200-vehicle telemetry burst test (Admin only, free-tier safe)")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/burst-test")
    fun runBurstTest(
        @Valid @RequestBody(required = false) request: BurstTestRequest?,
        authentication: Authentication
    ): BurstTestResponse = xrayMetricsService.runBurstTest(
        vehicleCount = request?.vehicleCount ?: 200,
        triggeredBy = authentication.name
    )

    companion object {
        private const val SSE_TIMEOUT_MS = 5 * 60 * 1_000L
    }
}
