package com.aldxynnn.flowbackend.bridge

import com.aldxynnn.flowbackend.common.GoneException
import com.aldxynnn.flowbackend.common.UnauthorizedException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class DriverBridgeTokenServiceTest {

    private val secret = "test-bridge-hmac-secret-key-at-least-32-chars"
    private val service = DriverBridgeTokenService(secret = secret, tokenTtlMinutes = 30L)

    @Test
    fun `issues signed token with 30-minute TTL and validates cleanly`() {
        val now = Instant.parse("2026-04-10T10:00:00Z")
        val issued = service.issueToken("BRG-01-ABC123", now)

        assertEquals(now.plus(30, ChronoUnit.MINUTES), issued.expiresAt)
        assertTrue(issued.token.contains('.'))

        val validated = service.validateToken(issued.token, now.plus(10, ChronoUnit.MINUTES))
        assertEquals("BRG-01-ABC123", validated.sessionId)
        assertEquals(issued.expiresAt, validated.expiresAt)
    }

    @Test
    fun `rejects expired bridge token with GoneException`() {
        val now = Instant.parse("2026-04-10T10:00:00Z")
        val issued = service.issueToken("BRG-02-EXP999", now)

        assertThrows(GoneException::class.java) {
            service.validateToken(issued.token, now.plus(30, ChronoUnit.MINUTES))
        }
        assertThrows(GoneException::class.java) {
            service.validateToken(issued.token, now.plus(35, ChronoUnit.MINUTES))
        }
    }

    @Test
    fun `rejects tampered or malformed bridge tokens with UnauthorizedException`() {
        val now = Instant.parse("2026-04-10T10:00:00Z")
        val issued = service.issueToken("BRG-03-TAMPER", now)

        // Flip a character in the signature
        val tampered = issued.token.dropLast(1) + if (issued.token.last() == 'a') 'b' else 'a'
        assertThrows(UnauthorizedException::class.java) {
            service.validateToken(tampered, now.plusSeconds(5))
        }

        // Token signed with a different secret must fail
        val otherService = DriverBridgeTokenService(secret = "completely-different-secret-key-32-chars")
        val foreignToken = otherService.issueToken("BRG-03-TAMPER", now).token
        assertThrows(UnauthorizedException::class.java) {
            service.validateToken(foreignToken, now.plusSeconds(5))
        }

        // Blank and malformed tokens
        assertThrows(UnauthorizedException::class.java) { service.validateToken("", now) }
        assertThrows(UnauthorizedException::class.java) { service.validateToken("not-a-valid-token", now) }
        assertThrows(UnauthorizedException::class.java) { service.validateToken("a.b.c", now) }
    }
}
