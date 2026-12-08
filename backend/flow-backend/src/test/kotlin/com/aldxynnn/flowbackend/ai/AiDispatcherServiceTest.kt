package com.aldxynnn.flowbackend.ai

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.ops.FleetSimulatorService
import com.aldxynnn.flowbackend.ops.OsrmRoutingService
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.access.prepost.PreAuthorize

@ExtendWith(MockitoExtension::class)
class AiDispatcherServiceTest {

    @Mock
    lateinit var broadcaster: OpsEventBroadcaster

    @Mock
    lateinit var auditService: AuditService

    @Mock
    lateinit var tripRepository: TripRepository

    @Mock
    lateinit var tripLocationRepository: TripLocationRepository

    @Mock
    lateinit var vehicleRepository: VehicleRepository

    @Mock
    lateinit var geofenceService: GeofenceService

    private lateinit var simulator: FleetSimulatorService
    private lateinit var coldChainService: ColdChainAnomalyService
    private lateinit var dispatcherService: AiDispatcherService

    @BeforeEach
    fun setUp() {
        val meterRegistry = SimpleMeterRegistry()
        val objectMapper = ObjectMapper()
        val routingService = OsrmRoutingService(
            objectMapper = objectMapper,
            baseUrl = "http://127.0.0.1:1",
            timeoutMs = 500L,
            externalEnabled = false
        )
        coldChainService = ColdChainAnomalyService(
            geofenceService = geofenceService,
            broadcaster = broadcaster,
            auditService = auditService,
            meterRegistry = meterRegistry
        )
        simulator = FleetSimulatorService(
            routingService = routingService,
            broadcaster = broadcaster,
            auditService = auditService,
            tripRepository = tripRepository,
            tripLocationRepository = tripLocationRepository,
            meterRegistry = meterRegistry,
            autoStart = false,
            geofenceService = geofenceService,
            coldChainAnomalyService = coldChainService
        )
        dispatcherService = AiDispatcherService(
            simulatorService = simulator,
            coldChainAnomalyService = coldChainService,
            tripRepository = tripRepository,
            vehicleRepository = vehicleRepository,
            auditService = auditService,
            broadcaster = broadcaster,
            meterRegistry = meterRegistry,
            objectMapper = objectMapper,
            geminiApiKey = ""
        )
    }

    @AfterEach
    fun tearDown() {
        simulator.shutdown()
    }

    @Test
    fun `controller endpoint enforces ADMIN or DISPATCHER PreAuthorize guard`() {
        val method = AiDispatcherController::class.java.methods.first { it.name == "executeCommand" }
        val preAuthorize = method.getAnnotation(PreAuthorize::class.java)
        assertNotNull(preAuthorize)
        assertEquals("hasAnyRole('ADMIN','DISPATCHER')", preAuthorize.value)
    }

    @Test
    fun `RBAC guard rejects DRIVER and FLEET_MANAGER on dispatchCommand and executeTool`() {
        assertThrows(AccessDeniedException::class.java) {
            dispatcherService.dispatchCommand(
                request = AiDispatchCommandRequest(command = "cek status armada"),
                callerRole = Role.DRIVER,
                callerUsername = "driver1"
            )
        }
        assertThrows(AccessDeniedException::class.java) {
            dispatcherService.dispatchCommand(
                request = AiDispatchCommandRequest(command = "banjir cikampek"),
                callerRole = Role.FLEET_MANAGER,
                callerUsername = "manager1"
            )
        }
        assertThrows(AccessDeniedException::class.java) {
            dispatcherService.executeTool(
                toolName = AiDispatcherService.TOOL_PRIORITIZE_COLD_CHAIN,
                rawArgs = emptyMap(),
                callerRole = Role.DRIVER,
                stepIndex = 1
            )
        }
        assertThrows(AccessDeniedException::class.java) {
            dispatcherService.executeTool(
                toolName = AiDispatcherService.TOOL_CREATE_HAZARD_ZONE,
                rawArgs = mapOf("lat" to -6.4, "lng" to 107.4, "radiusMeters" to 8000, "label" to "Test"),
                callerRole = Role.FLEET_MANAGER,
                stepIndex = 1
            )
        }
    }

