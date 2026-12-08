package com.aldxynnn.flowbackend.audit

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import java.time.Instant

interface AuditLogRepository : JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
    fun findTopByOrderByIdDesc(): AuditLog?
    fun findAllByOrderByIdAsc(): List<AuditLog>
    fun findAllByCreatedAtBetweenOrderByCreatedAtAsc(from: Instant, to: Instant): List<AuditLog>
}
