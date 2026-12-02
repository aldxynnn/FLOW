package com.aldxynnn.flowbackend.auth

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

data class WsTicketEntry(
    val username: String,
    val role: Role,
    val expiresAt: Instant
)

@Service
class WebSocketTicketService(
    @Value("\${flow.websocket.ticket-expiration-ms:30000}") private val ticketExpirationMs: Long
) {
    private val random = SecureRandom()
    private val tickets = ConcurrentHashMap<String, WsTicketEntry>()

    fun issue(username: String, role: Role): WsTicketResponse {
        val now = Instant.now()
        cleanupExpired(now)

        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        val ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val expiresAt = now.plusMillis(ticketExpirationMs)
        tickets[ticket] = WsTicketEntry(username = username, role = role, expiresAt = expiresAt)

        return WsTicketResponse(
            ticket = ticket,
            expiresIn = (ticketExpirationMs / 1000L).coerceAtLeast(1L)
        )
    }

    fun consume(ticket: String): WsTicketEntry? {
        val entry = tickets.remove(ticket) ?: return null
        return if (entry.expiresAt.isBefore(Instant.now())) null else entry
    }

    fun revokeForUser(username: String) {
        tickets.entries.removeIf { it.value.username == username }
    }

    private fun cleanupExpired(now: Instant) {
        if (tickets.size > 256) {
            tickets.entries.removeIf { it.value.expiresAt.isBefore(now) }
        }
    }
}
