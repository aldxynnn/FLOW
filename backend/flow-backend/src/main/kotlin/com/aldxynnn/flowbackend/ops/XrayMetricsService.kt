package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Service
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Aggregates live backend telemetry pipeline metrics for the Engineering X-Ray Overlay,
 * registers `flow.ws.sessions.active`, and runs bounded free-tier-safe burst tests.
 */
@Service
class XrayMetricsService(
    private val telemetryBatchWriter: TelemetryBatchWriter,
    private val apiLatencyTracker: ApiLatencyTracker,
    private val broadcaster: OpsEventBroadcaster,
    private val simulatorService: FleetSimulatorService,
    private val auditService: AuditService,
    meterRegistry: MeterRegistry
) {
    private val lastBurstAtMs = AtomicLong(0L)

    init {
        Gauge.builder("flow.ws.sessions.active", broadcaster) { it.activeSessionCount().toDouble() }
            .description("Active authenticated WebSocket client sessions on /ws/ops")
            .register(meterRegistry)
    }

    fun snapshot(): XrayMetricsSnapshot {
        val now = Instant.now()
        val runtime = Runtime.getRuntime()
        val usedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val maxBytes = runtime.maxMemory().coerceAtLeast(1L)
        val usedMb = round1(usedBytes / BYTES_PER_MB)
        val maxMb = round1(maxBytes / BYTES_PER_MB)
        val heapPct = round1((usedBytes.toDouble() / maxBytes.toDouble()) * 100.0).coerceIn(0.0, 100.0)

        val simState = simulatorService.getState()
        val activeSimVehicles = simState.vehicles.count { it.status != SimVehicleStatus.IDLE }
        val wsSessions = broadcaster.activeSessionCount()
        val pingsPerSec = telemetryBatchWriter.pingsPerSecond()
        val bufferDepth = telemetryBatchWriter.bufferDepth()
        val bufferCapacity = telemetryBatchWriter.bufferCapacity()
        val compressionRatio = telemetryBatchWriter.dbCompressionRatio()
        val p95Ms = apiLatencyTracker.p95Ms()
        val p50Ms = apiLatencyTracker.p50Ms()

        val bufferUtilization = if (bufferCapacity > 0) bufferDepth.toDouble() / bufferCapacity else 0.0
        val bufferStatus = when {
            bufferUtilization >= 0.75 -> XrayStageStatus.PRESSURE
            bufferDepth > 0 || pingsPerSec > 0.0 -> XrayStageStatus.ACTIVE
            else -> XrayStageStatus.IDLE
        }

        val stages = listOf(
            XrayPipelineStage(
                id = "drivers",
                label = "Drivers",
                status = if (pingsPerSec > 0.0 || activeSimVehicles > 0) XrayStageStatus.ACTIVE else XrayStageStatus.IDLE,
                metric = "${pingsPerSec} pings/s",
                detail = if (simState.running) "$activeSimVehicles sim + live GPS" else "Live mobile / PWA GPS"
            ),
            XrayPipelineStage(
                id = "ws-broker",
                label = "WS Broker",
                status = if (wsSessions > 0) XrayStageStatus.ACTIVE else XrayStageStatus.IDLE,
                metric = "$wsSessions clients",
                detail = "/ws/ops fan-out"
            ),
            XrayPipelineStage(
                id = "batch-buffer",
                label = "Batch Buffer",
                status = bufferStatus,
                metric = "$bufferDepth / $bufferCapacity",
                detail = "Flush every ${telemetryBatchWriter.flushIntervalSeconds()}s"
            ),
            XrayPipelineStage(
                id = "postgis",
                label = "PostGIS",
                status = if (telemetryBatchWriter.dbBatchesWrittenTotal() > 0) XrayStageStatus.ACTIVE else XrayStageStatus.IDLE,
                metric = "${compressionRatio}x ratio",
                detail = "${telemetryBatchWriter.dbBatchesWrittenTotal()} batches written"
            ),
            XrayPipelineStage(
                id = "canvas-3d",
                label = "3D Canvas",
                status = if (wsSessions > 0) XrayStageStatus.ACTIVE else XrayStageStatus.IDLE,
                metric = "p95 ${p95Ms}ms",
                detail = "deck.gl + MapLibre"
            )
        )

        return XrayMetricsSnapshot(
            timestamp = now,
            pingsReceivedTotal = telemetryBatchWriter.pingsReceivedTotal(),
            pingsPerSecond = pingsPerSec,
            dbBatchesWrittenTotal = telemetryBatchWriter.dbBatchesWrittenTotal(),
            dbCompressionRatio = compressionRatio,
            bufferDepth = bufferDepth,
            bufferCapacity = bufferCapacity,
            flushIntervalSeconds = telemetryBatchWriter.flushIntervalSeconds(),
            lastFlushBatchSize = telemetryBatchWriter.lastFlushBatchSize(),
            lastFlushAt = telemetryBatchWriter.lastFlushAt(),
            droppedPingsTotal = telemetryBatchWriter.droppedPingsTotal(),
            activeWsSessions = wsSessions,
            apiLatencyP95Ms = p95Ms,
            apiLatencyP50Ms = p50Ms,
            jvmHeapUsedMb = usedMb,
            jvmHeapMaxMb = maxMb,
            jvmHeapUsagePercent = heapPct,
            simulatorRunning = simState.running,
            activeSimVehicles = activeSimVehicles,
            pipelineStages = stages
        )
    }

    /**
     * Runs a bounded synthetic telemetry burst (up to 200 vehicles × 3 pings = 600 pings)
     * through [TelemetryBatchWriter] to demonstrate batch compression safely on free-tier Railway.
     */
    fun runBurstTest(vehicleCount: Int = MAX_BURST_VEHICLES, triggeredBy: String): BurstTestResponse {
        val nowMs = System.currentTimeMillis()
        val prev = lastBurstAtMs.get()
        if (nowMs - prev < BURST_COOLDOWN_MS) {
            val waitSec = ((BURST_COOLDOWN_MS - (nowMs - prev) + 999L) / 1000L).coerceAtLeast(1L)
            throw ConflictException("Burst test cooldown active. Retry in ${waitSec}s.")
        }
        lastBurstAtMs.set(nowMs)

        val clampedVehicles = vehicleCount.coerceIn(MIN_BURST_VEHICLES, MAX_BURST_VEHICLES)
        val startedNanos = System.nanoTime()
        val now = Instant.now()
        var enqueued = 0

        for (v in 0 until clampedVehicles) {
            val baseLat = -6.2088 - (v % 40) * 0.015
            val baseLng = 106.8456 + (v / 40) * 0.08
            for (step in 0 until PINGS_PER_VEHICLE) {
                val accepted = telemetryBatchWriter.enqueue(
                    BufferedTelemetryEntry(
                        source = "XRAY_BURST",
                        tripId = null,
                        subjectId = "BURST-${(v + 1).toString().padStart(3, '0')}",
                        latitude = baseLat + step * 0.0005,
                        longitude = baseLng + step * 0.0005,
                        recordedAt = now
                    )
                )
                if (accepted) enqueued++
            }
        }

        val flushResult = telemetryBatchWriter.flushNow()
        val elapsedMs = ((System.nanoTime() - startedNanos) / 1_000_000L).coerceAtLeast(1L)
        val compressionRatio = telemetryBatchWriter.dbCompressionRatio()
        val batches = if (flushResult.batchCommitted) 1 else 0

        val response = BurstTestResponse(
            vehicleCount = clampedVehicles,
            pingsEnqueued = enqueued,
            batchesFlushed = batches,
            bufferDepthAfter = telemetryBatchWriter.bufferDepth(),
            dbCompressionRatio = compressionRatio,
            elapsedMs = elapsedMs,
            triggeredAt = now,
            summary = "Ingested $enqueued GPS pings from $clampedVehicles virtual vehicles into $batches compressed DB batch in ${elapsedMs}ms (${compressionRatio}x write compression)."
        )

        auditService.record(
            action = "XRAY_BURST_TEST",
            entityType = "TELEMETRY_PIPELINE",
            details = "Admin $triggeredBy ran ${clampedVehicles}-vehicle burst test: $enqueued pings -> $batches batch (${elapsedMs}ms)"
        )
        broadcaster.broadcast("xray.burst.completed", response)
        return response
    }

    private fun round1(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    companion object {
        private const val BYTES_PER_MB = 1024.0 * 1024.0
        private const val MIN_BURST_VEHICLES = 50
        private const val MAX_BURST_VEHICLES = 200
        private const val PINGS_PER_VEHICLE = 3
        private const val BURST_COOLDOWN_MS = 5_000L
    }
}
