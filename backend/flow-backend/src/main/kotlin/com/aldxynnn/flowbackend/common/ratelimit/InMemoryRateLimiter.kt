package com.aldxynnn.flowbackend.common.ratelimit

import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * A named rate-limit policy: at most [capacity] requests per [window] per key.
 */
data class RateLimitRule(
    val name: String,
    val capacity: Int,
    val window: Duration
) {
    init {
        require(capacity > 0) { "Rate limit capacity for '$name' must be positive" }
        require(!window.isNegative && !window.isZero) { "Rate limit window for '$name' must be positive" }
    }
}

data class RateLimitDecision(
    val allowed: Boolean,
    val limit: Int,
    val remaining: Int,
    val retryAfterSeconds: Long
)

/**
 * Lightweight, dependency-free token-bucket rate limiter kept fully in memory.
 *
 * Each (rule, key) pair owns a bucket holding up to `capacity` tokens which refills
 * continuously at `capacity / window`. The key map is bounded: once it grows past
 * [maxKeys], idle (fully refilled) buckets are evicted so a flood of spoofed keys
 * cannot exhaust heap on a free-tier instance.
 */
class InMemoryRateLimiter(
    private val maxKeys: Int = DEFAULT_MAX_KEYS,
    private val nanoClock: () -> Long = System::nanoTime
) {
    private class Bucket(var tokens: Double, var lastRefillNanos: Long)

    private val buckets = ConcurrentHashMap<String, Bucket>()

    fun tryConsume(rule: RateLimitRule, key: String): RateLimitDecision {
        val now = nanoClock()
        val refillPerNano = rule.capacity.toDouble() / rule.window.toNanos().toDouble()
        val bucketKey = "${rule.name}|$key"

        if (buckets.size >= maxKeys) {
            evictIdle(now)
        }

        val bucket = buckets.computeIfAbsent(bucketKey) { Bucket(rule.capacity.toDouble(), now) }
        synchronized(bucket) {
            val elapsed = max(0L, now - bucket.lastRefillNanos)
            bucket.tokens = min(rule.capacity.toDouble(), bucket.tokens + elapsed * refillPerNano)
            bucket.lastRefillNanos = now

            return if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0
                RateLimitDecision(
                    allowed = true,
                    limit = rule.capacity,
                    remaining = bucket.tokens.toInt(),
                    retryAfterSeconds = 0
                )
            } else {
                val nanosUntilToken = (1.0 - bucket.tokens) / refillPerNano
                RateLimitDecision(
                    allowed = false,
                    limit = rule.capacity,
                    remaining = 0,
                    retryAfterSeconds = max(1L, ceil(nanosUntilToken / NANOS_PER_SECOND).toLong())
                )
            }
        }
    }

    fun reset() = buckets.clear()

    internal fun trackedKeys(): Int = buckets.size

    private fun evictIdle(now: Long) {
        // Drop buckets untouched for at least 10 minutes (they would be fully refilled anyway).
        val idleThreshold = Duration.ofMinutes(10).toNanos()
        buckets.entries.removeIf { now - it.value.lastRefillNanos >= idleThreshold }
        if (buckets.size >= maxKeys) {
            // Still saturated (e.g. key flood): fail safe by starting fresh rather than growing unbounded.
            buckets.clear()
        }
    }

    companion object {
        const val DEFAULT_MAX_KEYS = 50_000
        private const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}
