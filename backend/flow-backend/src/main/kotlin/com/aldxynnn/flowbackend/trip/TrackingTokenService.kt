package com.aldxynnn.flowbackend.trip

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Generates and verifies signed, unguessable URL-safe tracking tokens for
 * public customer live-tracking links (`/track/{token}`).
 *
 * Format: `<24-byte-random-base64url>.<16-byte-hmac-sha256-base64url>` (~55 chars).
 */
@Service
class TrackingTokenService(
    @Value("\${flow.jwt.secret}") secret: String,
    @Value("\${flow.tracking.token-ttl-hours:168}") private val defaultTtlHours: Long = 168L
) {
    private val keySpec = SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), HMAC_ALGORITHM)
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    fun generateToken(): String {
        val nonce = ByteArray(24)
        random.nextBytes(nonce)
        val nonceEncoded = encoder.encodeToString(nonce)
        val signature = sign(nonceEncoded)
        return "$nonceEncoded.$signature"
    }

    fun defaultExpiry(from: Instant = Instant.now()): Instant =
        from.plus(defaultTtlHours.coerceAtLeast(1L), ChronoUnit.HOURS)

    fun isSignatureValid(token: String?): Boolean {
        if (token.isNullOrBlank() || token.length > MAX_TOKEN_LENGTH) return false
        val dotIndex = token.indexOf('.')
        if (dotIndex <= 0 || dotIndex != token.lastIndexOf('.') || dotIndex == token.length - 1) {
            return false
        }
        val noncePart = token.substring(0, dotIndex)
        val providedSig = token.substring(dotIndex + 1)
        if (noncePart.length < 16 || providedSig.length < 16) return false

        val expectedSig = sign(noncePart)
        return MessageDigest.isEqual(
            expectedSig.toByteArray(StandardCharsets.UTF_8),
            providedSig.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun sign(payload: String): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(keySpec)
        val digest = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return encoder.encodeToString(digest.copyOf(16))
    }

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val MAX_TOKEN_LENGTH = 96
    }
}
