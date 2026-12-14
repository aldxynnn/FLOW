package com.aldxynnn.flowbackend.auth

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.UnauthorizedException
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

@Service
class AuthService(
    private val users: UserRepository,
    private val encoder: PasswordEncoder,
    private val jwt: JwtService,
    private val refreshTokens: RefreshTokenRepository,
    private val wsTickets: WebSocketTicketService,
    private val broadcaster: OpsEventBroadcaster,
    private val auditService: AuditService,
    private val meterRegistry: MeterRegistry,
    @Value("\${flow.jwt.refresh-expiration-ms:604800000}") private val refreshExpirationMs: Long
) {
    private val random = SecureRandom()

    @Transactional
    fun login(username: String, password: String, ipAddress: String? = null): LoginResponse {
        val normalized = username.trim()
        val user = users.findByUsername(normalized)
        if (user == null || !user.enabled || !encoder.matches(password, user.passwordHash)) {
            meterRegistry.counter("flow.auth.login.total", "outcome", "failure").increment()
            throw UnauthorizedException("Invalid username or password")
        }

        meterRegistry.counter("flow.auth.login.total", "outcome", "success").increment()
        val rawRefresh = generateRawToken()
        val now = Instant.now()
        refreshTokens.save(
            RefreshToken(
                userId = requireNotNull(user.id),
                tokenHash = sha256Hex(rawRefresh),
                tokenFamily = UUID.randomUUID(),
                expiresAt = now.plusMillis(refreshExpirationMs),
                createdAt = now
            )
        )

        auditService.record(
            action = "AUTH_LOGIN",
            entityType = "USER",
            entityId = user.id?.toString(),
            details = "User logged in",
            actorUsername = user.username,
            actorRole = user.role,
            ipAddress = ipAddress
        )

        return LoginResponse(
            accessToken = jwt.generate(user),
            refreshToken = rawRefresh,
            expiresIn = jwt.accessExpirationSeconds(),
            role = user.role,
            username = user.username
        )
    }

    @Transactional(noRollbackFor = [UnauthorizedException::class])
    fun refresh(rawRefreshToken: String, ipAddress: String? = null): LoginResponse {
        val trimmed = rawRefreshToken.trim()
        val hash = sha256Hex(trimmed)
        val stored = refreshTokens.findForUpdateByTokenHash(hash)
            ?: refreshTokens.findByTokenHash(hash)
            ?: throw UnauthorizedException("Invalid refresh token")

        val now = Instant.now()
        if (stored.revokedAt != null) {
            refreshTokens.revokeAllActiveByTokenFamily(stored.tokenFamily, now)
            val compromisedUser = users.findById(stored.userId).orElse(null)
            if (compromisedUser != null) {
                wsTickets.revokeForUser(compromisedUser.username)
                broadcaster.disconnectUser(compromisedUser.username)
            }
            auditService.record(
                action = "AUTH_REFRESH_REUSE_DETECTED",
                entityType = "USER",
                entityId = stored.userId.toString(),
                details = "Revoked token family ${stored.tokenFamily} due to refresh token reuse",
                actorUsername = compromisedUser?.username ?: "user-${stored.userId}",
                actorRole = compromisedUser?.role,
                ipAddress = ipAddress
            )
            meterRegistry.counter("flow.auth.refresh.total", "outcome", "reuse_detected").increment()
            throw UnauthorizedException("Refresh token reuse detected; session revoked")
        }

        if (stored.expiresAt.isBefore(now)) {
            stored.revokedAt = now
            refreshTokens.save(stored)
            meterRegistry.counter("flow.auth.refresh.total", "outcome", "expired").increment()
            throw UnauthorizedException("Refresh token expired")
        }

        val user = users.findById(stored.userId).orElse(null)
        if (user == null || !user.enabled) {
            refreshTokens.revokeAllActiveByUserId(stored.userId, now)
            meterRegistry.counter("flow.auth.refresh.total", "outcome", "disabled").increment()
            throw UnauthorizedException("User account is disabled")
        }

        val nextRaw = generateRawToken()
        val nextEntity = refreshTokens.save(
            RefreshToken(
                userId = requireNotNull(user.id),
                tokenHash = sha256Hex(nextRaw),
                tokenFamily = stored.tokenFamily,
                expiresAt = now.plusMillis(refreshExpirationMs),
                createdAt = now
            )
        )
        stored.revokedAt = now
        stored.replacedById = nextEntity.id
        refreshTokens.save(stored)

        meterRegistry.counter("flow.auth.refresh.total", "outcome", "success").increment()
        return LoginResponse(
            accessToken = jwt.generate(user),
            refreshToken = nextRaw,
            expiresIn = jwt.accessExpirationSeconds(),
            role = user.role,
            username = user.username
        )
    }

    @Transactional
    fun logout(request: LogoutRequest?, authenticatedUsername: String?, ipAddress: String? = null) {
        val now = Instant.now()
        if (request?.allDevices == true) {
            val username = authenticatedUsername
                ?: throw UnauthorizedException("Authentication is required to log out all devices")
            val user = users.findByUsername(username)
                ?: throw UnauthorizedException("Authenticated user not found")
            revokeAllSessionsForUser(requireNotNull(user.id), user.username)
            auditService.record(
                action = "AUTH_LOGOUT_ALL",
                entityType = "USER",
                entityId = user.id?.toString(),
                details = "User logged out from all devices",
                actorUsername = user.username,
                actorRole = user.role,
                ipAddress = ipAddress
            )
            return
        }

        val rawToken = request?.refreshToken?.trim()
        if (!rawToken.isNullOrBlank()) {
            val stored = refreshTokens.findByTokenHash(sha256Hex(rawToken))
            if (stored != null) {
                refreshTokens.revokeAllActiveByTokenFamily(stored.tokenFamily, now)
                val owner = users.findById(stored.userId).orElse(null)
                if (owner != null) {
                    wsTickets.revokeForUser(owner.username)
                    if (authenticatedUsername == owner.username) {
                        broadcaster.disconnectUser(owner.username)
                    }
                    auditService.record(
                        action = "AUTH_LOGOUT",
                        entityType = "USER",
                        entityId = owner.id?.toString(),
                        details = "User logged out and refresh token family revoked",
                        actorUsername = owner.username,
                        actorRole = owner.role,
                        ipAddress = ipAddress
                    )
                }
            }
            return
        }

        if (authenticatedUsername != null) {
            val user = users.findByUsername(authenticatedUsername)
            if (user != null) {
                revokeAllSessionsForUser(requireNotNull(user.id), user.username)
                auditService.record(
                    action = "AUTH_LOGOUT",
                    entityType = "USER",
                    entityId = user.id?.toString(),
                    details = "User logged out",
                    actorUsername = user.username,
                    actorRole = user.role,
                    ipAddress = ipAddress
                )
            }
        }
    }

    @Transactional
    fun revokeAllSessionsForUser(userId: Long, username: String) {
        refreshTokens.revokeAllActiveByUserId(userId, Instant.now())
        wsTickets.revokeForUser(username)
        broadcaster.disconnectUser(username)
    }

    private fun generateRawToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
