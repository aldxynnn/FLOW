package com.aldxynnn.flow.core.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

data class DrivingSafetyState(
    val safetyScore: Int = 100,
    val harshBrakingTotal: Int = 0,
    val rapidAccelerationTotal: Int = 0,
    val overspeedTotal: Int = 0,
    val currentSpeedKmh: Double = 0.0,
    val sensorActive: Boolean = false,
    val lastEventLabel: String? = null
)

data class SafetyEventDelta(
    val harshBrakingCount: Int = 0,
    val rapidAccelerationCount: Int = 0,
    val overspeedCount: Int = 0,
    val localSafetyScore: Int = 100
) {
    val hasEvents: Boolean
        get() = harshBrakingCount > 0 || rapidAccelerationCount > 0 || overspeedCount > 0
}

/**
 * Pure, framework-independent edge telematics classifier for harsh braking,
 * rapid acceleration, and overspeeding. Formula matches backend `DriverSafetyService` 1:1.
 */
class DrivingSafetyEngine {
    private var harshBrakingTotal = 0
    private var rapidAccelerationTotal = 0
    private var overspeedTotal = 0

    private var pendingHarshBraking = 0
    private var pendingRapidAcceleration = 0
    private var pendingOverspeed = 0

    private var lastHarshBrakeMs = Long.MIN_VALUE
    private var lastRapidAccelMs = Long.MIN_VALUE
    private var lastOverspeedMs = Long.MIN_VALUE

    private var previousSpeedKmh: Double? = null
    private var previousSpeedTimestampMs: Long? = null
    private var currentSpeedKmh = 0.0
    private var sensorActive = false
    private var lastEventLabel: String? = null

    @Synchronized
    fun setSensorActive(active: Boolean): DrivingSafetyState {
        sensorActive = active
        return snapshotLocked()
    }

    /**
     * Evaluates a `Sensor.TYPE_LINEAR_ACCELERATION` sample (m/s^2, gravity removed).
     * Negative longitudinal (Y) spikes indicate harsh braking; positive spikes indicate rapid acceleration.
     */
    @Synchronized
    fun evaluateLinearAcceleration(
        ax: Float,
        ay: Float,
        az: Float,
        timestampMs: Long
    ): DrivingSafetyState {
        if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return snapshotLocked()
        val magnitude = sqrt((ax * ax + ay * ay + az * az).toDouble())
        val longitudinal = ay.toDouble()

        if (magnitude >= HARSH_BRAKE_ACCEL_MS2 && longitudinal <= -HARSH_BRAKE_AXIS_MS2) {
            if (cooldownElapsed(lastHarshBrakeMs, timestampMs, EVENT_COOLDOWN_MS)) {
                lastHarshBrakeMs = timestampMs
                harshBrakingTotal++
                pendingHarshBraking++
                lastEventLabel = "Harsh braking detected"
            }
        } else if (magnitude >= RAPID_ACCEL_MS2 && longitudinal >= RAPID_ACCEL_AXIS_MS2) {
            if (cooldownElapsed(lastRapidAccelMs, timestampMs, EVENT_COOLDOWN_MS)) {
                lastRapidAccelMs = timestampMs
                rapidAccelerationTotal++
                pendingRapidAcceleration++
                lastEventLabel = "Rapid acceleration detected"
            }
        }
        return snapshotLocked()
    }

    /**
     * Evaluates GPS speed in km/h and speed delta against the previous GPS fix.
     * Supports both rapid fixes (0.5–5s) via rate-of-change and normal FusedLocation intervals
     * (5–20s, matching LocationService's 8–15s cadence) via significant net speed swings.
     */
    @Synchronized
    fun evaluateGpsSpeed(speedKmh: Double, timestampMs: Long): DrivingSafetyState {
        if (!speedKmh.isFinite() || speedKmh < 0.0) return snapshotLocked()
        currentSpeedKmh = speedKmh

        if (speedKmh >= OVERSPEED_THRESHOLD_KMH) {
            if (cooldownElapsed(lastOverspeedMs, timestampMs, OVERSPEED_COOLDOWN_MS)) {
                lastOverspeedMs = timestampMs
                overspeedTotal++
                pendingOverspeed++
                lastEventLabel = "Overspeeding (${speedKmh.toInt()} km/h)"
            }
        }

        val prevSpeed = previousSpeedKmh
        val prevTs = previousSpeedTimestampMs
        if (prevSpeed != null && prevTs != null) {
            val dtSec = (timestampMs - prevTs) / 1000.0
            val deltaKmh = speedKmh - prevSpeed
            val isHarshBrake = when {
                dtSec in 0.5..5.0 -> (deltaKmh / dtSec) <= -GPS_HARSH_BRAKE_KMH_PER_SEC
                dtSec > 5.0 && dtSec <= MAX_GPS_DELTA_WINDOW_SEC ->
                    deltaKmh <= -GPS_WINDOW_HARSH_BRAKE_DELTA_KMH
                else -> false
            }
            val isRapidAccel = when {
                dtSec in 0.5..5.0 -> (deltaKmh / dtSec) >= GPS_RAPID_ACCEL_KMH_PER_SEC
                dtSec > 5.0 && dtSec <= MAX_GPS_DELTA_WINDOW_SEC ->
                    deltaKmh >= GPS_WINDOW_RAPID_ACCEL_DELTA_KMH
                else -> false
            }

            if (isHarshBrake) {
                if (cooldownElapsed(lastHarshBrakeMs, timestampMs, EVENT_COOLDOWN_MS)) {
                    lastHarshBrakeMs = timestampMs
                    harshBrakingTotal++
                    pendingHarshBraking++
                    lastEventLabel = "Harsh braking (GPS delta)"
                }
            } else if (isRapidAccel) {
                if (cooldownElapsed(lastRapidAccelMs, timestampMs, EVENT_COOLDOWN_MS)) {
                    lastRapidAccelMs = timestampMs
                    rapidAccelerationTotal++
                    pendingRapidAcceleration++
                    lastEventLabel = "Rapid acceleration (GPS delta)"
                }
            }
        }

        previousSpeedKmh = speedKmh
        previousSpeedTimestampMs = timestampMs
        return snapshotLocked()
    }

