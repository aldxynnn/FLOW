package com.aldxynnn.flowbackend.safety

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.websocket.DriverScopedEvent
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

data class DriverSafetyScoreResponse(
    override val driverUsername: String,
    val safetyScore: Int,
    val rating: String,
    val harshBrakingCount: Int,
    val rapidAccelerationCount: Int,
    val overspeedCount: Int,
    val totalTelemetryPings: Long,
    val lastEventAt: Instant?,
    val updatedAt: Instant
) : DriverScopedEvent {
    companion object {
        fun ratingFor(score: Int): String = when {
            score >= 90 -> "EXCELLENT"
            score >= 75 -> "GOOD"
            score >= 60 -> "CAUTION"
            else -> "AT_RISK"
        }

        fun from(profile: DriverSafetyProfile) = DriverSafetyScoreResponse(
            driverUsername = profile.driverUsername,
            safetyScore = profile.safetyScore,
            rating = ratingFor(profile.safetyScore),
            harshBrakingCount = profile.harshBrakingCount,
            rapidAccelerationCount = profile.rapidAccelerationCount,
            overspeedCount = profile.overspeedCount,
            totalTelemetryPings = profile.totalTelemetryPings,
            lastEventAt = profile.lastEventAt,
            updatedAt = profile.updatedAt
        )

        fun defaultFor(username: String, now: Instant = Instant.now()) = DriverSafetyScoreResponse(
            driverUsername = username,
            safetyScore = 100,
            rating = "EXCELLENT",
            harshBrakingCount = 0,
            rapidAccelerationCount = 0,
            overspeedCount = 0,
            totalTelemetryPings = 0L,
            lastEventAt = null,
            updatedAt = now
        )
    }
}

data class SafetyTelemetryDelta(
    val harshBrakingCount: Int = 0,
    val rapidAccelerationCount: Int = 0,
    val overspeedCount: Int = 0
)

/**
 * Tracks idempotent edge telematics safety events per driver and computes
 * a deterministic 0–100 Driver Safety Score.
 */
@Service
class DriverSafetyService(
    private val safetyProfiles: DriverSafetyProfileRepository,
    private val idempotencyKeys: TelemetryIdempotencyKeyRepository,
    private val users: UserRepository,
    private val broadcaster: OpsEventBroadcaster
) {
    private val recentKeysCache: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    /**
     * Atomically claims an idempotency key. Returns `true` if this is the first time
     * the key has been seen, or `false` if it is a duplicate retry.
     */
    @Transactional
    fun claimIdempotencyKey(rawKey: String?, driverUsername: String, tripId: Long, now: Instant = Instant.now()): Boolean {
        val cleanKey = rawKey?.trim()?.takeIf { it.isNotEmpty() }?.take(128) ?: return true
        if (cleanKey in recentKeysCache) {
            return false
        }
        if (idempotencyKeys.existsById(cleanKey)) {
            cacheKey(cleanKey)
            return false
        }
        idempotencyKeys.save(
            TelemetryIdempotencyKey(
                idempotencyKey = cleanKey,
                driverUsername = driverUsername,
                tripId = tripId,
                createdAt = now
            )
        )
        cacheKey(cleanKey)
        return true
    }

    @Transactional
    fun recordTelemetrySafety(
        driverUsername: String,
        delta: SafetyTelemetryDelta,
        now: Instant = Instant.now()
    ): DriverSafetyScoreResponse {
        val harsh = delta.harshBrakingCount.coerceIn(0, MAX_EVENTS_PER_PING)
        val accel = delta.rapidAccelerationCount.coerceIn(0, MAX_EVENTS_PER_PING)
        val overspeed = delta.overspeedCount.coerceIn(0, MAX_EVENTS_PER_PING)

        val profile = safetyProfiles.findById(driverUsername).orElseGet {
            DriverSafetyProfile(driverUsername = driverUsername, updatedAt = now)
        }

        profile.totalTelemetryPings += 1L
        profile.harshBrakingCount += harsh
        profile.rapidAccelerationCount += accel
        profile.overspeedCount += overspeed
        if (harsh > 0 || accel > 0 || overspeed > 0) {
            profile.lastEventAt = now
        }
        profile.safetyScore = computeScore(
            harshBrakingCount = profile.harshBrakingCount,
            rapidAccelerationCount = profile.rapidAccelerationCount,
            overspeedCount = profile.overspeedCount,
            totalPings = profile.totalTelemetryPings
        )
        profile.updatedAt = now

        val saved = safetyProfiles.save(profile)
        val response = DriverSafetyScoreResponse.from(saved)
        if (harsh > 0 || accel > 0 || overspeed > 0) {
            broadcaster.broadcast("driver.safety.updated", response)
        }
        return response
    }

    @Transactional(readOnly = true)
    fun listAllDriverScores(): List<DriverSafetyScoreResponse> {
        val existingByUser = safetyProfiles.findAllByOrderBySafetyScoreDescDriverUsernameAsc()
            .associateBy { it.driverUsername }
        val drivers = users.findAllByRoleOrderByUsernameAsc(Role.DRIVER)
        val now = Instant.now()
        val combined = LinkedHashMap<String, DriverSafetyScoreResponse>()

        drivers.forEach { driver ->
            val profile = existingByUser[driver.username]
            combined[driver.username] = if (profile != null) {
                DriverSafetyScoreResponse.from(profile)
            } else {
                DriverSafetyScoreResponse.defaultFor(driver.username, now)
            }
        }
        existingByUser.forEach { (username, profile) ->
            combined.putIfAbsent(username, DriverSafetyScoreResponse.from(profile))
        }
        return combined.values.sortedWith(
            compareByDescending<DriverSafetyScoreResponse> { it.safetyScore }
                .thenBy { it.driverUsername }
        )
    }

    @Transactional(readOnly = true)
    fun getScoreForDriver(username: String): DriverSafetyScoreResponse =
        safetyProfiles.findById(username)
            .map(DriverSafetyScoreResponse::from)
            .orElseGet { DriverSafetyScoreResponse.defaultFor(username) }

    private fun cacheKey(key: String) {
        if (recentKeysCache.size >= MAX_KEY_CACHE_SIZE) {
            recentKeysCache.clear()
        }
        recentKeysCache.add(key)
    }

    companion object {
        private const val MAX_EVENTS_PER_PING = 25
        private const val MAX_KEY_CACHE_SIZE = 10_000

        /**
         * Pure deterministic score formula shared with Android's on-device `DrivingSafetyMonitor`.
         */
        fun computeScore(
            harshBrakingCount: Int,
            rapidAccelerationCount: Int,
            overspeedCount: Int,
            totalPings: Long = 0L
        ): Int {
            val penalty = (harshBrakingCount.coerceAtLeast(0) * 4) +
                (rapidAccelerationCount.coerceAtLeast(0) * 3) +
                (overspeedCount.coerceAtLeast(0) * 5)
            val recovery = (totalPings.coerceAtLeast(0L) / 25L).toInt().coerceAtMost(15)
            return (100 - penalty + recovery).coerceIn(0, 100)
        }
    }
}
