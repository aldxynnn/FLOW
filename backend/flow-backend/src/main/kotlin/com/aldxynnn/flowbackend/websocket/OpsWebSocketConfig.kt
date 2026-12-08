package com.aldxynnn.flowbackend.websocket

import com.aldxynnn.flowbackend.auth.JwtService
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.auth.WebSocketTicketService
import com.aldxynnn.flowbackend.bridge.DriverBridgeService
import com.aldxynnn.flowbackend.bridge.DriverBridgeTelemetryRequest
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketHandler
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry
import org.springframework.web.socket.handler.TextWebSocketHandler
import org.springframework.web.socket.server.HandshakeInterceptor
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

@Configuration
@EnableWebSocket
class OpsWebSocketConfig(
    private val broadcaster: OpsEventBroadcaster,
    private val jwtService: JwtService,
    private val users: UserRepository,
    private val ticketService: WebSocketTicketService,
    private val driverBridgeService: DriverBridgeService,
    private val objectMapper: ObjectMapper,
    @Value("\${flow.websocket.allowed-origins}") private val allowedOrigins: String
) : WebSocketConfigurer {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        val origins = allowedOrigins.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray()

        val opsHandler = object : TextWebSocketHandler() {
            override fun afterConnectionEstablished(session: WebSocketSession) { broadcaster.register(session) }
            override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) { broadcaster.remove(session) }
            override fun handleTextMessage(session: WebSocketSession, message: TextMessage) { /* read-only channel */ }
        }

        registry.addHandler(opsHandler, "/ws/ops")
            .addInterceptors(AuthHandshakeInterceptor(jwtService, users, ticketService))
            .setAllowedOriginPatterns(*origins)

        val bridgeHandler = object : TextWebSocketHandler() {
            override fun afterConnectionEstablished(session: WebSocketSession) {
                val token = session.attributes["bridgeToken"] as? String ?: return
                runCatching { driverBridgeService.markConnected(token) }
            }

            override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
                val token = session.attributes["bridgeToken"] as? String ?: return
                runCatching { driverBridgeService.markDisconnected(token) }
            }

            override fun handleTextMessage(session: WebSocketSession, message: TextMessage) {
                val token = session.attributes["bridgeToken"] as? String ?: return
                runCatching {
                    val ping = objectMapper.readValue(message.payload, DriverBridgeTelemetryRequest::class.java)
                    val ack = driverBridgeService.ingestTelemetry(token, listOf(ping))
                    if (session.isOpen) {
                        session.sendMessage(TextMessage(objectMapper.writeValueAsString(ack)))
                    }
                }.onFailure { ex ->
                    log.debug("Rejected driver-bridge WS frame: {}", ex.message)
                }
            }
        }

        registry.addHandler(bridgeHandler, "/ws/driver-bridge")
            .addInterceptors(DriverBridgeHandshakeInterceptor(driverBridgeService))
            .setAllowedOriginPatterns(*origins)
    }
}

private class DriverBridgeHandshakeInterceptor(
    private val driverBridgeService: DriverBridgeService
) : HandshakeInterceptor {
    override fun beforeHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        attributes: MutableMap<String, Any>
    ): Boolean {
        val token = parseQueryParam(request.uri, "token")
        if (token.isNullOrBlank()) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED)
            return false
        }
        val valid = runCatching {
            val state = driverBridgeService.requireValidSession(token)
            attributes["bridgeToken"] = token
            attributes["bridgeSessionId"] = state.sessionId
            true
        }.getOrDefault(false)

        if (!valid) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED)
        }
        return valid
    }

    override fun afterHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        exception: Exception?
    ) = Unit

    private fun parseQueryParam(uri: URI, name: String): String? =
        uri.rawQuery?.split('&')?.mapNotNull { part ->
            val pair = part.split('=', limit = 2)
            if (pair.firstOrNull() == name) {
                pair.getOrNull(1)?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
            } else {
                null
            }
        }?.firstOrNull()
}

private class AuthHandshakeInterceptor(
    private val jwtService: JwtService,
    private val users: UserRepository,
    private val ticketService: WebSocketTicketService
) : HandshakeInterceptor {
    override fun beforeHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        attributes: MutableMap<String, Any>
    ): Boolean {
        val ticket = parseQueryParam(request.uri, "ticket")
        if (!ticket.isNullOrBlank()) {
            val entry = ticketService.consume(ticket)
            if (entry != null) {
                val user = users.findByUsername(entry.username)
                if (user != null && user.enabled) {
                    attributes["username"] = user.username
                    attributes["role"] = user.role
                    return true
                }
            }
            response.setStatusCode(HttpStatus.UNAUTHORIZED)
            return false
        }

        // JWTs are never accepted via query string (they leak into proxy/access logs);
        // browsers use single-use tickets, native clients may send an Authorization header.
        val token = request.headers.getFirst(HttpHeaders.AUTHORIZATION)
            ?.takeIf { it.startsWith("Bearer ") }
            ?.removePrefix("Bearer ")
            ?.trim()
        if (token.isNullOrBlank()) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED)
            return false
        }

        val authenticated = runCatching {
            val username = jwtService.username(token)
            val user = users.findByUsername(username)
            if (user == null || !user.enabled) false else {
                attributes["username"] = user.username
                attributes["role"] = user.role
                true
            }
        }.getOrDefault(false)

        if (!authenticated) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED)
        }
        return authenticated
    }

    override fun afterHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        exception: Exception?
    ) = Unit

    private fun parseQueryParam(uri: URI, name: String): String? =
        uri.rawQuery?.split('&')?.mapNotNull { part ->
            val pair = part.split('=', limit = 2)
            if (pair.firstOrNull() == name) {
                pair.getOrNull(1)?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
            } else {
                null
            }
        }?.firstOrNull()
}