    @Synchronized
    fun drainPendingDelta(): SafetyEventDelta {
        val delta = SafetyEventDelta(
            harshBrakingCount = pendingHarshBraking,
            rapidAccelerationCount = pendingRapidAcceleration,
            overspeedCount = pendingOverspeed,
            localSafetyScore = computeScoreLocked()
        )
        pendingHarshBraking = 0
        pendingRapidAcceleration = 0
        pendingOverspeed = 0
        return delta
    }

    /** Re-credits a drained delta if the location upload/enqueue failed before persistence. */
    @Synchronized
    fun recreditPendingDelta(delta: SafetyEventDelta) {
        pendingHarshBraking += delta.harshBrakingCount.coerceAtLeast(0)
        pendingRapidAcceleration += delta.rapidAccelerationCount.coerceAtLeast(0)
        pendingOverspeed += delta.overspeedCount.coerceAtLeast(0)
    }

    @Synchronized
    fun currentState(): DrivingSafetyState = snapshotLocked()

    @Synchronized
    fun reset(): DrivingSafetyState {
        harshBrakingTotal = 0
        rapidAccelerationTotal = 0
        overspeedTotal = 0
        pendingHarshBraking = 0
        pendingRapidAcceleration = 0
        pendingOverspeed = 0
        lastHarshBrakeMs = Long.MIN_VALUE
        lastRapidAccelMs = Long.MIN_VALUE
        lastOverspeedMs = Long.MIN_VALUE
        previousSpeedKmh = null
        previousSpeedTimestampMs = null
        currentSpeedKmh = 0.0
        lastEventLabel = null
        return snapshotLocked()
    }

    private fun computeScoreLocked(): Int {
        val penalty = (harshBrakingTotal * 4) +
            (rapidAccelerationTotal * 3) +
            (overspeedTotal * 5)
        return (100 - penalty).coerceIn(0, 100)
    }

    private fun snapshotLocked(): DrivingSafetyState = DrivingSafetyState(
        safetyScore = computeScoreLocked(),
        harshBrakingTotal = harshBrakingTotal,
        rapidAccelerationTotal = rapidAccelerationTotal,
        overspeedTotal = overspeedTotal,
        currentSpeedKmh = currentSpeedKmh,
        sensorActive = sensorActive,
        lastEventLabel = lastEventLabel
    )

    private fun cooldownElapsed(lastMs: Long, nowMs: Long, cooldownMs: Long): Boolean =
        lastMs == Long.MIN_VALUE || (nowMs - lastMs) >= cooldownMs

    companion object {
        const val HARSH_BRAKE_ACCEL_MS2 = 4.0
        const val HARSH_BRAKE_AXIS_MS2 = 3.2
        const val RAPID_ACCEL_MS2 = 3.8
        const val RAPID_ACCEL_AXIS_MS2 = 3.0
        const val OVERSPEED_THRESHOLD_KMH = 90.0
        const val GPS_HARSH_BRAKE_KMH_PER_SEC = 14.0
        const val GPS_RAPID_ACCEL_KMH_PER_SEC = 12.0
        const val MAX_GPS_DELTA_WINDOW_SEC = 20.0
        const val GPS_WINDOW_HARSH_BRAKE_DELTA_KMH = 35.0
        const val GPS_WINDOW_RAPID_ACCEL_DELTA_KMH = 32.0
        const val EVENT_COOLDOWN_MS = 3_000L
        const val OVERSPEED_COOLDOWN_MS = 10_000L
    }
}

/**
 * On-device Android Edge Telematics monitor using `SensorManager` (`TYPE_LINEAR_ACCELERATION`)
 * plus GPS speed delta to compute a real-time Driver Safety Score locally on the device.
 */
@Singleton
class DrivingSafetyMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) : SensorEventListener {

    private val engine = DrivingSafetyEngine()
    private val _state = MutableStateFlow(DrivingSafetyState())
    val state: StateFlow<DrivingSafetyState> = _state.asStateFlow()

    private var sensorManager: SensorManager? = null
    private var registered = false

    fun start() {
        if (registered) return
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        if (manager != null && sensor != null) {
            sensorManager = manager
            registered = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            _state.value = engine.setSensorActive(registered)
        } else {
            _state.value = engine.setSensorActive(false)
        }
    }

    fun stop() {
        if (registered) {
            sensorManager?.unregisterListener(this)
            registered = false
        }
        _state.value = engine.setSensorActive(false)
    }

    fun reset() {
        _state.value = engine.reset()
    }

    fun onGpsSpeedKmh(speedKmh: Double, timestampMs: Long = System.currentTimeMillis()) {
        _state.value = engine.evaluateGpsSpeed(speedKmh, timestampMs)
    }

    fun drainPendingDelta(): SafetyEventDelta = engine.drainPendingDelta()

    fun recreditPendingDelta(delta: SafetyEventDelta) {
        if (delta.hasEvents) {
            engine.recreditPendingDelta(delta)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_LINEAR_ACCELERATION) return
        if (event.values.size < 3) return
        _state.value = engine.evaluateLinearAcceleration(
            ax = event.values[0],
            ay = event.values[1],
            az = event.values[2],
            timestampMs = System.currentTimeMillis()
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
