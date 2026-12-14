package com.aldxynnn.flowbackend.auth

import com.aldxynnn.flowbackend.safety.DriverSafetyScoreResponse
import com.aldxynnn.flowbackend.safety.DriverSafetyService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DriverSummary(
    val username: String,
    val role: Role,
    val enabled: Boolean,
    val safetyScore: Int = 100
)

@RestController
@RequestMapping("/api/drivers")
@Tag(name = "Drivers")
class DriverController(
    private val users: UserRepository,
    private val driverSafetyService: DriverSafetyService? = null
) {
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping
    @Transactional(readOnly = true)
    fun list(): List<DriverSummary> {
        val drivers = users.findAllByRoleOrderByUsernameAsc(Role.DRIVER)
        val scoresByDriver = driverSafetyService?.listDriverScoresFor(drivers)
            ?.associateBy { it.driverUsername }
            .orEmpty()
        return drivers.map {
            DriverSummary(
                username = it.username,
                role = it.role,
                enabled = it.enabled,
                safetyScore = scoresByDriver[it.username]?.safetyScore ?: 100
            )
        }
    }

    @Operation(summary = "List edge telematics Driver Safety Scores for all drivers")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/safety-scores")
    fun listSafetyScores(): List<DriverSafetyScoreResponse> =
        driverSafetyService?.listAllDriverScores() ?: emptyList()

    @Operation(summary = "Get the authenticated driver's own edge telematics Safety Score")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/safety-scores/me")
    fun mySafetyScore(authentication: Authentication): DriverSafetyScoreResponse =
        driverSafetyService?.getScoreForDriver(authentication.name)
            ?: DriverSafetyScoreResponse.defaultFor(authentication.name)
}
