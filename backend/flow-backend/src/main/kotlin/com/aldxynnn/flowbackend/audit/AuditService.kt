package com.aldxynnn.flowbackend.audit

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.common.PageResponse
import jakarta.persistence.criteria.Predicate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.security.MessageDigest
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

@Service
class AuditService @Autowired constructor(
    private val repository: AuditLogRepository,
    transactionManager: PlatformTransactionManager? = null,
    private val jdbcTemplate: JdbcTemplate? = null
) {
    /**
     * Always execute audit writes in an isolated REQUIRES_NEW transaction held strictly
     * inside [chainLock] (plus a PostgreSQL transaction-scoped advisory lock when available)
     * so concurrent transactions or outer rollbacks can never fork or corrupt the SHA-256 chain.
     */
    private val txTemplate: TransactionTemplate? = transactionManager?.let {
        TransactionTemplate(it).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }
    }
    private val chainLock = ReentrantLock()

    fun record(
        action: String,
        entityType: String,
        entityId: String? = null,
        details: String? = null,
        actorUsername: String? = null,
        actorRole: Role? = null,
        ipAddress: String? = null
    ): AuditLog = chainLock.withLock {
        val writeAction = {
            jdbcTemplate?.execute("SELECT pg_advisory_xact_lock($AUDIT_CHAIN_ADVISORY_LOCK_KEY)")

            val auth = SecurityContextHolder.getContext().authentication
            val resolvedActor = (actorUsername?.takeIf { it.isNotBlank() } ?: auth?.name ?: "system")
                .trim()
                .take(80)
            val resolvedRole = actorRole?.name
                ?: auth?.authorities?.firstOrNull()?.authority?.removePrefix("ROLE_")?.take(32)
            val normalizedAction = action.trim().take(64)
            val normalizedEntityType = entityType.trim().take(40)
            val normalizedEntityId = entityId?.trim()?.take(64)
            val normalizedDetails = details?.trim()
            val normalizedIp = ipAddress?.trim()?.take(64)
            val timestamp = Instant.now().truncatedTo(ChronoUnit.MILLIS)

            val previousEntry = repository.findTopByOrderByIdDesc()
            val prevHash = previousEntry?.entryHash?.takeIf { it.isNotBlank() } ?: GENESIS_HASH
            val entryHash = computeEntryHash(
                prevHash = prevHash,
                createdAt = timestamp,
                actorUsername = resolvedActor,
                actorRole = resolvedRole,
                action = normalizedAction,
                entityType = normalizedEntityType,
                entityId = normalizedEntityId,
                details = normalizedDetails,
                ipAddress = normalizedIp
            )

            repository.saveAndFlush(
                AuditLog(
                    actorUsername = resolvedActor,
                    actorRole = resolvedRole,
                    action = normalizedAction,
                    entityType = normalizedEntityType,
                    entityId = normalizedEntityId,
                    details = normalizedDetails,
                    ipAddress = normalizedIp,
                    createdAt = timestamp,
                    prevHash = prevHash,
                    entryHash = entryHash
                )
            )
        }

        txTemplate?.execute { writeAction() } ?: writeAction()
    }

    @Transactional(readOnly = true)
    fun verifyChain(): AuditChainVerificationResponse {
        val verifiedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS)
        var lastSeenId = 0L
        var totalChecked = 0
        var expectedPrevHash = GENESIS_HASH
        var lastValidHash: String? = null

        while (true) {
            val batch = repository.findByIdGreaterThanOrderByIdAsc(
                lastSeenId,
                PageRequest.of(0, VERIFY_PAGE_SIZE)
            )
            if (batch.isEmpty()) break

            for (record in batch) {
                totalChecked++
                val recordId = record.id ?: (lastSeenId + 1)
                lastSeenId = recordId

                val storedPrevHash = record.prevHash
                val storedEntryHash = record.entryHash

                if (storedPrevHash.isNullOrBlank() || storedEntryHash.isNullOrBlank()) {
                    return AuditChainVerificationResponse(
                        valid = false,
                        totalRecordsChecked = totalChecked,
                        verifiedAt = verifiedAt,
                        firstBrokenRecordId = record.id,
                        latestEntryHash = lastValidHash,
                        failureReason = "Missing hash metadata on audit record #${record.id}"
                    )
                }

                if (storedPrevHash != expectedPrevHash) {
                    return AuditChainVerificationResponse(
                        valid = false,
                        totalRecordsChecked = totalChecked,
                        verifiedAt = verifiedAt,
                        firstBrokenRecordId = record.id,
                        latestEntryHash = lastValidHash,
                        failureReason = "Broken chain link (prev_hash mismatch) at audit record #${record.id}"
                    )
                }

                val recomputedHash = computeEntryHash(
                    prevHash = expectedPrevHash,
                    createdAt = record.createdAt,
                    actorUsername = record.actorUsername,
                    actorRole = record.actorRole,
                    action = record.action,
                    entityType = record.entityType,
                    entityId = record.entityId,
                    details = record.details,
                    ipAddress = record.ipAddress
                )

                if (storedEntryHash != recomputedHash) {
                    return AuditChainVerificationResponse(
                        valid = false,
                        totalRecordsChecked = totalChecked,
                        verifiedAt = verifiedAt,
                        firstBrokenRecordId = record.id,
                        latestEntryHash = lastValidHash,
                        failureReason = "Payload digest mismatch (tampering detected) at audit record #${record.id}"
                    )
                }

                expectedPrevHash = storedEntryHash
                lastValidHash = storedEntryHash
            }

            if (batch.size < VERIFY_PAGE_SIZE) break
        }

        if (totalChecked == 0) {
            return AuditChainVerificationResponse(
                valid = true,
                totalRecordsChecked = 0,
                verifiedAt = verifiedAt,
                firstBrokenRecordId = null,
                latestEntryHash = GENESIS_HASH,
                failureReason = null
            )
        }

        return AuditChainVerificationResponse(
            valid = true,
            totalRecordsChecked = totalChecked,
            verifiedAt = verifiedAt,
            firstBrokenRecordId = null,
            latestEntryHash = lastValidHash,
            failureReason = null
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

    companion object {
        const val GENESIS_HASH: String = "0000000000000000000000000000000000000000000000000000000000000000"
        private const val AUDIT_CHAIN_ADVISORY_LOCK_KEY = 78421011L
        private const val VERIFY_PAGE_SIZE = 500

        val CRITICAL_DOMAIN_EVENTS: Set<String> = setOf(
            "TRIP_ASSIGNED",
            "TRIP_CANCELLED",
            "GEOFENCE_ENTER",
            "GEOFENCE_EXIT",
            "POD_AUDITED",
            "AUTH_REFRESH_REUSE_DETECTED"
        )

        fun buildCanonicalPayload(
            entityType: String,
            entityId: String?,
            details: String?,
            actorRole: String?,
            ipAddress: String?
        ): String =
            "entityType=$entityType" +
                "|entityId=${entityId.orEmpty()}" +
                "|details=${details.orEmpty()}" +
                "|actorRole=${actorRole.orEmpty()}" +
                "|ipAddress=${ipAddress.orEmpty()}"

        fun computeEntryHash(
            prevHash: String,
            createdAt: Instant,
            actorUsername: String,
            actorRole: String?,
            action: String,
            entityType: String,
            entityId: String?,
            details: String?,
            ipAddress: String?
        ): String {
            val timestampMillis = createdAt.truncatedTo(ChronoUnit.MILLIS).toEpochMilli().toString()
            val canonicalPayload = buildCanonicalPayload(
                entityType = entityType,
                entityId = entityId,
                details = details,
                actorRole = actorRole,
                ipAddress = ipAddress
            )
            val preimage = "$prevHash|$timestampMillis|$actorUsername|$action|$canonicalPayload"
            val digest = MessageDigest.getInstance("SHA-256").digest(preimage.toByteArray(Charsets.UTF_8))
            val hex = StringBuilder(digest.size * 2)
            for (b in digest) {
                hex.append(String.format("%02x", b))
            }
            return hex.toString()
        }
    }
}
