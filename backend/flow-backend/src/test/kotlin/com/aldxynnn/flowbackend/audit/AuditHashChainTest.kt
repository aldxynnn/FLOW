package com.aldxynnn.flowbackend.audit

import com.aldxynnn.flowbackend.auth.Role
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.data.domain.Pageable
import java.util.concurrent.atomic.AtomicLong

class AuditHashChainTest {

    private lateinit var repository: AuditLogRepository
    private lateinit var auditService: AuditService
    private val store = mutableListOf<AuditLog>()
    private val idSeq = AtomicLong(1L)

    private fun <T> anyNonNull(type: Class<T>): T {
        any(type)
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    @BeforeEach
    fun setUp() {
        store.clear()
        idSeq.set(1L)
        repository = mock(AuditLogRepository::class.java)

        `when`(repository.findTopByOrderByIdDesc()).thenAnswer {
            store.maxByOrNull { it.id ?: 0L }
        }
        `when`(repository.findByIdGreaterThanOrderByIdAsc(anyLong(), anyNonNull(Pageable::class.java))).thenAnswer { inv ->
            val afterId = inv.getArgument<Long>(0)
            val pageable = inv.getArgument<Pageable>(1)
            store.filter { (it.id ?: 0L) > afterId }
                .sortedBy { it.id ?: 0L }
                .take(pageable.pageSize)
        }
        `when`(repository.saveAndFlush(anyNonNull(AuditLog::class.java))).thenAnswer { inv ->
            val entity = inv.getArgument<AuditLog>(0)
            if (entity.id == null) {
                entity.id = idSeq.getAndIncrement()
            }
            store.removeIf { it.id == entity.id }
            store += entity
            entity
        }

        auditService = AuditService(repository = repository, transactionManager = null, jdbcTemplate = null)
    }

    @Test
    fun `chains all critical domain events with SHA-256 and passes paginated verifyChain`() {
        val criticalActions = listOf(
            "TRIP_ASSIGNED",
            "TRIP_CANCELLED",
            "GEOFENCE_ENTER",
            "GEOFENCE_EXIT",
            "POD_AUDITED",
            "AUTH_REFRESH_REUSE_DETECTED"
        )

        criticalActions.forEachIndexed { idx, action ->
            auditService.record(
                action = action,
                entityType = "TRIP",
                entityId = "EVT-${idx + 1}",
                details = "Critical operational event #$idx: $action",
                actorUsername = "dispatcher_1",
                actorRole = Role.DISPATCHER
            )
        }

        assertEquals(6, store.size)
        assertEquals(AuditService.GENESIS_HASH, store.first().prevHash)
        for (i in 1 until store.size) {
            assertEquals(store[i - 1].entryHash, store[i].prevHash)
            assertEquals(64, store[i].entryHash?.length)
            assertNotEquals(store[i - 1].entryHash, store[i].entryHash)
        }

        val result = auditService.verifyChain()
        assertTrue(result.valid)
        assertEquals(6, result.totalRecordsChecked)
        assertNull(result.firstBrokenRecordId)
        assertEquals(store.last().entryHash, result.latestEntryHash)
        assertNotNull(result.verifiedAt)
    }

    @Test
    fun `detects tampering when a single details field is altered`() {
        auditService.record("TRIP_ASSIGNED", "TRIP", "101", "Assigned truck B 1234 XY", "admin", Role.ADMIN)
        auditService.record("GEOFENCE_ENTER", "GEOFENCE", "1", "Entered Jakarta Logistics Hub", "admin", Role.ADMIN)
        auditService.record("POD_AUDITED", "TRIP", "55", "VERIFIED confidence=0.96", "driver_1", Role.DRIVER)

        assertTrue(auditService.verifyChain().valid)

        val target = store[1]
        target.details = "Entered Bandung Logistics Hub"

        val result = auditService.verifyChain()
        assertFalse(result.valid)
        assertEquals(2, result.totalRecordsChecked)
        assertEquals(target.id, result.firstBrokenRecordId)
        assertNotNull(result.failureReason)
    }

    @Test
    fun `detects tampering when actor, action, timestamp, or prevHash is altered`() {
        auditService.record("GEOFENCE_ENTER", "GEOFENCE", "1", "Entered Jakarta Hub", "system", Role.ADMIN)
        auditService.record("TRIP_ASSIGNED", "TRIP", "10", "Assigned driver_1", "dispatcher", Role.DISPATCHER)
        auditService.record("POD_AUDITED", "TRIP", "10", "POD verified", "driver_1", Role.DRIVER)

        val originalActor = store[1].actorUsername
        store[1].actorUsername = "spoofed_user"
        assertEquals(store[1].id, auditService.verifyChain().firstBrokenRecordId)
        store[1].actorUsername = originalActor
        assertTrue(auditService.verifyChain().valid)

        val originalAction = store[2].action
        store[2].action = "BENIGN_EVENT"
        assertEquals(store[2].id, auditService.verifyChain().firstBrokenRecordId)
        store[2].action = originalAction
        assertTrue(auditService.verifyChain().valid)

        val originalTs = store[0].createdAt
        store[0].createdAt = originalTs.plusMillis(1)
        assertEquals(store[0].id, auditService.verifyChain().firstBrokenRecordId)
        store[0].createdAt = originalTs
        assertTrue(auditService.verifyChain().valid)

        val originalPrev = store[2].prevHash
        store[2].prevHash = "f".repeat(64)
        assertEquals(store[2].id, auditService.verifyChain().firstBrokenRecordId)
        store[2].prevHash = originalPrev
        assertTrue(auditService.verifyChain().valid)
    }

    @Test
    fun `empty audit ledger verifies as valid`() {
        val result = auditService.verifyChain()
        assertTrue(result.valid)
        assertEquals(0, result.totalRecordsChecked)
        assertNull(result.firstBrokenRecordId)
        assertEquals(AuditService.GENESIS_HASH, result.latestEntryHash)
    }
}
