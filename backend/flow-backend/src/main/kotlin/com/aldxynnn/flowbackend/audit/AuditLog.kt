package com.aldxynnn.flowbackend.audit

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import java.time.Instant
import java.time.temporal.ChronoUnit

@Entity
@Table(
    name = "audit_logs",
    indexes = [
        Index(name = "idx_audit_logs_created_at", columnList = "created_at"),
        Index(name = "idx_audit_logs_actor_time", columnList = "actor_username,created_at"),
        Index(name = "idx_audit_logs_entity", columnList = "entity_type,entity_id"),
        Index(name = "idx_audit_logs_action", columnList = "action"),
        Index(name = "idx_audit_logs_entry_hash", columnList = "entry_hash")
    ]
)
class AuditLog(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "actor_username", nullable = false, length = 80)
    var actorUsername: String,

    @Column(name = "actor_role", length = 32)
    var actorRole: String? = null,

    @Column(nullable = false, length = 64)
    var action: String,

    @Column(name = "entity_type", nullable = false, length = 40)
    var entityType: String,

    @Column(name = "entity_id", length = 64)
    var entityId: String? = null,

    @Column(columnDefinition = "text")
    var details: String? = null,

    @Column(name = "ip_address", length = 64)
    var ipAddress: String? = null,

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now().truncatedTo(ChronoUnit.MILLIS),

    @Column(name = "prev_hash", length = 64)
    var prevHash: String? = null,

    @Column(name = "entry_hash", length = 64)
    var entryHash: String? = null
)
