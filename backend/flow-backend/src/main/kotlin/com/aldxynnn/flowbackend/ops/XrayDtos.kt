package com.aldxynnn.flowbackend.ops

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import java.time.Instant

enum class XrayStageStatus {
    ACTIVE,
    IDLE,
    PRESSURE
}

data class XrayPipelineStage(
    val id: String,
    val label: String,
    val status: XrayStageStatus,
    val metric: String,
    val detail: String
)

data class XrayMetricsSnapshot(
    val timestamp: Instant,
    val pingsReceivedTotal: Long,
    val pingsPerSecond: Double,
    val dbBatchesWrittenTotal: Long,
    val dbCompressionRatio: Double,
    val bufferDepth: Int,
    val bufferCapacity: Int,
    val flushIntervalSeconds: Int,
    val lastFlushBatchSize: Int,
    val lastFlushAt: Instant?,
    val droppedPingsTotal: Long,
    val activeWsSessions: Int,
    val apiLatencyP95Ms: Double,
    val apiLatencyP50Ms: Double,
    val jvmHeapUsedMb: Double,
    val jvmHeapMaxMb: Double,
    val jvmHeapUsagePercent: Double,
    val simulatorRunning: Boolean,
    val activeSimVehicles: Int,
    val pipelineStages: List<XrayPipelineStage>
)

data class BurstTestRequest(
    @field:Min(50)
    @field:Max(200)
    val vehicleCount: Int = 200
)

data class BurstTestResponse(
    val vehicleCount: Int,
    val pingsEnqueued: Int,
    val batchesFlushed: Int,
    val bufferDepthAfter: Int,
    val dbCompressionRatio: Double,
    val elapsedMs: Long,
    val triggeredAt: Instant,
    val summary: String
)
