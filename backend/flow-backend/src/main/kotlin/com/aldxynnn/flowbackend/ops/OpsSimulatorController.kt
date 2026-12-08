package com.aldxynnn.flowbackend.ops

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/ops")
@Tag(name = "Digital Twin Simulator & Chaos Engine")
class OpsSimulatorController(
    private val simulatorService: FleetSimulatorService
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
}
