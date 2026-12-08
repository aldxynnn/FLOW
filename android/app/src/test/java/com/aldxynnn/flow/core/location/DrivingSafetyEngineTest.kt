package com.aldxynnn.flow.core.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrivingSafetyEngineTest {

    @Test
    fun `detects harsh braking, rapid acceleration, and overspeeding with cooldown debounce`() {
        val engine = DrivingSafetyEngine()

        // 1. Harsh braking (-4.6 m/s^2 longitudinal)
        val afterBrake = engine.evaluateLinearAcceleration(0.2f, -4.6f, 0.1f, 1_000L)
        assertEquals(1, afterBrake.harshBrakingTotal)
        assertEquals(96, afterBrake.safetyScore)

        // Duplicate sample within 3s cooldown must NOT double-count
        val debouncedBrake = engine.evaluateLinearAcceleration(0.1f, -5.0f, 0.0f, 2_000L)
        assertEquals(1, debouncedBrake.harshBrakingTotal)

        // 2. Rapid acceleration (+4.2 m/s^2 longitudinal)
        val afterAccel = engine.evaluateLinearAcceleration(0.1f, 4.2f, 0.0f, 5_000L)
        assertEquals(1, afterAccel.rapidAccelerationTotal)
        assertEquals(93, afterAccel.safetyScore)

        // 3. Overspeeding (98 km/h >= 90 km/h)
        val afterOverspeed = engine.evaluateGpsSpeed(98.0, 6_000L)
        assertEquals(1, afterOverspeed.overspeedTotal)
        assertEquals(88, afterOverspeed.safetyScore)

        // Drain pending events for sync payload
        val delta = engine.drainPendingDelta()
        assertTrue(delta.hasEvents)
        assertEquals(1, delta.harshBrakingCount)
        assertEquals(1, delta.rapidAccelerationCount)
        assertEquals(1, delta.overspeedCount)
        assertEquals(88, delta.localSafetyScore)

        // Second drain without new events must be empty
        val secondDrain = engine.drainPendingDelta()
        assertFalse(secondDrain.hasEvents)
        assertEquals(0, secondDrain.harshBrakingCount)
    }

    @Test
    fun `detects harsh braking from GPS speed drop delta when accelerometer is absent`() {
        val engine = DrivingSafetyEngine()
        engine.evaluateGpsSpeed(72.0, 10_000L)
        // Dropped 36 km/h in 2 seconds -> -18 km/h/s <= -14 km/h/s threshold
        val state = engine.evaluateGpsSpeed(36.0, 12_000L)
        assertEquals(1, state.harshBrakingTotal)
        assertEquals(96, state.safetyScore)
    }
}
