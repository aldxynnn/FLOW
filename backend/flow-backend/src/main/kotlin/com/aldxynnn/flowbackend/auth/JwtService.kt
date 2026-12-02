package com.aldxynnn.flowbackend.auth

import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.stereotype.Service
import java.nio.charset.StandardCharsets
import java.util.Date
import java.util.UUID

@Service
class JwtService @Autowired constructor(
    @Value("\${flow.jwt.secret}") secret: String,
    @Value("\${flow.jwt.expiration-ms}") private val expirationMs: Long,
    environment: Environment?
) {
    constructor(secret: String, expirationMs: Long) : this(secret, expirationMs, null)

    private val key = run {
        val trimmed = secret.trim()
        require(trimmed.isNotEmpty()) { "JWT_SECRET must be configured" }
        val bytes = trimmed.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size >= 32) { "JWT_SECRET must be at least 32 bytes" }
        if (environment?.acceptsProfiles(Profiles.of("prod")) == true) {
            val lower = trimmed.lowercase()
            require(
                !lower.contains("change-me") &&
                    !lower.contains("replace-with") &&
                    !lower.contains("local-dev")
            ) {
                "Production JWT_SECRET must not use a development or placeholder value"
            }
        }
        Keys.hmacShaKeyFor(bytes)
    }

    fun generate(user: User): String = Jwts.builder()
        .id(UUID.randomUUID().toString())
        .subject(user.username)
        .claim("role", user.role.name)
        .claim("type", ACCESS_TOKEN_TYPE)
        .issuedAt(Date())
        .expiration(Date(System.currentTimeMillis() + expirationMs))
        .signWith(key)
        .compact()

    fun username(token: String): String {
        val payload = Jwts.parser()
            .verifyWith(key)
            .build()
            .parseSignedClaims(token)
            .payload

        val tokenType = payload["type"] as? String
        require(tokenType == null || tokenType == ACCESS_TOKEN_TYPE) { "Invalid token type" }
        return payload.subject
    }

    fun accessExpirationSeconds(): Long = (expirationMs / 1000L).coerceAtLeast(1L)

    companion object {
        const val ACCESS_TOKEN_TYPE = "access"
    }
}
