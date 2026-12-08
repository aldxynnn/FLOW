package com.aldxynnn.flowbackend.bridge

import com.aldxynnn.flowbackend.common.GoneException
import com.aldxynnn.flowbackend.common.UnauthorizedException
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

data class IssuedBridgeToken(
    val token: String,
    val expiresAt: Instant
)

data class ValidatedBridgeToken(
    val sessionId: String,
    val expiresAt: Instant
)

/**
 * Generates and verifies short-lived HMAC-SHA256 signed pairing tokens (default TTL 30 minutes)
 * for the Instant Phone-as-a-Truck QR Bridge (`/driver-live/{token}`).
 *
 * Format: `<base64url(sessionId|expiresAtEpochSec|nonceHex)>.<base64url(hmacSha256)>`
 */
@Service
class DriverBridgeTokenService(
    @Value("\${flow.jwt.secret}") secret: String,
    @Value("\${flow.bridge.token-ttl-minutes:30}") private val tokenTtlMinutes: Long = 30L
) {
    private val keySpec = SecretKeySpec(
        "driver-bridge:$secret".toByteArray(StandardCharsets.UTF_8),
        HMAC_ALGORITHM
    )
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun issueToken(sessionId: String, now: Instant = Instant.now()): IssuedBridgeToken {
        require(sessionId.isNotBlank() && !sessionId.contains('|')) { "Invalid bridge session ID" }
        val expiresAt = now.plus(tokenTtlMinutes.coerceIn(1L, 120L), ChronoUnit.MINUTES)
        val nonceBytes = ByteArray(12)
        random.nextBytes(nonceBytes)
        val nonceHex = nonceBytes.joinToString("") { "%02x".format(it) }
        val payloadRaw = "$sessionId|${expiresAt.epochSecond}|$nonceHex"
        val payloadEncoded = encoder.encodeToString(payloadRaw.toByteArray(StandardCharsets.UTF_8))
        val signature = sign(payloadEncoded)
        return IssuedBridgeToken(
            token = "$payloadEncoded.$signature",
            expiresAt = expiresAt
        )
    }

    /**
     * Strictly validates the ephemeral bridge token signature and expiry.
     * Throws [UnauthorizedException] for malformed/tampered tokens and [GoneException] for expired tokens.
     */
    fun validateToken(token: String?, now: Instant = Instant.now()): ValidatedBridgeToken {
        if (token.isNullOrBlank() || token.length > MAX_TOKEN_LENGTH) {
            throw UnauthorizedException("Invalid or missing driver bridge token")
        }
        val dotIndex = token.indexOf('.')
        if (dotIndex <= 0 || dotIndex != token.lastIndexOf('.') || dotIndex == token.length - 1) {
            throw UnauthorizedException("Malformed driver bridge token")
        }

        val payloadEncoded = token.substring(0, dotIndex)
        val providedSig = token.substring(dotIndex + 1)
        val expectedSig = sign(payloadEncoded)
        val signatureMatches = MessageDigest.isEqual(
            expectedSig.toByteArray(StandardCharsets.UTF_8),
            providedSig.toByteArray(StandardCharsets.UTF_8)
        )
        if (!signatureMatches) {
            throw UnauthorizedException("Invalid driver bridge token signature")
        }

        val payloadRaw = runCatching {
            String(decoder.decode(payloadEncoded), StandardCharsets.UTF_8)
        }.getOrElse {
            throw UnauthorizedException("Unable to decode driver bridge token")
        }

        val parts = payloadRaw.split('|')
        if (parts.size != 3 || parts[0].isBlank()) {
            throw UnauthorizedException("Corrupted driver bridge token payload")
        }
        val sessionId = parts[0]
        val expiresAtEpochSec = parts[1].toLongOrNull()
            ?: throw UnauthorizedException("Invalid driver bridge token expiry")
        val expiresAt = Instant.ofEpochSecond(expiresAtEpochSec)

        if (!expiresAt.isAfter(now)) {
            throw GoneException("Driver bridge pairing token has expired. Generate a new QR code in the Operations Console.")
        }

        return ValidatedBridgeToken(sessionId = sessionId, expiresAt = expiresAt)
    }

    private fun sign(payload: String): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(keySpec)
        val digest = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return encoder.encodeToString(digest.copyOf(24))
    }

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val MAX_TOKEN_LENGTH = 256
    }
}
