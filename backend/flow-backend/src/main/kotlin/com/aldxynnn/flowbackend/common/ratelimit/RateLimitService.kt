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
    @Value("\${flow.rate-limit.ws-ticket.window-seconds:60}") wsTicketWindowSeconds: Long,
    @Value("\${flow.rate-limit.pod-upload.capacity:20}") podUploadCapacity: Int = 20,
    @Value("\${flow.rate-limit.pod-upload.window-seconds:60}") podUploadWindowSeconds: Long = 60,
    @Value("\${flow.rate-limit.audit-verify.capacity:10}") auditVerifyCapacity: Int = 10,
    @Value("\${flow.rate-limit.audit-verify.window-seconds:60}") auditVerifyWindowSeconds: Long = 60,
    @Value("\${flow.rate-limit.telemetry.capacity:120}") telemetryCapacity: Int = 120,
    @Value("\${flow.rate-limit.telemetry.window-seconds:60}") telemetryWindowSeconds: Long = 60
) {
    private val limiter = InMemoryRateLimiter()

    /** Per-IP limit for credential endpoints (login / refresh / logout). */
    val authPerIp = RateLimitRule("auth-ip", authCapacity, Duration.ofSeconds(authWindowSeconds))

    /** Per-(IP, username) limit for login attempts so one client cannot lock out another user/recruiter. */
    val loginPerUser = RateLimitRule("login-user", loginUserCapacity, Duration.ofSeconds(loginUserWindowSeconds))

    /** Per-IP limit for unauthenticated public endpoints. */
    val publicPerIp = RateLimitRule("public-ip", publicCapacity, Duration.ofSeconds(publicWindowSeconds))

    /** Per-user limit on WebSocket ticket issuance. */
    val wsTicketPerUser = RateLimitRule("ws-ticket-user", wsTicketCapacity, Duration.ofSeconds(wsTicketWindowSeconds))

    /** Per-user limit on POD photo uploads (multipart I/O + optional Vision API). */
    val podUploadPerUser = RateLimitRule("pod-upload-user", podUploadCapacity, Duration.ofSeconds(podUploadWindowSeconds))

    /** Per-user limit on SHA-256 audit chain verification scans. */
    val auditVerifyPerUser = RateLimitRule("audit-verify-user", auditVerifyCapacity, Duration.ofSeconds(auditVerifyWindowSeconds))

    /** Per-user limit on GPS telemetry pings. */
    val telemetryPerUser = RateLimitRule("telemetry-user", telemetryCapacity, Duration.ofSeconds(telemetryWindowSeconds))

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
