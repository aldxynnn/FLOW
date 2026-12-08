package com.aldxynnn.flowbackend.ai

import com.aldxynnn.flowbackend.ops.SimulatorStateResponse
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

enum class AiDispatchProvider {
    GEMINI_FUNCTION_CALLING,
    LOCAL_FALLBACK
}

enum class AiToolStatus {
    SUCCESS,
    ERROR
}

data class AiDispatchCommandRequest(
    @field:NotBlank(message = "Command must not be blank")
    @field:Size(max = 500, message = "Command must not exceed 500 characters")
    val command: String,
    @field:Size(max = 16)
    val locale: String? = "id-ID"
)

data class ExecutionTraceStep(
    val stepIndex: Int,
    val toolName: String,
    val category: String,
    val arguments: Map<String, Any?>,
    val durationMs: Long,
    val status: AiToolStatus = AiToolStatus.SUCCESS,
    val outcomeSummary: String,
    val resultData: Map<String, Any?> = emptyMap()
)

data class AiMapMutation(
    val focusLatitude: Double? = null,
    val focusLongitude: Double? = null,
    val focusZoom: Double? = null,
    val focusLabel: String? = null,
    val highlightedVehicleIds: List<String> = emptyList(),
    val highlightedHazardId: String? = null
)

data class DelayNotificationDraft(
    val tripCode: String,
    val vehicleId: String,
    val vehiclePlate: String,
    val destination: String,
    val status: String,
    val estimatedDelayMinutes: Int,
    val channel: String,
    val message: String
)

data class AiDispatchCommandResponse(
    val commandId: String,
    val command: String,
    val locale: String,
    val provider: AiDispatchProvider,
    val fallbackReason: String? = null,
    val summary: String,
    val totalDurationMs: Long,
    val executionTrace: List<ExecutionTraceStep>,
    val mapMutation: AiMapMutation,
    val delayNotificationDrafts: List<DelayNotificationDraft> = emptyList(),
    val simulatorState: SimulatorStateResponse? = null,
    val executedAt: Instant
)
