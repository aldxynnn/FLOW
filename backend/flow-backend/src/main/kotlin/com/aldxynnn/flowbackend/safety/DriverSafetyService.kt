package com.aldxynnn.flowbackend.safety

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.common.runAfterCommit
import com.aldxynnn.flowbackend.websocket.DriverScopedEvent
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.sql.Timestamp
import java.time.Instant
import java.time.temporal.ChronoUnit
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
 * a deterministic 0–100 Driver Safety Score (formula aligned 1:1 with Android DrivingSafetyEngine).
 */
@Service
class DriverSafetyService @Autowired constructor(
    private val safetyProfiles: DriverSafetyProfileRepository,
    private val idempotencyKeys: TelemetryIdempotencyKeyRepository,
    private val users: UserRepository,
    private val broadcaster: OpsEventBroadcaster,
    private val jdbcTemplate: JdbcTemplate? = null
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val recentKeysCache: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    /**
     * Atomically claims an idempotency key. Returns `true` if this is the first time
     * the key has been seen, or `false` if it is a duplicate retry.
     *
     * The in-memory fast-path cache is only populated in `afterCommit` so rolled-back
     * transactions never poison legitimate retries from Android SyncWorker.
     */
    @Transactional
    fun claimIdempotencyKey(rawKey: String?, driverUsername: String, tripId: Long, now: Instant = Instant.now()): Boolean {
        val cleanKey = rawKey?.trim()?.takeIf { it.isNotEmpty() }?.take(128) ?: return true
        if (cleanKey in recentKeysCache) {
            return false
        }

        if (jdbcTemplate != null) {
            val inserted = jdbcTemplate.update(
                """
                INSERT INTO telemetry_idempotency_keys (idempotency_key, driver_username, trip_id, created_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING
                """.trimIndent(),
                cleanKey,
                driverUsername,
                tripId,
                Timestamp.from(now)
            )
            if (inserted == 0) {
                cacheKey(cleanKey)
                return false
            }
            runAfterCommit { cacheKey(cleanKey) }
            return true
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
        runAfterCommit { cacheKey(cleanKey) }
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

        if (jdbcTemplate != null) {
            jdbcTemplate.update(
                """
                INSERT INTO driver_safety_profiles (
                    driver_username, safety_score, harsh_braking_count, rapid_acceleration_count,
                    overspeed_count, total_telemetry_pings, updated_at
                )
                VALUES (?, 100, 0, 0, 0, 0, ?)
                ON CONFLICT (driver_username) DO NOTHING
                """.trimIndent(),
                driverUsername,
                Timestamp.from(now)
            )
        }

        val profile = safetyProfiles.findForUpdateByDriverUsername(driverUsername)
            ?: safetyProfiles.findById(driverUsername).orElseGet {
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
            overspeedCount = profile.overspeedCount
        )
        profile.updatedAt = now

        val saved = safetyProfiles.save(profile)
        val response = DriverSafetyScoreResponse.from(saved)
        if (harsh > 0 || accel > 0 || overspeed > 0 || saved.totalTelemetryPings == 1L) {
            runAfterCommit { broadcaster.broadcast("driver.safety.updated", response) }
        }
        return response
    }

    @Transactional(readOnly = true)
    fun getScoreForDriver(driverUsername: String): DriverSafetyScoreResponse =
        safetyProfiles.findById(driverUsername)
            .map(DriverSafetyScoreResponse::from)
            .orElseGet { DriverSafetyScoreResponse.defaultFor(driverUsername) }

    @Transactional(readOnly = true)
    fun listAllDriverScores(): List<DriverSafetyScoreResponse> =
        listDriverScoresFor(users.findAllByRoleOrderByUsernameAsc(Role.DRIVER))

    @Transactional(readOnly = true)
    fun listDriverScoresFor(drivers: List<User>): List<DriverSafetyScoreResponse> {
        val byUsername = safetyProfiles.findAllByOrderBySafetyScoreDescDriverUsernameAsc()
            .associateBy { it.driverUsername }
        val now = Instant.now()
        return drivers.map { driver ->
            byUsername[driver.username]?.let(DriverSafetyScoreResponse::from)
                ?: DriverSafetyScoreResponse.defaultFor(driver.username, now)
        }.sortedWith(compareByDescending<DriverSafetyScoreResponse> { it.safetyScore }.thenBy { it.driverUsername })
    }

    @Scheduled(fixedDelayString = "\${flow.telemetry.idempotency-prune-ms:3600000}")
    @Transactional
    fun pruneExpiredIdempotencyKeysScheduled() {
        pruneExpiredIdempotencyKeys(Instant.now())
    }

    @Transactional
    fun pruneExpiredIdempotencyKeys(now: Instant = Instant.now()): Int {
        val cutoff = now.minus(IDEMPOTENCY_TTL_DAYS, ChronoUnit.DAYS)
        val deleted = idempotencyKeys.deleteOlderThan(cutoff)
        if (deleted > 0) {
            recentKeysCache.clear()
            log.info("Pruned {} expired telemetry idempotency keys older than {}", deleted, cutoff)
        }
        return deleted
    }

    private fun cacheKey(key: String) {
        if (recentKeysCache.size >= MAX_CACHED_KEYS) {
            recentKeysCache.clear()
        }
        recentKeysCache += key
    }

    companion object {
        private const val MAX_CACHED_KEYS = 20_000
        private const val MAX_EVENTS_PER_PING = 10
        private const val IDEMPOTENCY_TTL_DAYS = 7L

        /**
         * Deterministic safety score formula matching Android `DrivingSafetyEngine`:
         * `100 - (harshBraking * 4 + rapidAcceleration * 3 + overspeed * 5)` clamped to 0..100.
         */
        fun computeScore(
            harshBrakingCount: Int,
            rapidAccelerationCount: Int,
            overspeedCount: Int
        ): Int {
            val penalty = (harshBrakingCount * 4) +
                (rapidAccelerationCount * 3) +
                (overspeedCount * 5)
            return (100 - penalty).coerceIn(0, 100)
        }
    }
}
