package com.aldxynnn.flowbackend.auth

import com.aldxynnn.flowbackend.common.ratelimit.RateLimitService
import com.aldxynnn.flowbackend.common.requireRole
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication")
class AuthController(
    private val authService: AuthService,
    private val wsTicketService: WebSocketTicketService,
    private val rateLimits: RateLimitService
) {

    @PostMapping("/login")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        servletRequest: HttpServletRequest
    ): LoginResponse {
        val clientIp = servletRequest.remoteAddr ?: "unknown"
        rateLimits.enforce(rateLimits.loginPerUser, "$clientIp|${request.username.trim().lowercase()}")
        return authService.login(
            username = request.username,
            password = request.password,
            ipAddress = servletRequest.remoteAddr
        )
    }

    @PostMapping("/refresh")
    fun refresh(
        @Valid @RequestBody request: RefreshTokenRequest,
        servletRequest: HttpServletRequest
    ): LoginResponse = authService.refresh(
        rawRefreshToken = request.refreshToken,
        ipAddress = servletRequest.remoteAddr
    )

    @PostMapping("/logout")
    fun logout(
        @Valid @RequestBody(required = false) request: LogoutRequest?,
        authentication: Authentication?,
        servletRequest: HttpServletRequest
    ): ResponseEntity<Void> {
        authService.logout(
            request = request,
            authenticatedUsername = authentication?.name,
            ipAddress = servletRequest.remoteAddr
        )
        return ResponseEntity.noContent().build()
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/me")
    fun me(authentication: Authentication): MeResponse = MeResponse(
        username = authentication.name,
        role = authentication.requireRole()
    )

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @PostMapping("/ws-ticket")
    fun wsTicket(authentication: Authentication): WsTicketResponse {
        rateLimits.enforce(rateLimits.wsTicketPerUser, authentication.name)
        return wsTicketService.issue(authentication.name, authentication.requireRole())
    }
}
