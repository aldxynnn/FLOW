package com.aldxynnn.flowbackend.audit

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.common.PageResponse
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class AuditService(
    private val repository: AuditLogRepository
) {
    @Transactional
    fun record(
        action: String,
        entityType: String,
        entityId: String? = null,
        details: String? = null,
        actorUsername: String? = null,
        actorRole: Role? = null,
        ipAddress: String? = null
    ) {
        val auth = SecurityContextHolder.getContext().authentication
        val resolvedActor = (actorUsername?.takeIf { it.isNotBlank() } ?: auth?.name ?: "system")
            .trim()
            .take(80)
        val resolvedRole = actorRole?.name
            ?: auth?.authorities?.firstOrNull()?.authority?.removePrefix("ROLE_")?.take(32)

        repository.save(
            AuditLog(
                actorUsername = resolvedActor,
                actorRole = resolvedRole,
                action = action.trim().take(64),
                entityType = entityType.trim().take(40),
                entityId = entityId?.trim()?.take(64),
                details = details?.trim(),
                ipAddress = ipAddress?.trim()?.take(64),
                createdAt = Instant.now()
            )
        )
    }

    @Transactional(readOnly = true)
    fun search(
        actorUsername: String?,
        action: String?,
        entityType: String?,
        from: Instant?,
        to: Instant?,
        page: Int,
        size: Int
    ): PageResponse<AuditLogResponse> {
        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceIn(1, 200)
        val pageable = PageRequest.of(
            safePage,
            safeSize,
            Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        )

        val spec = Specification<AuditLog> { root, _, cb ->
            val predicates = mutableListOf<Predicate>()
            if (!actorUsername.isNullOrBlank()) {
                predicates += cb.equal(root.get<String>("actorUsername"), actorUsername.trim())
            }
            if (!action.isNullOrBlank()) {
                predicates += cb.equal(root.get<String>("action"), action.trim())
            }
            if (!entityType.isNullOrBlank()) {
                predicates += cb.equal(root.get<String>("entityType"), entityType.trim())
            }
            if (from != null) {
                predicates += cb.greaterThanOrEqualTo(root.get("createdAt"), from)
            }
            if (to != null) {
                predicates += cb.lessThanOrEqualTo(root.get("createdAt"), to)
            }
            cb.and(*predicates.toTypedArray())
        }

        val result = repository.findAll(spec, pageable)
        return PageResponse(
            items = result.content.map(AuditLogResponse::from),
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages
        )
    }
}
