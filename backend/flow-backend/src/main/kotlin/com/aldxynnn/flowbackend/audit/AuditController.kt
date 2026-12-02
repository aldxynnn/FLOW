package com.aldxynnn.flowbackend.audit

import com.aldxynnn.flowbackend.common.PageResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@RestController
@RequestMapping("/api/audit-logs")
@Tag(name = "Audit Logs")
class AuditController(
    private val auditService: AuditService
) {
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @GetMapping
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
}
