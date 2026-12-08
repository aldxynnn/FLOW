package com.aldxynnn.flowbackend.safety

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.Optional

class DriverSafetyServiceTest {

    private fun <T> anyNonNull(type: Class<T>): T {
        Mockito.any(type)
        @Suppress("UNCHECKED_CAST")
        return null as T
    }

    @Test
    fun `claimIdempotencyKey deduplicates retries so safety events are never double counted`() {
        val profileRepo = mock(DriverSafetyProfileRepository::class.java)
        val keyRepo = mock(TelemetryIdempotencyKeyRepository::class.java)
        val userRepo = mock(UserRepository::class.java)
        val broadcaster = mock(OpsEventBroadcaster::class.java)

        `when`(keyRepo.existsById("idem-101")).thenReturn(false)
        `when`(keyRepo.save(anyNonNull(TelemetryIdempotencyKey::class.java))).thenAnswer { it.arguments[0] }

        val service = DriverSafetyService(profileRepo, keyRepo, userRepo, broadcaster)

        assertTrue(service.claimIdempotencyKey("idem-101", "driver1", 10L))
        // Retry with same Idempotency-Key must be rejected
        assertFalse(service.claimIdempotencyKey("idem-101", "driver1", 10L))
        val captor = ArgumentCaptor.forClass(TelemetryIdempotencyKey::class.java)
        verify(keyRepo, times(1)).save(captor.capture())
        assertEquals("idem-101", captor.value.idempotencyKey)
    }

    @Test
    fun `recordTelemetrySafety deducts points deterministically and broadcasts update`() {
        val profileRepo = mock(DriverSafetyProfileRepository::class.java)
        val keyRepo = mock(TelemetryIdempotencyKeyRepository::class.java)
        val userRepo = mock(UserRepository::class.java)
        val broadcaster = mock(OpsEventBroadcaster::class.java)

        val stored = DriverSafetyProfile(driverUsername = "driver1")
        `when`(profileRepo.findById("driver1")).thenReturn(Optional.of(stored))
        `when`(profileRepo.save(anyNonNull(DriverSafetyProfile::class.java))).thenAnswer { it.arguments[0] }

        val service = DriverSafetyService(profileRepo, keyRepo, userRepo, broadcaster)
        val updated = service.recordTelemetrySafety(
            driverUsername = "driver1",
            delta = SafetyTelemetryDelta(
                harshBrakingCount = 2,      // -8
                rapidAccelerationCount = 1, // -3
                overspeedCount = 1          // -5
            )
        )

        assertEquals(84, updated.safetyScore)
        assertEquals("GOOD", updated.rating)
        assertEquals(2, updated.harshBrakingCount)
        assertEquals(1, updated.rapidAccelerationCount)
        assertEquals(1, updated.overspeedCount)
        verify(broadcaster, times(1)).broadcast("driver.safety.updated", updated)
    }

    @Test
    fun `listAllDriverScores merges default 100 scores for drivers without events`() {
        val profileRepo = mock(DriverSafetyProfileRepository::class.java)
        val keyRepo = mock(TelemetryIdempotencyKeyRepository::class.java)
        val userRepo = mock(UserRepository::class.java)
        val broadcaster = mock(OpsEventBroadcaster::class.java)

        `when`(profileRepo.findAllByOrderBySafetyScoreDescDriverUsernameAsc()).thenReturn(
            listOf(DriverSafetyProfile(driverUsername = "driver1", safetyScore = 88, harshBrakingCount = 3))
        )
        `when`(userRepo.findAllByRoleOrderByUsernameAsc(Role.DRIVER)).thenReturn(
            listOf(
                User(id = 1L, username = "driver1", passwordHash = "h", role = Role.DRIVER),
                User(id = 2L, username = "driver2", passwordHash = "h", role = Role.DRIVER)
            )
        )

        val service = DriverSafetyService(profileRepo, keyRepo, userRepo, broadcaster)
        val list = service.listAllDriverScores()
        assertEquals(2, list.size)
        assertEquals("driver2", list[0].driverUsername)
        assertEquals(100, list[0].safetyScore)
        assertEquals("driver1", list[1].driverUsername)
        assertEquals(88, list[1].safetyScore)
    }
}
