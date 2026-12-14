package com.aldxynnn.flowbackend.audit

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor

interface AuditLogRepository : JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
    fun findTopByOrderByIdDesc(): AuditLog?
    fun findByIdGreaterThanOrderByIdAsc(id: Long, pageable: Pageable): List<AuditLog>
}
