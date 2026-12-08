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
import org.mockito.Mockito.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.concurrent.atomic.AtomicLong

class AuditHashChainTest {

    private lateinit var repository: AuditLogRepository
    private lateinit var auditService: AuditService
    private val store = mutableListOf<AuditLog>()
    private val idSeq = AtomicLong(1L)

    @BeforeEach
    fun setUp() {
        store.clear()
        idSeq.set(1L)
        repository = mock(AuditLogRepository::class.java)

        `when`(repository.findTopByOrderByIdDesc()).thenAnswer {
            store.maxByOrNull { it.id ?: 0L }
        }
        `when`(repository.findAllByOrderByIdAsc()).thenAnswer {
            store.sortedBy { it.id ?: 0L }
        }
        `when`(repository.saveAndFlush(any(AuditLog::class.java))).thenAnswer { inv ->
            val entity = inv.getArgument<AuditLog>(0)
            if (entity.id == null) {
                entity.id = idSeq.getAndIncrement()
            }
            store.removeIf { it.id == entity.id }
            store += entity
            entity
        }

        auditService = AuditService(repository = repository, transactionManager = null)
    }

    @Test
    fun `chains all critical domain events with SHA-256 and passes verifyChain`() {
        val criticalActions = listOf(
            "TRIP_ASSIGNED",
            "HAZARD_REROUTE",
            "RESCUE_DISPATCHED",
            "GEOFENCE_ENTER",
            "GEOFENCE_EXIT",
            "THERMAL_EXCURSION",
            "CARGO_THEFT_RISK",
            "POD_AUDITED"
        )

        criticalActions.forEachIndexed { idx, action ->
            auditService.record(
                action = action,
                entityType = "OPS",
                entityId = "EVT-${idx + 1}",
                details = "Critical operational event #$idx: $action",
                actorUsername = "dispatcher_1",
                actorRole = Role.DISPATCHER
            )
        }

        assertEquals(8, store.size)
        assertEquals(AuditService.GENESIS_HASH, store.first().prevHash)
        for (i in 1 until store.size) {
            assertEquals(store[i - 1].entryHash, store[i].prevHash)
            assertEquals(64, store[i].entryHash?.length)
            assertNotEquals(store[i - 1].entryHash, store[i].entryHash)
        }

        val result = auditService.verifyChain()
        assertTrue(result.valid)
        assertEquals(8, result.totalRecordsChecked)
        assertNull(result.firstBrokenRecordId)
        assertEquals(store.last().entryHash, result.latestEntryHash)
        assertNotNull(result.verifiedAt)
    }

    @Test
    fun `detects tampering when a single details field is altered`() {
        auditService.record("TRIP_ASSIGNED", "TRIP", "101", "Assigned truck B 1234 XY", "admin", Role.ADMIN)
        auditService.record("HAZARD_REROUTE", "SIMULATOR", "HZ-1", "Flood at Cikampek KM 48", "admin", Role.ADMIN)
        auditService.record("POD_AUDITED", "POD", "55", "VERIFIED confidence=0.96", "driver_1", Role.DRIVER)

        assertTrue(auditService.verifyChain().valid)

        // Tamper with a single character in record #2 details
        val target = store[1]
        target.details = "Flood at Cikampek KM 49"

        val result = auditService.verifyChain()
        assertFalse(result.valid)
        assertEquals(3, result.totalRecordsChecked)
        assertEquals(target.id, result.firstBrokenRecordId)
        assertNotNull(result.failureReason)
    }

    @Test
    fun `detects tampering when actor, action, timestamp, or prevHash is altered`() {
        auditService.record("GEOFENCE_ENTER", "GEOFENCE", "1", "Entered Jakarta Hub", "system", Role.ADMIN)
        auditService.record("THERMAL_EXCURSION", "TELEMETRY", "SIM-04", "Cargo temp 11.4C", "system", Role.ADMIN)
        auditService.record("CARGO_THEFT_RISK", "TELEMETRY", "SIM-04", "Door opened outside hub", "system", Role.ADMIN)

        // 1. Alter actorUsername
        val originalActor = store[1].actorUsername
        store[1].actorUsername = "spoofed_user"
        assertEquals(store[1].id, auditService.verifyChain().firstBrokenRecordId)
        store[1].actorUsername = originalActor
        assertTrue(auditService.verifyChain().valid)

        // 2. Alter action
        val originalAction = store[2].action
        store[2].action = "BENIGN_EVENT"
        assertEquals(store[2].id, auditService.verifyChain().firstBrokenRecordId)
        store[2].action = originalAction
        assertTrue(auditService.verifyChain().valid)

        // 3. Alter createdAt by 1 millisecond
        val originalTs = store[0].createdAt
        store[0].createdAt = originalTs.plusMillis(1)
        assertEquals(store[0].id, auditService.verifyChain().firstBrokenRecordId)
        store[0].createdAt = originalTs
        assertTrue(auditService.verifyChain().valid)

        // 4. Alter prevHash on record #3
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
