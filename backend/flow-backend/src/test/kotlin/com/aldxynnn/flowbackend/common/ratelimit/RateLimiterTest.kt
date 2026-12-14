package com.aldxynnn.flowbackend.common.ratelimit

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicLong

class RateLimiterTest {

    @Test
    fun `token bucket allows up to capacity then rejects until refill`() {
        val clock = AtomicLong(1_000_000_000L)
        val limiter = InMemoryRateLimiter(nanoClock = { clock.get() })
        val rule = RateLimitRule("test", capacity = 2, window = Duration.ofSeconds(10))

        val first = limiter.tryConsume(rule, "10.0.0.1")
        assertTrue(first.allowed)
        assertEquals(1, first.remaining)

        val second = limiter.tryConsume(rule, "10.0.0.1")
        assertTrue(second.allowed)
        assertEquals(0, second.remaining)

        val third = limiter.tryConsume(rule, "10.0.0.1")
        assertFalse(third.allowed)
        assertTrue(third.retryAfterSeconds >= 1)

        // Advance clock by 5 seconds -> 1 token refilled (capacity 2 / 10s = 0.2 tokens/s)
        clock.addAndGet(Duration.ofSeconds(5).toNanos())
        val fourth = limiter.tryConsume(rule, "10.0.0.1")
        assertTrue(fourth.allowed)
    }

    @Test
    fun `rate limit filter returns 429 JSON error with Retry-After on auth flood`() {
        val service = RateLimitService(
            enabled = true,
            authCapacity = 2,
            authWindowSeconds = 60,
            loginUserCapacity = 10,
            loginUserWindowSeconds = 300,
            publicCapacity = 5,
            publicWindowSeconds = 60,
            wsTicketCapacity = 10,
            wsTicketWindowSeconds = 60
        )
        val mapper = ObjectMapper().registerModule(JavaTimeModule())
        val filter = RateLimitFilter(service, mapper)

        repeat(2) {
            val req = MockHttpServletRequest("POST", "/api/auth/login").apply { remoteAddr = "192.0.2.10" }
            val res = MockHttpServletResponse()
            filter.doFilter(req, res, MockFilterChain())
            assertEquals(200, res.status)
            assertEquals("2", res.getHeader(RateLimitFilter.HEADER_LIMIT))
        }

        val blockedReq = MockHttpServletRequest("POST", "/api/auth/login").apply { remoteAddr = "192.0.2.10" }
        val blockedRes = MockHttpServletResponse()
        filter.doFilter(blockedReq, blockedRes, MockFilterChain())

        assertEquals(429, blockedRes.status)
        assertTrue(blockedRes.getHeader("Retry-After")!!.toLong() >= 1)
        assertTrue(blockedRes.contentAsString.contains("RATE_LIMITED"))

        // Different IP is unaffected
        val otherReq = MockHttpServletRequest("POST", "/api/auth/login").apply { remoteAddr = "192.0.2.11" }
        val otherRes = MockHttpServletResponse()
        filter.doFilter(otherReq, otherRes, MockFilterChain())
        assertEquals(200, otherRes.status)

        // Public customer tracking links are also rate-limited under publicPerIp
        val trackReq = MockHttpServletRequest("GET", "/api/public/track/sample-token").apply {
            remoteAddr = "192.0.2.20"
        }
        val trackRes = MockHttpServletResponse()
        filter.doFilter(trackReq, trackRes, MockFilterChain())
        assertEquals(200, trackRes.status)
        assertEquals("5", trackRes.getHeader(RateLimitFilter.HEADER_LIMIT))
    }

    @Test
    fun `LRU eviction under key flood preserves recently exhausted offender buckets`() {
        val clock = AtomicLong(1_000_000_000L)
        val limiter = InMemoryRateLimiter(maxKeys = 8, nanoClock = { clock.get() })
        val rule = RateLimitRule("auth-ip", capacity = 1, window = Duration.ofMinutes(1))

        // Populate 7 older benign keys
        repeat(7) { i ->
            clock.addAndGet(1_000L)
            assertTrue(limiter.tryConsume(rule, "benign-$i").allowed)
        }

        // Offender exhausts its bucket most recently
        clock.addAndGet(1_000L)
        assertTrue(limiter.tryConsume(rule, "offender-ip").allowed)
        assertFalse(limiter.tryConsume(rule, "offender-ip").allowed)

        // Flooding new keys triggers bounded LRU eviction of oldest keys, NOT a global clear
        clock.addAndGet(1_000L)
        assertTrue(limiter.tryConsume(rule, "flood-new-1").allowed)
        assertTrue(limiter.trackedKeys() <= 8)

        // Offender must still be blocked
        assertFalse(limiter.tryConsume(rule, "offender-ip").allowed)
    }
}
