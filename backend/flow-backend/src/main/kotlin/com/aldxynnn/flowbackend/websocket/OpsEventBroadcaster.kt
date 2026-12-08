package com.aldxynnn.flowbackend.websocket

import com.aldxynnn.flowbackend.auth.Role
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator
import java.util.concurrent.ConcurrentHashMap

data class OpsEvent(
    val type: String,
    val data: Any
)

@Component
class OpsEventBroadcaster(
    private val mapper: ObjectMapper
) {

    private val log = LoggerFactory.getLogger(javaClass)

    private val sessions = ConcurrentHashMap<String, WebSocketSession>()

    fun register(session: WebSocketSession) {
        val safeSession = if (session is ConcurrentWebSocketSessionDecorator) {
            session
        } else {
            ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT_BYTES)
        }
        sessions[session.id] = safeSession
    }

    fun remove(session: WebSocketSession) {
        sessions.remove(session.id)
    }

    fun activeSessionCount(): Int =
        sessions.values.count { it.isOpen }

    fun disconnectUser(username: String) {
        sessions.entries.forEach { (id, session) ->
            val sessionUser = session.attributes["username"] as? String
            if (sessionUser == username) {
                sessions.remove(id)
                if (session.isOpen) {
                    runCatching { session.close(CloseStatus.POLICY_VIOLATION) }
                }
            }
        }
    }

    fun broadcast(type: String, data: Any) {
        val message = runCatching {
            TextMessage(
                mapper.writeValueAsString(
                    OpsEvent(type, data)
                )
            )
        }.getOrElse { error ->
            log.error(
                "Failed to serialize realtime event: {}",
                type,
                error
            )
            return
        }

        sessions.entries.forEach { (id, session) ->
            if (!session.isOpen) {
                sessions.remove(id)
                return@forEach
            }
            if (!isAuthorizedForEvent(session, data)) {
                return@forEach
            }
            runCatching {
                session.sendMessage(message)
            }.onFailure { error ->
                log.debug(
                    "Failed to send realtime event to websocket session {}; removing stale session",
                    id,
                    error
                )
                sessions.remove(id)
            }
        }
    }

    private fun isAuthorizedForEvent(session: WebSocketSession, data: Any): Boolean {
        val role = session.attributes["role"] as? Role ?: return false
        return when (role) {
            Role.ADMIN, Role.FLEET_MANAGER, Role.DISPATCHER -> true
            Role.DRIVER -> {
                val username = session.attributes["username"] as? String
                data is DriverScopedEvent && username != null && data.driverUsername == username
            }
        }
    }

    companion object {
        private const val SEND_TIME_LIMIT_MS = 5_000
        private const val BUFFER_SIZE_LIMIT_BYTES = 64 * 1024
    }
}
