package com.aldxynnn.flowbackend.ops

import com.aldxynnn.flowbackend.coldchain.ColdChainAlertEvent
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.coldchain.DoorBreachRequest
import com.aldxynnn.flowbackend.coldchain.ThermalSpikeRequest
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@RestController
@RequestMapping("/api/ops")
@Tag(name = "Digital Twin Simulator & Chaos Engine")
class OpsSimulatorController(
    private val simulatorService: FleetSimulatorService,
    private val coldChainAnomalyService: ColdChainAnomalyService,
    private val fleetReplayService: FleetReplayService
) {

    @Operation(summary = "Get current Digital Twin simulator state, vehicles, and active hazards")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/simulator/state")
    fun state(): SimulatorStateResponse = simulatorService.getState()

    @Operation(summary = "Start the Real-Road Digital Twin Fleet Simulator (20-50 vehicles)")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/simulator/start")
    fun start(
        @Valid @RequestBody(required = false) request: SimulatorStartRequest?
    ): SimulatorStateResponse = simulatorService.start(request?.vehicleCount ?: 30)

    @Operation(summary = "Stop the Real-Road Digital Twin Fleet Simulator")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/simulator/stop")
    fun stop(): SimulatorStateResponse = simulatorService.stop()

    @Operation(summary = "Inject a flood or roadblock hazard zone and reroute affected active trips")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/chaos/hazard")
    fun injectHazard(
        @Valid @RequestBody request: HazardRequest
    ): HazardRerouteEvent = simulatorService.injectHazard(request)

    @Operation(summary = "Clear all active chaos hazard zones")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @DeleteMapping("/chaos/hazards")
    fun clearHazards(): SimulatorStateResponse = simulatorService.clearHazards()

    @Operation(summary = "Trigger an engine breakdown and dispatch the nearest available rescue vehicle")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/chaos/breakdown")
    fun triggerBreakdown(
        @Valid @RequestBody(required = false) request: BreakdownRequest?
    ): RescueDispatchedEvent = simulatorService.triggerBreakdown(request ?: BreakdownRequest())

    @Operation(summary = "Simulate a 15-second GPS deadzone with offline buffering and idempotent burst-sync")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/chaos/deadzone")
    fun triggerDeadzone(
        @Valid @RequestBody(required = false) request: DeadzoneRequest?
    ): DeadzoneStartedResponse = simulatorService.triggerDeadzone(request ?: DeadzoneRequest())

    @Operation(summary = "Simulate a Cold-Chain thermal excursion spike on a refrigerated truck")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/chaos/thermal-spike")
    fun triggerThermalSpike(
        @Valid @RequestBody(required = false) request: ThermalSpikeRequest?
    ): ColdChainAlertEvent = simulatorService.triggerThermalSpike(request ?: ThermalSpikeRequest())

    @Operation(summary = "Simulate an unauthorized cargo door opening outside a warehouse/hub geofence")
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/chaos/door-breach")
    fun triggerDoorBreach(
        @Valid @RequestBody(required = false) request: DoorBreachRequest?
    ): ColdChainAlertEvent = simulatorService.triggerDoorBreach(request ?: DoorBreachRequest())

    @Operation(summary = "List recent Cold-Chain thermal excursion and anti-theft security alerts")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/cold-chain/alerts")
    fun listColdChainAlerts(
        @RequestParam(defaultValue = "30") limit: Int
    ): List<ColdChainAlertEvent> = coldChainAnomalyService.listRecentAlerts(limit)

    @Operation(summary = "Acknowledge a Cold-Chain or security alert")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @PostMapping("/cold-chain/alerts/{alertId}/ack")
    fun acknowledgeColdChainAlert(
        @PathVariable alertId: String
    ): ColdChainAlertEvent = coldChainAnomalyService.acknowledgeAlert(alertId)

    @Operation(summary = "Query time-bucketed global fleet snapshots and anomaly markers for Time-Machine Replay")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/replay")
    fun queryReplay(
        @RequestParam(required = false) from: Instant?,
        @RequestParam(required = false) to: Instant?,
        @RequestParam(defaultValue = "90") maxBuckets: Int
    ): FleetReplayResponse = fleetReplayService.queryReplay(
        from = from,
        to = to,
        maxBuckets = maxBuckets
    )
}
