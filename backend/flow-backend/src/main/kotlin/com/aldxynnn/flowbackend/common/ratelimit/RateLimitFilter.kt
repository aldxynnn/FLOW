package com.aldxynnn.flowbackend.common.ratelimit

import com.aldxynnn.flowbackend.common.ApiError
import com.fasterxml.jackson.databind.ObjectMapper
import io.micrometer.core.instrument.MeterRegistry
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Instant

/**
 * Per-IP rate limiting for credential endpoints and unauthenticated public/demo endpoints.
 *
 * Registered inside the Spring Security chain (after CORS, before authentication) so 429
 * responses still carry CORS headers. The client IP is `request.remoteAddr`, which the
 * prod profile resolves from trusted proxy headers via `server.forward-headers-strategy`.
 */
class RateLimitFilter(
    private val rateLimits: RateLimitService,
    private val objectMapper: ObjectMapper,
    private val meterRegistry: MeterRegistry? = null
) : OncePerRequestFilter() {

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        !rateLimits.enabled || request.method == "OPTIONS" || ruleFor(request) == null

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val rule = ruleFor(request)
        if (rule == null) {
            filterChain.doFilter(request, response)
            return
        }

        val clientIp = request.remoteAddr ?: "unknown"
        val decision = rateLimits.check(rule, clientIp)
        response.setHeader(HEADER_LIMIT, decision.limit.toString())
        response.setHeader(HEADER_REMAINING, decision.remaining.toString())

        if (decision.allowed) {
            filterChain.doFilter(request, response)
            return
        }

        meterRegistry?.counter("flow.ratelimit.rejected", "rule", rule.name)?.increment()
        response.status = HttpStatus.TOO_MANY_REQUESTS.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.setHeader(HttpHeaders.RETRY_AFTER, decision.retryAfterSeconds.toString())
        val body = ApiError(
            timestamp = Instant.now(),
            status = HttpStatus.TOO_MANY_REQUESTS.value(),
            error = HttpStatus.TOO_MANY_REQUESTS.reasonPhrase,
            code = "RATE_LIMITED",
            message = "Too many requests. Please retry in ${decision.retryAfterSeconds} seconds.",
            path = request.requestURI
        )
        response.writer.write(objectMapper.writeValueAsString(body))
    }

    private fun ruleFor(request: HttpServletRequest): RateLimitRule? {
        val path = request.requestURI.removePrefix(request.contextPath ?: "")
        return when {
            request.method == "POST" && path in AUTH_PATHS -> rateLimits.authPerIp
            PUBLIC_PREFIXES.any { path == it || path.startsWith("$it/") } -> rateLimits.publicPerIp
            else -> null
        }
    }

    companion object {
        const val HEADER_LIMIT = "X-RateLimit-Limit"
        const val HEADER_REMAINING = "X-RateLimit-Remaining"

        private val AUTH_PATHS = setOf("/api/auth/login", "/api/auth/refresh", "/api/auth/logout")

        /** Unauthenticated public, demo, and ephemeral token-signed surfaces. */
        private val PUBLIC_PREFIXES = listOf(
            "/api/health",
            "/api/public",
            "/api/demo",
            "/api/track",
            "/api/driver-bridge/live"
        )
    }
}
