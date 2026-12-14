package com.aldxynnn.flowbackend.audit

import com.aldxynnn.flowbackend.common.PageResponse
import com.aldxynnn.flowbackend.common.ratelimit.RateLimitService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@RestController
@Tag(name = "Audit Logs")
class AuditController(
    private val auditService: AuditService,
    private val rateLimits: RateLimitService? = null
) {
    @Operation(summary = "Search paginated security and operations audit logs")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @GetMapping("/api/audit-logs")
    fun list(
        @RequestParam(required = false) actorUsername: String?,
        @RequestParam(required = false) action: String?,
        @RequestParam(required = false) entityType: String?,
        @RequestParam(required = false) from: Instant?,
        @RequestParam(required = false) to: Instant?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "50") size: Int
    ): PageResponse<AuditLogResponse> = auditService.search(
        actorUsername = actorUsername,
        action = action,
        entityType = entityType,
        from = from,
        to = to,
        page = page,
        size = size
    )

    @Operation(summary = "Recompute and verify cryptographic SHA-256 hash chain across all audit records")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @GetMapping("/api/audit/verify-chain")
    fun verifyChain(authentication: Authentication?): AuditChainVerificationResponse {
        val actorKey = authentication?.name ?: "anonymous"
        rateLimits?.enforce(rateLimits.auditVerifyPerUser, actorKey)
        return auditService.verifyChain()
    }
}
