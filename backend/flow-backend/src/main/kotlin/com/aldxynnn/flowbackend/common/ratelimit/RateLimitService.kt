package com.aldxynnn.flowbackend.common.ratelimit

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Duration

class RateLimitExceededException(
    val retryAfterSeconds: Long,
    message: String = "Too many requests. Please retry in $retryAfterSeconds seconds."
) : RuntimeException(message)

/**
 * Central rate-limit policy registry. All limits are configurable through
 * `FLOW_RATE_LIMIT_*` environment variables (see `.env.example`).
 */
@Component
class RateLimitService(
    @Value("\${flow.rate-limit.enabled:true}") val enabled: Boolean,
    @Value("\${flow.rate-limit.auth.capacity:20}") authCapacity: Int,
    @Value("\${flow.rate-limit.auth.window-seconds:60}") authWindowSeconds: Long,
    @Value("\${flow.rate-limit.login-user.capacity:10}") loginUserCapacity: Int,
    @Value("\${flow.rate-limit.login-user.window-seconds:300}") loginUserWindowSeconds: Long,
    @Value("\${flow.rate-limit.public.capacity:120}") publicCapacity: Int,
    @Value("\${flow.rate-limit.public.window-seconds:60}") publicWindowSeconds: Long,
    @Value("\${flow.rate-limit.ws-ticket.capacity:30}") wsTicketCapacity: Int,
    @Value("\${flow.rate-limit.ws-ticket.window-seconds:60}") wsTicketWindowSeconds: Long
) {
    private val limiter = InMemoryRateLimiter()

    /** Per-IP limit for credential endpoints (login / refresh / logout). */
    val authPerIp = RateLimitRule("auth-ip", authCapacity, Duration.ofSeconds(authWindowSeconds))

    /** Per-username limit for login attempts (slows credential stuffing across rotating IPs). */
    val loginPerUser = RateLimitRule("login-user", loginUserCapacity, Duration.ofSeconds(loginUserWindowSeconds))

    /** Per-IP limit for unauthenticated public / demo endpoints. */
    val publicPerIp = RateLimitRule("public-ip", publicCapacity, Duration.ofSeconds(publicWindowSeconds))

    /** Per-user limit on WebSocket ticket issuance. */
    val wsTicketPerUser = RateLimitRule("ws-ticket-user", wsTicketCapacity, Duration.ofSeconds(wsTicketWindowSeconds))

    fun check(rule: RateLimitRule, key: String): RateLimitDecision =
        if (!enabled) {
            RateLimitDecision(allowed = true, limit = rule.capacity, remaining = rule.capacity, retryAfterSeconds = 0)
        } else {
            limiter.tryConsume(rule, key)
        }

    /** Throws [RateLimitExceededException] when the key exceeded its budget. */
    fun enforce(rule: RateLimitRule, key: String) {
        val decision = check(rule, key)
        if (!decision.allowed) {
            throw RateLimitExceededException(decision.retryAfterSeconds)
        }
    }

    fun reset() = limiter.reset()
}