    @Test
    fun `executeTool validates coordinates and rejects unknown tools`() {
        assertThrows(IllegalArgumentException::class.java) {
            dispatcherService.executeTool(
                toolName = "drop_all_tables",
                rawArgs = emptyMap(),
                callerRole = Role.ADMIN,
                stepIndex = 1
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            dispatcherService.executeTool(
                toolName = AiDispatcherService.TOOL_CREATE_HAZARD_ZONE,
                rawArgs = mapOf("lat" to 199.0, "lng" to 107.4, "radiusMeters" to 8000, "label" to "Invalid"),
                callerRole = Role.ADMIN,
                stepIndex = 1
            )
        }
    }

    @Test
    fun `direct tool routing executes all 6 backend tools and records structured trace`() {
        `when`(tripRepository.findAllByOrderByIdDesc()).thenReturn(emptyList())
        `when`(vehicleRepository.findAll()).thenReturn(emptyList())

        // 1. create_hazard_zone
        val hazardOut = dispatcherService.executeTool(
            toolName = AiDispatcherService.TOOL_CREATE_HAZARD_ZONE,
            rawArgs = mapOf(
                "lat" to -6.4530,
                "lng" to 107.4480,
                "radiusMeters" to 15_000,
                "label" to "Flood Tol Cipularang"
            ),
            callerRole = Role.DISPATCHER,
            stepIndex = 1
        )
        val hazardId = hazardOut.payload["hazardId"] as String
        assertTrue(hazardId.startsWith("HZ-"))
        assertEquals(AiDispatcherService.TOOL_CREATE_HAZARD_ZONE, hazardOut.step.toolName)
        assertEquals(hazardId, hazardOut.mapMutation.highlightedHazardId)

        // 2. reroute_affected_trips
        val rerouteOut = dispatcherService.executeTool(
            toolName = AiDispatcherService.TOOL_REROUTE_AFFECTED_TRIPS,
            rawArgs = mapOf("hazardId" to hazardId),
            callerRole = Role.DISPATCHER,
            stepIndex = 2
        )
        assertEquals(AiDispatcherService.TOOL_REROUTE_AFFECTED_TRIPS, rerouteOut.step.toolName)
        assertTrue((rerouteOut.payload["affectedCount"] as Int) >= 1)

        // 3. prioritize_cold_chain_fleet
        val coldOut = dispatcherService.executeTool(
            toolName = AiDispatcherService.TOOL_PRIORITIZE_COLD_CHAIN,
            rawArgs = emptyMap(),
            callerRole = Role.ADMIN,
            stepIndex = 3
        )
        assertEquals(AiDispatcherService.TOOL_PRIORITIZE_COLD_CHAIN, coldOut.step.toolName)
        assertTrue((coldOut.payload["prioritizedCount"] as Int) >= 1)
        assertTrue(coldOut.mapMutation.highlightedVehicleIds.isNotEmpty())

        // 4. find_rescue_vehicle
        val rescueOut = dispatcherService.executeTool(
            toolName = AiDispatcherService.TOOL_FIND_RESCUE_VEHICLE,
            rawArgs = mapOf("tripId" to "SIM-01"),
            callerRole = Role.ADMIN,
            stepIndex = 4
        )
        assertEquals(AiDispatcherService.TOOL_FIND_RESCUE_VEHICLE, rescueOut.step.toolName)
        assertNotNull(rescueOut.payload["rescueVehicleId"])
        assertEquals(2, rescueOut.mapMutation.highlightedVehicleIds.size)

        // 5. draft_delay_notifications
        val draftOut = dispatcherService.executeTool(
            toolName = AiDispatcherService.TOOL_DRAFT_DELAY_NOTIFICATIONS,
            rawArgs = mapOf("minDelayMinutes" to 10),
            callerRole = Role.DISPATCHER,
            stepIndex = 5
        )
        assertEquals(AiDispatcherService.TOOL_DRAFT_DELAY_NOTIFICATIONS, draftOut.step.toolName)
        assertTrue(draftOut.drafts.isNotEmpty())

        // 6. query_fleet_summary
        val summaryOut = dispatcherService.executeTool(
            toolName = AiDispatcherService.TOOL_QUERY_FLEET_SUMMARY,
            rawArgs = mapOf("filter" to "COLD_CHAIN"),
            callerRole = Role.ADMIN,
            stepIndex = 6
        )
        assertEquals(AiDispatcherService.TOOL_QUERY_FLEET_SUMMARY, summaryOut.step.toolName)
        assertTrue((summaryOut.payload["matchingVehicleCount"] as Int) >= 1)
    }

    @Test
    fun `deterministic Indonesian fallback handles banjir cikampek with hazard creation and reroute`() {
        val response = dispatcherService.dispatchCommand(
            request = AiDispatchCommandRequest(
                command = "Banjir Cikampek, alihkan truk & draft notifikasi keterlambatan 15 menit",
                locale = "id-ID"
            ),
            callerRole = Role.DISPATCHER,
            callerUsername = "dispatcher1"
        )

        assertEquals(AiDispatchProvider.LOCAL_FALLBACK, response.provider)
        assertEquals(
            listOf(
                AiDispatcherService.TOOL_CREATE_HAZARD_ZONE,
                AiDispatcherService.TOOL_REROUTE_AFFECTED_TRIPS,
                AiDispatcherService.TOOL_DRAFT_DELAY_NOTIFICATIONS
            ),
            response.executionTrace.map { it.toolName }
        )
        assertNotNull(response.mapMutation.highlightedHazardId)
        assertNotNull(response.mapMutation.focusLatitude)
        assertEquals(15, response.executionTrace.last().arguments["minDelayMinutes"])
        assertTrue(response.delayNotificationDrafts.isNotEmpty())
    }

    @Test
    fun `deterministic Indonesian fallback handles prioritas cold chain and cek status armada`() {
        `when`(tripRepository.findAllByOrderByIdDesc()).thenReturn(emptyList())
        `when`(vehicleRepository.findAll()).thenReturn(emptyList())

        val coldResp = dispatcherService.dispatchCommand(
            request = AiDispatchCommandRequest(command = "prioritas cold chain", locale = "id-ID"),
            callerRole = Role.ADMIN,
            callerUsername = "admin"
        )
        assertEquals(listOf(AiDispatcherService.TOOL_PRIORITIZE_COLD_CHAIN), coldResp.executionTrace.map { it.toolName })
        assertTrue(coldResp.mapMutation.highlightedVehicleIds.isNotEmpty())

        val statusResp = dispatcherService.dispatchCommand(
            request = AiDispatchCommandRequest(command = "cek status armada bandung", locale = "id-ID"),
            callerRole = Role.ADMIN,
            callerUsername = "admin"
        )
        assertEquals(listOf(AiDispatcherService.TOOL_QUERY_FLEET_SUMMARY), statusResp.executionTrace.map { it.toolName })
        assertEquals("Bandung", statusResp.executionTrace.first().arguments["filter"])
    }

    @Test
    fun `deterministic English fallback handles rescue lookup and cold chain fleet query`() {
        `when`(tripRepository.findAllByOrderByIdDesc()).thenReturn(emptyList())
        `when`(vehicleRepository.findAll()).thenReturn(emptyList())

        val rescueResp = dispatcherService.dispatchCommand(
            request = AiDispatchCommandRequest(command = "Find rescue vehicle for SIM-02", locale = "en-US"),
            callerRole = Role.DISPATCHER,
            callerUsername = "dispatcher1"
        )
        assertEquals(listOf(AiDispatcherService.TOOL_FIND_RESCUE_VEHICLE), rescueResp.executionTrace.map { it.toolName })
        assertEquals("SIM-02", rescueResp.executionTrace.first().arguments["tripId"])
        assertTrue(rescueResp.mapMutation.highlightedVehicleIds.contains("SIM-02"))

        val coldQueryResp = dispatcherService.dispatchCommand(
            request = AiDispatchCommandRequest(command = "Check cold chain fleet status", locale = "en-US"),
            callerRole = Role.ADMIN,
            callerUsername = "admin"
        )
        assertEquals(listOf(AiDispatcherService.TOOL_QUERY_FLEET_SUMMARY), coldQueryResp.executionTrace.map { it.toolName })
        assertEquals("COLD_CHAIN", coldQueryResp.executionTrace.first().arguments["filter"])
    }
}
