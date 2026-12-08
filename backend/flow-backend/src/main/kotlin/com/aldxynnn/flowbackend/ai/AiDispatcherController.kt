package com.aldxynnn.flowbackend.ai

import com.aldxynnn.flowbackend.auth.Role
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/ops/ai-dispatch")
@Tag(name = "AI Voice & Command Dispatcher")
class AiDispatcherController(
    private val aiDispatcherService: AiDispatcherService
) {

    @Operation(
        summary = "Execute an operational natural-language or voice dispatch command via Gemini Function Calling or deterministic local fallback"
    )
    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/command")
    fun executeCommand(
        @Valid @RequestBody request: AiDispatchCommandRequest,
        authentication: Authentication?
    ): AiDispatchCommandResponse {
        val role = extractCallerRole(authentication)
        val actor = authentication?.name?.takeIf { it.isNotBlank() } ?: "system"
        return aiDispatcherService.dispatchCommand(
            request = request,
            callerRole = role,
            callerUsername = actor
        )
    }

    private fun extractCallerRole(authentication: Authentication?): Role {
        val authorities = authentication?.authorities?.mapNotNull { it.authority }.orEmpty()
        return when {
            authorities.contains("ROLE_ADMIN") -> Role.ADMIN
            authorities.contains("ROLE_DISPATCHER") -> Role.DISPATCHER
            authorities.contains("ROLE_FLEET_MANAGER") -> Role.FLEET_MANAGER
            authorities.contains("ROLE_DRIVER") -> Role.DRIVER
            else -> throw AccessDeniedException("Caller role is not authorized for AI Dispatcher")
        }
    }
}
