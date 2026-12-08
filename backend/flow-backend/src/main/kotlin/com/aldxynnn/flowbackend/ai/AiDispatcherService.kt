package com.aldxynnn.flowbackend.ai

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.ops.CargoType
import com.aldxynnn.flowbackend.ops.FleetSimulatorService
import com.aldxynnn.flowbackend.ops.HazardRequest
import com.aldxynnn.flowbackend.ops.HazardType
import com.aldxynnn.flowbackend.ops.SimVehicleStatus
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.UUID

/**
 * Agentic Tool-Calling AI Dispatcher ("Jarvis for Logistics").
 *
 * Uses Gemini Function Calling (`GEMINI_API_KEY`) when configured and reachable,
 * with strict RBAC + argument validation on every internal tool call, and falls back
 * deterministically to a bilingual Indonesian/English operational intent parser whenever
 * the external API key is unset, rate-limited, or times out.
 */
@Service
class AiDispatcherService(
    private val simulatorService: FleetSimulatorService,
    private val coldChainAnomalyService: ColdChainAnomalyService,
    private val tripRepository: TripRepository,
    private val vehicleRepository: VehicleRepository,
    private val auditService: AuditService,
    private val broadcaster: OpsEventBroadcaster,
    private val meterRegistry: MeterRegistry,
    private val objectMapper: ObjectMapper,
    @Value("\${flow.ai.gemini.api-key:}") private val geminiApiKey: String = "",
    @Value("\${flow.ai.gemini.model:gemini-2.5-flash}") private val geminiModel: String = "gemini-2.5-flash"
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .build()

    internal data class ToolExecutionOutput(
        val step: ExecutionTraceStep,
        val payload: Map<String, Any?>,
        val mapMutation: AiMapMutation = AiMapMutation(),
        val drafts: List<DelayNotificationDraft> = emptyList()
    )

    private data class LocationPreset(
        val keywords: List<String>,
        val label: String,
        val lat: Double,
        val lng: Double,
        val defaultRadiusMeters: Double
    )

    fun dispatchCommand(
        request: AiDispatchCommandRequest,
        callerRole: Role,
        callerUsername: String = "system"
    ): AiDispatchCommandResponse {
        enforceDispatcherRole(callerRole)
        val sanitizedCommand = sanitizeCommand(request.command)
        val normalizedLocale = normalizeLocale(request.locale)
        val startedAtNanos = System.nanoTime()
        val commandId = "CMD-${UUID.randomUUID().toString().take(8).uppercase()}"

        val trace = mutableListOf<ExecutionTraceStep>()
        val collectedDrafts = mutableListOf<DelayNotificationDraft>()
        val highlightedVehicles = linkedSetOf<String>()
        var highlightedHazardId: String? = null
        var focusLat: Double? = null
        var focusLng: Double? = null
        var focusZoom: Double? = null
        var focusLabel: String? = null

        fun applyToolOutput(output: ToolExecutionOutput) {
            trace += output.step
            collectedDrafts += output.drafts
            highlightedVehicles.addAll(output.mapMutation.highlightedVehicleIds)
            if (output.mapMutation.highlightedHazardId != null) {
                highlightedHazardId = output.mapMutation.highlightedHazardId
            }
            if (output.mapMutation.focusLatitude != null && output.mapMutation.focusLongitude != null) {
                focusLat = output.mapMutation.focusLatitude
                focusLng = output.mapMutation.focusLongitude
                focusZoom = output.mapMutation.focusZoom
                focusLabel = output.mapMutation.focusLabel
            }
        }

        val cleanKey = geminiApiKey.trim()
        var provider = AiDispatchProvider.LOCAL_FALLBACK
        var fallbackReason: String? = null
        var summary: String? = null

        if (cleanKey.isNotEmpty()) {
            val geminiOutcome = runCatching {
                runGeminiAgentLoop(
                    command = sanitizedCommand,
                    locale = normalizedLocale,
                    apiKey = cleanKey,
                    callerRole = callerRole,
                    nextStepIndex = { trace.size + 1 },
                    onToolExecuted = ::applyToolOutput
                )
            }
            geminiOutcome.onSuccess { text ->
                if (trace.isNotEmpty() || text.isNotBlank()) {
                    provider = AiDispatchProvider.GEMINI_FUNCTION_CALLING
                    summary = text.ifBlank { buildSummaryFromTrace(trace, normalizedLocale) }
                } else {
                    fallbackReason = "Gemini returned no actionable tool calls; switched to deterministic local parser."
                }
            }.onFailure { ex ->
                log.warn("Gemini Function Calling unavailable, using deterministic local fallback: {}", ex.message)
                fallbackReason = "Gemini API unavailable (${ex.message?.take(80) ?: "timeout"}); executed via deterministic local parser."
            }
        } else {
            fallbackReason = "GEMINI_API_KEY not configured; executed via deterministic local intent parser."
        }

        if (provider == AiDispatchProvider.LOCAL_FALLBACK && trace.isEmpty()) {
            executeDeterministicFallback(
                command = sanitizedCommand,
                locale = normalizedLocale,
                callerRole = callerRole,
                nextStepIndex = { trace.size + 1 },
                onToolExecuted = ::applyToolOutput
            )
            summary = buildSummaryFromTrace(trace, normalizedLocale)
        }

        val totalDurationMs = ((System.nanoTime() - startedAtNanos) / 1_000_000L).coerceAtLeast(1L)
        val mapMutation = AiMapMutation(
            focusLatitude = focusLat,
            focusLongitude = focusLng,
            focusZoom = focusZoom,
            focusLabel = focusLabel,
            highlightedVehicleIds = highlightedVehicles.toList(),
            highlightedHazardId = highlightedHazardId
        )

        val response = AiDispatchCommandResponse(
            commandId = commandId,
            command = sanitizedCommand,
            locale = normalizedLocale,
            provider = provider,
            fallbackReason = if (provider == AiDispatchProvider.LOCAL_FALLBACK) fallbackReason else null,
            summary = summary ?: buildSummaryFromTrace(trace, normalizedLocale),
            totalDurationMs = totalDurationMs,
            executionTrace = trace.toList(),
            mapMutation = mapMutation,
            delayNotificationDrafts = collectedDrafts.toList(),
            simulatorState = simulatorService.getState(),
            executedAt = Instant.now()
        )

        meterRegistry.counter(
            "flow.ai.dispatch.commands.total",
            "provider", provider.name.lowercase()
        ).increment()

        runCatching {
            auditService.record(
                action = "AI_DISPATCH_COMMAND",
                entityType = "AI_DISPATCHER",
                entityId = commandId,
                details = "[$provider] '$sanitizedCommand' by $callerUsername -> ${trace.size} tool(s): ${trace.joinToString(", ") { it.toolName }}"
            )
        }
        broadcaster.broadcast("AI_DISPATCH_EXECUTED", response)
        return response
    }

    /**
     * Strictly validated, RBAC-checked tool dispatcher.
     * Directly unit-testable for RBAC guards, argument validation, and real backend execution.
     */
    internal fun executeTool(
        toolName: String,
        rawArgs: Map<String, Any?>,
        callerRole: Role,
        stepIndex: Int
    ): ToolExecutionOutput {
        enforceToolRbac(toolName, callerRole)

        val normalizedTool = toolName.trim().lowercase()
        val t0 = System.nanoTime()
        return when (normalizedTool) {
            TOOL_CREATE_HAZARD_ZONE -> runCreateHazardZone(rawArgs, stepIndex, t0)
            TOOL_REROUTE_AFFECTED_TRIPS -> runRerouteAffectedTrips(rawArgs, stepIndex, t0)
            TOOL_PRIORITIZE_COLD_CHAIN -> runPrioritizeColdChain(stepIndex, t0)
            TOOL_FIND_RESCUE_VEHICLE -> runFindRescueVehicle(rawArgs, stepIndex, t0)
            TOOL_DRAFT_DELAY_NOTIFICATIONS -> runDraftDelayNotifications(rawArgs, stepIndex, t0)
            TOOL_QUERY_FLEET_SUMMARY -> runQueryFleetSummary(rawArgs, stepIndex, t0)
            else -> throw IllegalArgumentException("Unsupported AI dispatcher tool: '$toolName'")
        }
    }

    private fun enforceDispatcherRole(role: Role) {
        if (role != Role.ADMIN && role != Role.DISPATCHER) {
            throw AccessDeniedException("Role $role is not permitted to invoke AI Dispatcher commands")
        }
    }

    private fun enforceToolRbac(toolName: String, role: Role) {
        val allowed = TOOL_RBAC_MATRIX[toolName.trim().lowercase()]
            ?: throw IllegalArgumentException("Unknown AI dispatcher tool: '$toolName'")
        if (role !in allowed) {
            throw AccessDeniedException("Role $role is not authorized to invoke tool '$toolName'")
        }
    }

    private fun runCreateHazardZone(
        rawArgs: Map<String, Any?>,
        stepIndex: Int,
        startedNanos: Long
    ): ToolExecutionOutput {
        val lat = extractDouble(rawArgs, "lat", "latitude")
            ?: throw IllegalArgumentException("create_hazard_zone requires numeric 'lat'")
        val lng = extractDouble(rawArgs, "lng", "longitude")
            ?: throw IllegalArgumentException("create_hazard_zone requires numeric 'lng'")
        require(lat in -90.0..90.0) { "Latitude $lat out of valid range [-90, 90]" }
        require(lng in -180.0..180.0) { "Longitude $lng out of valid range [-180, 180]" }

        val radiusMeters = (extractDouble(rawArgs, "radiusMeters", "radius_meters") ?: 8_000.0)
            .coerceIn(500.0, 50_000.0)
        val rawLabel = extractString(rawArgs, "label")?.takeIf { it.isNotBlank() }
            ?: "Operational Hazard Zone"
        val label = sanitizeText(rawLabel, 120)
        val hazardType = if (label.lowercase().contains("roadblock") || label.lowercase().contains("macet") || label.lowercase().contains("longsor")) {
            HazardType.ROADBLOCK
        } else {
            HazardType.FLOOD
        }

        val hazard = simulatorService.registerHazardZone(
            HazardRequest(
                label = label,
                type = hazardType,
                latitude = lat,
                longitude = lng,
                radiusMeters = radiusMeters
            )
        )
        val durationMs = elapsedMs(startedNanos)
        val sanitizedArgs = mapOf(
            "lat" to lat,
            "lng" to lng,
            "radiusMeters" to radiusMeters.toInt(),
            "label" to label
        )
        val outcome = "Created ${hazard.type} zone '${hazard.label}' (${hazard.id}, ${(radiusMeters / 1000.0).format1()} km radius); detected ${hazard.affectedVehicleIds.size} intersecting vehicle(s)."
        val payload = mapOf(
            "hazardId" to hazard.id,
            "label" to hazard.label,
            "type" to hazard.type.name,
            "centerLat" to hazard.centerLat,
            "centerLng" to hazard.centerLng,
            "radiusMeters" to hazard.radiusMeters,
            "intersectingVehicleIds" to hazard.affectedVehicleIds
        )

        return ToolExecutionOutput(
            step = ExecutionTraceStep(
                stepIndex = stepIndex,
                toolName = TOOL_CREATE_HAZARD_ZONE,
                category = "SPATIAL / HAZARD",
                arguments = sanitizedArgs,
                durationMs = durationMs,
                outcomeSummary = outcome,
                resultData = payload
            ),
            payload = payload,
            mapMutation = AiMapMutation(
                focusLatitude = hazard.centerLat,
                focusLongitude = hazard.centerLng,
                focusZoom = 10.2,
                focusLabel = hazard.label,
                highlightedVehicleIds = hazard.affectedVehicleIds,
                highlightedHazardId = hazard.id
            )
        )
    }

    private fun runRerouteAffectedTrips(
        rawArgs: Map<String, Any?>,
        stepIndex: Int,
        startedNanos: Long
    ): ToolExecutionOutput {
        val requestedId = extractString(rawArgs, "hazardId", "hazard_id")
        val resolvedId = if (requestedId.isNullOrBlank() || requestedId.equals("latest", ignoreCase = true)) {
            simulatorService.getLatestHazard()?.id
                ?: throw NoSuchElementException("No active hazard zone found to reroute around")
        } else {
            requestedId.trim().uppercase()
        }

        val event = simulatorService.rerouteTripsForHazard(resolvedId)
        val durationMs = elapsedMs(startedNanos)
        val sanitizedArgs = mapOf("hazardId" to resolvedId)
        val reroutedIds = event.reroutedTrips.map { it.vehicleId }
        val outcome = if (event.affectedCount > 0) {
            "Rerouted ${event.affectedCount} active trip(s) around '${event.hazard.label}' via detour solver (${reroutedIds.take(4).joinToString(", ")}${if (reroutedIds.size > 4) "…" else ""})."
        } else {
            "Verified corridor around '${event.hazard.label}': 0 active trips currently intersect the hazard polygon."
        }

        val payload = mapOf(
            "hazardId" to event.hazard.id,
            "hazardLabel" to event.hazard.label,
            "affectedCount" to event.affectedCount,
            "reroutedVehicleIds" to reroutedIds,
            "reroutedTrips" to event.reroutedTrips.take(8).map {
                mapOf(
                    "vehicleId" to it.vehicleId,
                    "tripCode" to it.tripCode,
                    "previousEtaMinutes" to it.previousEtaMinutes,
                    "newEtaMinutes" to it.newEtaMinutes,
                    "detourDistanceKm" to it.detourDistanceKm,
                    "routingSource" to it.routingSource
                )
            }
        )

        return ToolExecutionOutput(
            step = ExecutionTraceStep(
                stepIndex = stepIndex,
                toolName = TOOL_REROUTE_AFFECTED_TRIPS,
                category = "ROUTING / OSRM",
                arguments = sanitizedArgs,
                durationMs = durationMs,
                outcomeSummary = outcome,
                resultData = payload
            ),
            payload = payload,
            mapMutation = AiMapMutation(
                focusLatitude = event.hazard.centerLat,
                focusLongitude = event.hazard.centerLng,
                focusZoom = 10.0,
                focusLabel = "Detour: ${event.hazard.label}",
                highlightedVehicleIds = reroutedIds,
                highlightedHazardId = event.hazard.id
            )
        )
    }

    private fun runPrioritizeColdChain(
        stepIndex: Int,
        startedNanos: Long
    ): ToolExecutionOutput {
        val result = simulatorService.prioritizeColdChainFleet()
        val thermalAlerts = coldChainAnomalyService.listRecentAlerts(10)
            .filter { !it.acknowledged }
        val durationMs = elapsedMs(startedNanos)

        val highlightedIds = result.vehicles.map { it.vehicleId }
        val focusVehicle = result.vehicles.firstOrNull { it.thermalRisk } ?: result.vehicles.firstOrNull()
        val outcome = "Prioritized ${result.prioritizedCount} active cold-chain truck(s) with express speed corridor (+12% speed, ~15% ETA reduction); ${result.thermalRiskCount} unit(s) with active thermal excursion."

        val payload = mapOf(
            "prioritizedCount" to result.prioritizedCount,
            "thermalRiskCount" to result.thermalRiskCount,
            "openColdChainAlerts" to thermalAlerts.size,
            "vehicles" to result.vehicles.take(8).map {
                mapOf(
                    "vehicleId" to it.vehicleId,
                    "vehiclePlate" to it.vehiclePlate,
                    "cargoTempCelsius" to it.cargoTempCelsius,
                    "previousEtaMinutes" to it.previousEtaMinutes,
                    "newEtaMinutes" to it.newEtaMinutes,
                    "thermalRisk" to it.thermalRisk
                )
            }
        )

        return ToolExecutionOutput(
            step = ExecutionTraceStep(
                stepIndex = stepIndex,
                toolName = TOOL_PRIORITIZE_COLD_CHAIN,
                category = "COLD-CHAIN",
                arguments = emptyMap(),
                durationMs = durationMs,
                outcomeSummary = outcome,
                resultData = payload
            ),
            payload = payload,
            mapMutation = AiMapMutation(
                focusLatitude = focusVehicle?.latitude,
                focusLongitude = focusVehicle?.longitude,
                focusZoom = if (focusVehicle != null) 9.8 else null,
                focusLabel = focusVehicle?.let { "Cold-Chain Priority: ${it.vehiclePlate}" },
                highlightedVehicleIds = highlightedIds
            )
        )
    }

    private fun runFindRescueVehicle(
        rawArgs: Map<String, Any?>,
        stepIndex: Int,
        startedNanos: Long
    ): ToolExecutionOutput {
        val tripId = extractString(rawArgs, "tripId", "trip_id", "vehicleId")
            ?.takeIf { it.isNotBlank() }
            ?: "auto"

        val candidate = simulatorService.findRescueCandidate(tripId)
        val durationMs = elapsedMs(startedNanos)
        val sanitizedArgs = mapOf("tripId" to tripId)
        val outcome = "Matched standby ${candidate.rescueVehicleId} (${candidate.rescueVehiclePlate}, ${candidate.rescueCapacityKg} kg ${candidate.rescueCargoType}) at ${candidate.rescueHub} — ${candidate.distanceKm} km away (ETA ~${candidate.estimatedArrivalMinutes} min) for ${candidate.targetVehicleId}."

        val payload = mapOf(
            "targetVehicleId" to candidate.targetVehicleId,
            "targetTripCode" to candidate.targetTripCode,
            "targetVehiclePlate" to candidate.targetVehiclePlate,
            "rescueVehicleId" to candidate.rescueVehicleId,
            "rescueVehiclePlate" to candidate.rescueVehiclePlate,
            "rescueHub" to candidate.rescueHub,
            "rescueCapacityKg" to candidate.rescueCapacityKg,
            "cargoType" to candidate.cargoType.name,
            "distanceKm" to candidate.distanceKm,
            "estimatedArrivalMinutes" to candidate.estimatedArrivalMinutes,
            "alternativeCount" to candidate.alternativeCount
        )

        return ToolExecutionOutput(
            step = ExecutionTraceStep(
                stepIndex = stepIndex,
                toolName = TOOL_FIND_RESCUE_VEHICLE,
                category = "RESCUE / OPTIMIZER",
                arguments = sanitizedArgs,
                durationMs = durationMs,
                outcomeSummary = outcome,
                resultData = payload
            ),
            payload = payload,
            mapMutation = AiMapMutation(
                focusLatitude = candidate.targetLat,
                focusLongitude = candidate.targetLng,
                focusZoom = 10.8,
                focusLabel = "Rescue: ${candidate.rescueVehicleId} → ${candidate.targetVehicleId}",
                highlightedVehicleIds = listOf(candidate.targetVehicleId, candidate.rescueVehicleId)
            )
        )
    }

    private fun runDraftDelayNotifications(
        rawArgs: Map<String, Any?>,
        stepIndex: Int,
        startedNanos: Long
    ): ToolExecutionOutput {
        val minDelay = (extractInt(rawArgs, "minDelayMinutes", "min_delay_minutes") ?: 10)
            .coerceIn(1, 480)

        val state = simulatorService.getState()
        val delayedSimVehicles = state.vehicles
            .filter { v ->
                v.status == SimVehicleStatus.REROUTED ||
                    v.status == SimVehicleStatus.BROKEN_DOWN ||
                    v.status == SimVehicleStatus.STALE ||
                    (v.status == SimVehicleStatus.ACTIVE && v.etaMinutes >= minDelay * 3)
            }
            .sortedByDescending {
                when (it.status) {
                    SimVehicleStatus.BROKEN_DOWN -> 3
                    SimVehicleStatus.REROUTED -> 2
                    SimVehicleStatus.STALE -> 1
                    else -> 0
                }
            }
            .take(6)

        val drafts = delayedSimVehicles.map { v ->
            val estDelay = when (v.status) {
                SimVehicleStatus.BROKEN_DOWN -> (minDelay + 25).coerceAtLeast(30)
                SimVehicleStatus.REROUTED -> (minDelay + 12).coerceAtLeast(15)
                SimVehicleStatus.STALE -> (minDelay + 8).coerceAtLeast(12)
                else -> minDelay
            }
            val reasonText = when (v.status) {
                SimVehicleStatus.BROKEN_DOWN -> "unscheduled mechanical inspection with autonomous rescue handoff in progress"
                SimVehicleStatus.REROUTED -> "proactive hazard detour along ${v.corridor}"
                SimVehicleStatus.STALE -> "temporary cellular deadzone telemetry recovery"
                else -> "corridor traffic congestion"
            }
            DelayNotificationDraft(
                tripCode = v.tripCode,
                vehicleId = v.id,
                vehiclePlate = v.vehiclePlate,
                destination = v.destination,
                status = v.status.name,
                estimatedDelayMinutes = estDelay,
                channel = "WHATSAPP / EMAIL",
                message = "Shipment ${v.tripCode} to ${v.destination} is estimated to arrive ~${estDelay} min later than scheduled due to $reasonText. Updated ETA: ${v.etaMinutes} min. Track live via your FLOW customer tracking link."
            )
        }

        val durationMs = elapsedMs(startedNanos)
        val sanitizedArgs = mapOf("minDelayMinutes" to minDelay)
        val outcome = if (drafts.isNotEmpty()) {
            "Drafted ${drafts.size} customer-safe delay notification(s) (threshold ≥ ${minDelay}m, zero driver PII included)."
        } else {
            "All monitored shipments are within the ${minDelay}-minute SLA window; 0 delay notifications required."
        }

        val payload = mapOf(
            "minDelayMinutes" to minDelay,
            "draftCount" to drafts.size,
            "affectedTripCodes" to drafts.map { it.tripCode }
        )

        val focusVehicle = delayedSimVehicles.firstOrNull()
        return ToolExecutionOutput(
            step = ExecutionTraceStep(
                stepIndex = stepIndex,
                toolName = TOOL_DRAFT_DELAY_NOTIFICATIONS,
                category = "COMMS / SLA",
                arguments = sanitizedArgs,
                durationMs = durationMs,
                outcomeSummary = outcome,
                resultData = payload
            ),
            payload = payload,
            mapMutation = AiMapMutation(
                focusLatitude = focusVehicle?.latitude,
                focusLongitude = focusVehicle?.longitude,
                focusZoom = if (focusVehicle != null) 9.8 else null,
                focusLabel = focusVehicle?.let { "SLA Delay Alert (${drafts.size} trips)" },
                highlightedVehicleIds = delayedSimVehicles.map { it.id }
            ),
            drafts = drafts
        )
    }

    private fun runQueryFleetSummary(
        rawArgs: Map<String, Any?>,
        stepIndex: Int,
        startedNanos: Long
    ): ToolExecutionOutput {
        val rawFilter = extractString(rawArgs, "filter")?.takeIf { it.isNotBlank() } ?: "ALL"
        val filter = sanitizeText(rawFilter, 60)
        val filterLower = filter.lowercase()

        val state = simulatorService.getState()
        val alerts = coldChainAnomalyService.listRecentAlerts(20)
        val dbTrips = runCatching { tripRepository.findAllByOrderByIdDesc() }.getOrDefault(emptyList())
        val dbVehicles = runCatching { vehicleRepository.findAll() }.getOrDefault(emptyList())

        val matchingVehicles = state.vehicles.filter { v ->
            when (filterLower) {
                "all", "summary", "armada", "fleet" -> v.status != SimVehicleStatus.IDLE
                "active" -> v.status == SimVehicleStatus.ACTIVE
                "cold_chain", "cold-chain", "cold", "dingin", "reefer" ->
                    v.cargoType == CargoType.COLD_CHAIN && v.status != SimVehicleStatus.IDLE
                "rerouted", "detour", "alihkan" -> v.status == SimVehicleStatus.REROUTED
                "broken_down", "breakdown", "mogok" -> v.status == SimVehicleStatus.BROKEN_DOWN
                "stale", "deadzone" -> v.status == SimVehicleStatus.STALE
                "idle", "standby" -> v.status == SimVehicleStatus.IDLE
                else -> v.corridor.lowercase().contains(filterLower) ||
                    v.origin.lowercase().contains(filterLower) ||
                    v.destination.lowercase().contains(filterLower) ||
                    v.vehiclePlate.lowercase().contains(filterLower)
            }
        }

        val durationMs = elapsedMs(startedNanos)
        val sanitizedArgs = mapOf("filter" to filter)
        val dbActiveTrips = dbTrips.count { it.status == TripStatus.IN_PROGRESS }
        val dbAvailableVehicles = dbVehicles.count { it.status == VehicleStatus.AVAILABLE }
        val openAlerts = alerts.count { !it.acknowledged }

        val outcome = "Fleet summary (filter='$filter'): ${matchingVehicles.size} matching twin vehicle(s), ${state.stats.coldChainVehicles} cold-chain, ${state.stats.reroutedVehicles} rerouted, ${state.hazards.size} active hazard(s), $openAlerts open IoT alert(s), $dbActiveTrips live DB trip(s)."

        val payload = mapOf(
            "filter" to filter,
            "simulatorRunning" to state.running,
            "matchingVehicleCount" to matchingVehicles.size,
            "activeVehicles" to state.stats.activeVehicles,
            "coldChainVehicles" to state.stats.coldChainVehicles,
            "reroutedVehicles" to state.stats.reroutedVehicles,
            "brokenDownVehicles" to state.stats.brokenDownVehicles,
            "activeHazardsCount" to state.hazards.size,
            "openColdChainAlerts" to openAlerts,
            "dbActiveTrips" to dbActiveTrips,
            "dbAvailableVehicles" to dbAvailableVehicles,
            "sampleVehicles" to matchingVehicles.take(6).map {
                mapOf(
                    "vehicleId" to it.id,
                    "vehiclePlate" to it.vehiclePlate,
                    "corridor" to it.corridor,
                    "status" to it.status.name,
                    "cargoType" to it.cargoType.name,
                    "etaMinutes" to it.etaMinutes
                )
            }
        )

        val focusTarget = if (filterLower !in setOf("all", "summary", "armada", "fleet")) {
            matchingVehicles.firstOrNull()
        } else {
            null
        }

        return ToolExecutionOutput(
            step = ExecutionTraceStep(
                stepIndex = stepIndex,
                toolName = TOOL_QUERY_FLEET_SUMMARY,
                category = "FLEET QUERY",
                arguments = sanitizedArgs,
                durationMs = durationMs,
                outcomeSummary = outcome,
                resultData = payload
            ),
            payload = payload,
            mapMutation = AiMapMutation(
                focusLatitude = focusTarget?.latitude,
                focusLongitude = focusTarget?.longitude,
                focusZoom = if (focusTarget != null) 9.8 else null,
                focusLabel = focusTarget?.let { "Filtered Fleet: $filter" },
                highlightedVehicleIds = if (filterLower !in setOf("all", "summary", "armada", "fleet")) {
                    matchingVehicles.map { it.id }
                } else {
                    emptyList()
                }
            )
        )
    }

    /**
     * Multi-turn Gemini Function Calling loop (bounded to MAX_GEMINI_TURNS).
     */
    internal fun runGeminiAgentLoop(
        command: String,
        locale: String,
        apiKey: String,
        callerRole: Role,
        nextStepIndex: () -> Int,
        onToolExecuted: (ToolExecutionOutput) -> Unit
    ): String {
        val contents = mutableListOf<Map<String, Any>>(
            mapOf(
                "role" to "user",
                "parts" to listOf(mapOf("text" to command))
            )
        )

        val systemInstruction = mapOf(
            "parts" to listOf(
                mapOf(
                    "text" to """
                        You are FLOW Autonomous AI Dispatcher for an Indonesian fleet & spatial operations platform (Jakarta, Cikampek, Cikarang, Bandung, Cirebon, Semarang, Surabaya corridors).
                        Use the provided function tools to execute real operational actions. Never fabricate tool results.
                        When a hazard (flood/roadblock) is reported, call create_hazard_zone first, then call reroute_affected_trips using the returned hazardId.
                        Respond concisely in ${if (locale.startsWith("id")) "Bahasa Indonesia or crisp bilingual operational style" else "concise operational English"} after tools finish.
                    """.trimIndent()
                )
            )
        )

        val toolsDecl = listOf(mapOf("functionDeclarations" to geminiFunctionDeclarations()))
        var lastText = ""

        for (turn in 0 until MAX_GEMINI_TURNS) {
            val requestBody = mapOf(
                "systemInstruction" to systemInstruction,
                "contents" to contents,
                "tools" to toolsDecl,
                "generationConfig" to mapOf(
                    "temperature" to 0.1,
                    "maxOutputTokens" to 512
                )
            )

            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/${geminiModel.trim()}:generateContent"
            val httpRequest = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(requestBody)))
                .build()

            val httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString())
            if (httpResponse.statusCode() !in 200..299) {
                throw IllegalStateException("Gemini HTTP ${httpResponse.statusCode()}")
            }

            val root = objectMapper.readTree(httpResponse.body())
            val candidateContent = root.path("candidates").path(0).path("content")
            val parts = candidateContent.path("parts")
            if (!parts.isArray || parts.isEmpty) break

            val functionCalls = mutableListOf<Pair<String, Map<String, Any?>>>()
            val textSnippets = mutableListOf<String>()

            parts.forEach { part ->
                val fc = part.path("functionCall")
                if (!fc.isMissingNode && !fc.isNull) {
                    val fnName = fc.path("name").asText("").trim()
                    val argsNode = fc.path("args")
                    val argsMap = jsonNodeToMap(argsNode)
                    if (fnName.isNotEmpty()) {
                        functionCalls += fnName to argsMap
                    }
                }
                val text = part.path("text").asText("").trim()
                if (text.isNotEmpty()) {
                    textSnippets += text
                }
            }

            if (textSnippets.isNotEmpty()) {
                lastText = textSnippets.joinToString(" ")
            }

            if (functionCalls.isEmpty()) {
                return lastText
            }

            // Append model turn and execute requested function calls
            contents += mapOf(
                "role" to "model",
                "parts" to functionCalls.map { (name, args) ->
                    mapOf("functionCall" to mapOf("name" to name, "args" to args))
                }
            )

            val responseParts = mutableListOf<Map<String, Any>>()
            for ((fnName, args) in functionCalls) {
                val output = executeTool(
                    toolName = fnName,
                    rawArgs = args,
                    callerRole = callerRole,
                    stepIndex = nextStepIndex()
                )
                onToolExecuted(output)
                responseParts += mapOf(
                    "functionResponse" to mapOf(
                        "name" to fnName,
                        "response" to output.payload
                    )
                )
            }

            contents += mapOf(
                "role" to "user",
                "parts" to responseParts
            )
        }

        return lastText
    }

    /**
     * Intelligent deterministic local intent-parser fallback supporting both Indonesian
     * and English operational commands, including multi-step tool chaining.
     */
    internal fun executeDeterministicFallback(
        command: String,
        locale: String,
        callerRole: Role,
        nextStepIndex: () -> Int,
        onToolExecuted: (ToolExecutionOutput) -> Unit
    ) {
        val lower = command.lowercase()
        var matchedAny = false
        var createdHazardId: String? = null

        val mentionsHazard = containsAny(
            lower,
            "banjir", "flood", "longsor", "landslide", "macet total", "roadblock", "blokade", "hazard", "zona bahaya", "tutup jalan"
        )
        val mentionsReroute = containsAny(
            lower,
            "alihkan", "reroute", "detour", "putar balik", "rute alternatif", "hindari", "divert"
        )
        val mentionsColdChain = containsAny(
            lower,
            "cold chain", "cold-chain", "coldchain", "armada dingin", "truk dingin", "pendingin", "reefer", "suhu", "thermal", "pharma", "vaksin"
        )
        val mentionsPrioritize = containsAny(
            lower,
            "prioritas", "prioritaskan", "prioritize", "priority", "utamakan", "percepat", "express"
        )
        val mentionsRescue = containsAny(
            lower,
            "rescue", "penyelamat", "bantuan", "pengganti", "mogok", "breakdown", "rusak", "evakuasi"
        )
        val mentionsDelayNotif = containsAny(
            lower,
            "notifikasi", "notification", "notify", "keterlambatan", "terlambat", "delay", "draft", "pesan pelanggan", "informasikan"
        )
        val mentionsSummary = containsAny(
            lower,
            "status", "ringkasan", "summary", "cek", "check", "laporan", "report", "berapa", "daftar", "list", "armada", "fleet"
        )

        // 1. Hazard creation (+ automatic reroute)
        if (mentionsHazard || mentionsReroute) {
            val preset = resolveLocationPreset(lower)
            val radiusMeters = extractRadiusMeters(lower) ?: preset.defaultRadiusMeters

            if (mentionsHazard || simulatorService.getLatestHazard() == null) {
                val hazardLabel = buildHazardLabel(lower, preset.label)
                val out = executeTool(
                    toolName = TOOL_CREATE_HAZARD_ZONE,
                    rawArgs = mapOf(
                        "lat" to preset.lat,
                        "lng" to preset.lng,
                        "radiusMeters" to radiusMeters,
                        "label" to hazardLabel
                    ),
                    callerRole = callerRole,
                    stepIndex = nextStepIndex()
                )
                createdHazardId = out.payload["hazardId"] as? String
                onToolExecuted(out)
                matchedAny = true
            }

            val targetHazardId = createdHazardId ?: simulatorService.getLatestHazard()?.id
            if (targetHazardId != null) {
                val rerouteOut = executeTool(
                    toolName = TOOL_REROUTE_AFFECTED_TRIPS,
                    rawArgs = mapOf("hazardId" to targetHazardId),
                    callerRole = callerRole,
                    stepIndex = nextStepIndex()
                )
                onToolExecuted(rerouteOut)
                matchedAny = true
            }
        }

        // 2. Cold-chain prioritization
        if (mentionsColdChain && (mentionsPrioritize || !mentionsSummary)) {
            val out = executeTool(
                toolName = TOOL_PRIORITIZE_COLD_CHAIN,
                rawArgs = emptyMap(),
                callerRole = callerRole,
                stepIndex = nextStepIndex()
            )
            onToolExecuted(out)
            matchedAny = true
        }

        // 3. Rescue vehicle lookup
        if (mentionsRescue) {
            val extractedRef = extractTripOrVehicleRef(command) ?: "auto"
            val out = executeTool(
                toolName = TOOL_FIND_RESCUE_VEHICLE,
                rawArgs = mapOf("tripId" to extractedRef),
                callerRole = callerRole,
                stepIndex = nextStepIndex()
            )
            onToolExecuted(out)
            matchedAny = true
        }

        // 4. Draft customer delay notifications
        if (mentionsDelayNotif) {
            val minutes = extractMinutes(lower) ?: 10
            val out = executeTool(
                toolName = TOOL_DRAFT_DELAY_NOTIFICATIONS,
                rawArgs = mapOf("minDelayMinutes" to minutes),
                callerRole = callerRole,
                stepIndex = nextStepIndex()
            )
            onToolExecuted(out)
            matchedAny = true
        }

        // 5. Fleet summary query (also serves as safe default when no specific mutation verb matched)
        if (mentionsSummary || !matchedAny) {
            val filter = resolveSummaryFilter(lower)
            val out = executeTool(
                toolName = TOOL_QUERY_FLEET_SUMMARY,
                rawArgs = mapOf("filter" to filter),
                callerRole = callerRole,
                stepIndex = nextStepIndex()
            )
            onToolExecuted(out)
        }
    }

    private fun buildSummaryFromTrace(trace: List<ExecutionTraceStep>, locale: String): String {
        if (trace.isEmpty()) {
            return if (locale.startsWith("id")) {
                "Tidak ada aksi operasional yang dieksekusi."
            } else {
                "No operational actions were executed."
            }
        }
        return trace.joinToString(" ") { it.outcomeSummary }
    }

    private fun resolveLocationPreset(lower: String): LocationPreset {
        return LOCATION_PRESETS.firstOrNull { preset ->
            preset.keywords.any { kw -> lower.contains(kw) }
        } ?: LOCATION_PRESETS.first() // Default to Cikampek / Tol Cipularang strategic junction
    }

    private fun buildHazardLabel(lower: String, locationLabel: String): String {
        return when {
            lower.contains("banjir") || lower.contains("flood") -> "Flood Zone — $locationLabel"
            lower.contains("longsor") || lower.contains("landslide") -> "Landslide Roadblock — $locationLabel"
            lower.contains("macet") || lower.contains("roadblock") || lower.contains("blokade") -> "Roadblock — $locationLabel"
            else -> "Operational Corridor Detour — $locationLabel"
        }
    }

    private fun resolveSummaryFilter(lower: String): String = when {
        containsAny(lower, "cold chain", "cold-chain", "dingin", "reefer", "thermal", "suhu") -> "COLD_CHAIN"
        containsAny(lower, "reroute", "alihkan", "detour") -> "REROUTED"
        containsAny(lower, "mogok", "breakdown", "broken") -> "BROKEN_DOWN"
        containsAny(lower, "stale", "deadzone", "offline") -> "STALE"
        lower.contains("bandung") -> "Bandung"
        lower.contains("jakarta") -> "Jakarta"
        lower.contains("semarang") -> "Semarang"
        lower.contains("surabaya") -> "Surabaya"
        lower.contains("cikampek") -> "Cipularang"
        else -> "ALL"
    }

    private fun extractTripOrVehicleRef(command: String): String? {
        val regex = Regex("""\b(SIM-TRP-\d{1,4}|SIM-\d{1,3}|RSC-\d{1,3}|TRP-[A-Z0-9-]+)\b""", RegexOption.IGNORE_CASE)
        return regex.find(command)?.value?.uppercase()
    }

    private fun extractMinutes(lower: String): Int? {
        val regex = Regex("""(\d{1,3})\s*(?:menit|mnt|min|minutes|m)\b""")
        return regex.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractRadiusMeters(lower: String): Double? {
        val kmMatch = Regex("""(\d{1,2}(?:\.\d+)?)\s*km\b""").find(lower)
        if (kmMatch != null) {
            return kmMatch.groupValues[1].toDoubleOrNull()?.times(1000.0)
        }
        val mMatch = Regex("""(\d{3,5})\s*(?:m|meter|meters)\b""").find(lower)
        if (mMatch != null) {
            return mMatch.groupValues[1].toDoubleOrNull()
        }
        return null
    }

    private fun sanitizeCommand(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\p{Cntrl}&&[^\r\n\t]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(500)
        require(cleaned.isNotEmpty()) { "Command must not be blank" }
        return cleaned
    }

    private fun sanitizeText(raw: String, maxLen: Int): String =
        raw.replace(Regex("[\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxLen)

    private fun normalizeLocale(locale: String?): String {
        val cleaned = locale?.trim()?.takeIf { it.isNotEmpty() } ?: "id-ID"
        return if (cleaned.lowercase().startsWith("en")) "en-US" else "id-ID"
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }

    private fun extractDouble(map: Map<String, Any?>, vararg keys: String): Double? {
        for (k in keys) {
            val v = map[k] ?: continue
            when (v) {
                is Number -> return v.toDouble()
                is String -> v.trim().toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun extractInt(map: Map<String, Any?>, vararg keys: String): Int? {
        for (k in keys) {
            val v = map[k] ?: continue
            when (v) {
                is Number -> return v.toInt()
                is String -> v.trim().toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun extractString(map: Map<String, Any?>, vararg keys: String): String? {
        for (k in keys) {
            val v = map[k] ?: continue
            val s = v.toString().trim()
            if (s.isNotEmpty()) return s
        }
        return null
    }

    private fun jsonNodeToMap(node: JsonNode): Map<String, Any?> {
        if (!node.isObject) return emptyMap()
        val result = linkedMapOf<String, Any?>()
        node.properties().forEach { (k, v) ->
            result[k] = when {
                v.isNull -> null
                v.isInt -> v.asInt()
                v.isLong -> v.asLong()
                v.isFloatingPointNumber -> v.asDouble()
                v.isBoolean -> v.asBoolean()
                else -> v.asText()
            }
        }
        return result
    }

    private fun elapsedMs(startedNanos: Long): Long =
        ((System.nanoTime() - startedNanos) / 1_000_000L).coerceAtLeast(1L)

    private fun Double.format1(): String = String.format("%.1f", this)

    private fun geminiFunctionDeclarations(): List<Map<String, Any>> = listOf(
        mapOf(
            "name" to TOOL_CREATE_HAZARD_ZONE,
            "description" to "Create a flood or roadblock hazard zone on the live 3D operations map and identify intersecting vehicles.",
            "parameters" to mapOf(
                "type" to "OBJECT",
                "properties" to mapOf(
                    "lat" to mapOf("type" to "NUMBER", "description" to "Center latitude (-90 to 90)"),
                    "lng" to mapOf("type" to "NUMBER", "description" to "Center longitude (-180 to 180)"),
                    "radiusMeters" to mapOf("type" to "NUMBER", "description" to "Radius in meters (500 to 50000)"),
                    "label" to mapOf("type" to "STRING", "description" to "Short human-readable hazard label")
                ),
                "required" to listOf("lat", "lng", "radiusMeters", "label")
            )
        ),
        mapOf(
            "name" to TOOL_REROUTE_AFFECTED_TRIPS,
            "description" to "Compute detour routes via OSRM/fallback for all active vehicles intersecting the given hazardId.",
            "parameters" to mapOf(
                "type" to "OBJECT",
                "properties" to mapOf(
                    "hazardId" to mapOf("type" to "STRING", "description" to "Hazard ID returned by create_hazard_zone")
                ),
                "required" to listOf("hazardId")
            )
        ),
        mapOf(
            "name" to TOOL_PRIORITIZE_COLD_CHAIN,
            "description" to "Prioritize all active COLD_CHAIN refrigerated vehicles, tightening ETAs and surfacing thermal excursion risks.",
            "parameters" to mapOf(
                "type" to "OBJECT",
                "properties" to emptyMap<String, Any>()
            )
        ),
        mapOf(
            "name" to TOOL_FIND_RESCUE_VEHICLE,
            "description" to "Find the nearest standby rescue vehicle with sufficient capacity and matching cargo type for a trip or vehicle.",
            "parameters" to mapOf(
                "type" to "OBJECT",
                "properties" to mapOf(
                    "tripId" to mapOf("type" to "STRING", "description" to "Vehicle ID (e.g. SIM-01) or trip code (e.g. SIM-TRP-001) or 'auto'")
                ),
                "required" to listOf("tripId")
            )
        ),
        mapOf(
            "name" to TOOL_DRAFT_DELAY_NOTIFICATIONS,
            "description" to "Draft customer-safe SLA delay notifications for delayed, rerouted, or broken-down trips without exposing driver PII.",
            "parameters" to mapOf(
                "type" to "OBJECT",
                "properties" to mapOf(
                    "minDelayMinutes" to mapOf("type" to "INTEGER", "description" to "Minimum delay threshold in minutes (1-480)")
                ),
                "required" to listOf("minDelayMinutes")
            )
        ),
        mapOf(
            "name" to TOOL_QUERY_FLEET_SUMMARY,
            "description" to "Query live fleet status summary across Digital Twin vehicles, IoT alerts, hazards, and database trips.",
            "parameters" to mapOf(
                "type" to "OBJECT",
                "properties" to mapOf(
                    "filter" to mapOf("type" to "STRING", "description" to "Filter such as ALL, ACTIVE, COLD_CHAIN, REROUTED, BROKEN_DOWN, Bandung, Jakarta, Semarang, Surabaya")
                ),
                "required" to listOf("filter")
            )
        )
    )

    companion object {
        const val TOOL_CREATE_HAZARD_ZONE = "create_hazard_zone"
        const val TOOL_REROUTE_AFFECTED_TRIPS = "reroute_affected_trips"
        const val TOOL_PRIORITIZE_COLD_CHAIN = "prioritize_cold_chain_fleet"
        const val TOOL_FIND_RESCUE_VEHICLE = "find_rescue_vehicle"
        const val TOOL_DRAFT_DELAY_NOTIFICATIONS = "draft_delay_notifications"
        const val TOOL_QUERY_FLEET_SUMMARY = "query_fleet_summary"

        private const val MAX_GEMINI_TURNS = 4

        private val OPS_DISPATCH_ROLES = setOf(Role.ADMIN, Role.DISPATCHER)

        val TOOL_RBAC_MATRIX: Map<String, Set<Role>> = mapOf(
            TOOL_CREATE_HAZARD_ZONE to OPS_DISPATCH_ROLES,
            TOOL_REROUTE_AFFECTED_TRIPS to OPS_DISPATCH_ROLES,
            TOOL_PRIORITIZE_COLD_CHAIN to OPS_DISPATCH_ROLES,
            TOOL_FIND_RESCUE_VEHICLE to OPS_DISPATCH_ROLES,
            TOOL_DRAFT_DELAY_NOTIFICATIONS to OPS_DISPATCH_ROLES,
            TOOL_QUERY_FLEET_SUMMARY to OPS_DISPATCH_ROLES
        )

        private val LOCATION_PRESETS = listOf(
            LocationPreset(
                keywords = listOf("cikampek", "cipali", "karawang", "purwakarta"),
                label = "Tol Cikampek KM 57",
                lat = -6.4025,
                lng = 107.4430,
                defaultRadiusMeters = 12_000.0
            ),
            LocationPreset(
                keywords = listOf("cikarang", "bekasi", "jababeka"),
                label = "Cikarang Industrial Corridor",
                lat = -6.2940,
                lng = 107.1480,
                defaultRadiusMeters = 10_000.0
            ),
            LocationPreset(
                keywords = listOf("bandung", "cipularang", "padalarang", "purbaleunyi", "gedebage"),
                label = "Tol Cipularang – Bandung",
                lat = -6.8450,
                lng = 107.4920,
                defaultRadiusMeters = 12_000.0
            ),
            LocationPreset(
                keywords = listOf("jakarta", "priok", "cakung", "marunda"),
                label = "Jakarta Tanjung Priok Access",
                lat = -6.1865,
                lng = 106.9420,
                defaultRadiusMeters = 9_000.0
            ),
            LocationPreset(
                keywords = listOf("cirebon", "pantura", "palimanan"),
                label = "Cirebon Pantura Corridor",
                lat = -6.7320,
                lng = 108.5523,
                defaultRadiusMeters = 12_000.0
            ),
            LocationPreset(
                keywords = listOf("semarang", "kaligawe", "tanjung emas"),
                label = "Semarang Kaligawe Coastal Road",
                lat = -6.9667,
                lng = 110.4167,
                defaultRadiusMeters = 11_000.0
            ),
            LocationPreset(
                keywords = listOf("surabaya", "sidoarjo", "tanjung perak", "rungkut"),
                label = "Surabaya Tanjung Perak Corridor",
                lat = -7.2100,
                lng = 112.7280,
                defaultRadiusMeters = 11_000.0
            )
        )
    }
}
