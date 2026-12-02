package com.aldxynnn.flowbackend.auth

import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DriverSummary(val username: String, val role: Role, val enabled: Boolean)

@RestController
@RequestMapping("/api/drivers")
@Tag(name = "Drivers")
class DriverController(private val users: UserRepository) {
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping
    fun list(): List<DriverSummary> = users.findAllByRoleOrderByUsernameAsc(Role.DRIVER)
        .map { DriverSummary(it.username, it.role, it.enabled) }
}
