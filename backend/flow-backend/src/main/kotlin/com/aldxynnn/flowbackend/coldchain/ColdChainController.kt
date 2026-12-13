package com.aldxynnn.flowbackend.coldchain

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/ops/cold-chain")
@Tag(name = "Cold-Chain & Cargo Monitoring")
class ColdChainController(
    private val coldChainAnomalyService: ColdChainAnomalyService
) {

    @Operation(summary = "List recent cold-chain thermal excursion and cargo door security alerts")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/alerts")
    fun listAlerts(
        @RequestParam(defaultValue = "30") limit: Int
    ): List<ColdChainAlertEvent> = coldChainAnomalyService.listRecentAlerts(limit)

    @Operation(summary = "Acknowledge a cold-chain or cargo security alert")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @PostMapping("/alerts/{alertId}/ack")
    fun acknowledgeAlert(
        @PathVariable alertId: String
    ): ColdChainAlertEvent = coldChainAnomalyService.acknowledgeAlert(alertId)
}
