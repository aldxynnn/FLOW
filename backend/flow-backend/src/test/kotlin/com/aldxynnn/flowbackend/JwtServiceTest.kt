package com.aldxynnn.flowbackend

import com.aldxynnn.flowbackend.auth.JwtService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.mock.env.MockEnvironment
import java.nio.charset.StandardCharsets
import java.util.Date

class JwtServiceTest {
    private val secret = "0123456789012345678901234567890123456789012345678901234567890123"

    @Test
    fun `generated token contains username`() {
        val service = JwtService(secret, 60_000)
        val user = User(username = "driver01", passwordHash = "hash", role = Role.DRIVER)
        val token = service.generate(user)
        assertEquals("driver01", service.username(token))
        assertEquals(60L, service.accessExpirationSeconds())
    }

    @Test
    fun `rejects token with non-access type claim`() {
        val service = JwtService(secret, 60_000)
        val key = Keys.hmacShaKeyFor(secret.toByteArray(StandardCharsets.UTF_8))
        val foreignToken = Jwts.builder()
            .subject("driver01")
            .claim("type", "refresh")
            .issuedAt(Date())
            .expiration(Date(System.currentTimeMillis() + 60_000))
            .signWith(key)
            .compact()

        assertThrows(IllegalArgumentException::class.java) {
            service.username(foreignToken)
        }
    }

    @Test
    fun `rejects secret shorter than 32 bytes`() {
        assertThrows(IllegalArgumentException::class.java) {
            JwtService("too-short-secret", 60_000)
        }
    }

    @Test
    fun `rejects placeholder secret in prod profile`() {
        val prodEnv = MockEnvironment().apply { setActiveProfiles("prod") }
        assertThrows(IllegalArgumentException::class.java) {
            JwtService("replace-with-a-random-secret-at-least-32-bytes", 60_000, prodEnv)
        }
    }
}
