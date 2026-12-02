package com.aldxynnn.flowbackend.websocket

import com.aldxynnn.flowbackend.JacksonConfig
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.trip.TripResponse
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.vehicle.VehicleResponse
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import java.time.Instant

class OpsEventBroadcasterTest {

    @Test
    fun `broadcast serializes timestamps as ISO-8601 and isolates driver sessions`() {
        val mapper = JacksonConfig().objectMapper()
        val broadcaster = OpsEventBroadcaster(mapper)

        val dispatcherSession = mockSession("ws-1", "dispatcher01", Role.DISPATCHER)
        val ownerDriverSession = mockSession("ws-2", "driver01", Role.DRIVER)
        val otherDriverSession = mockSession("ws-3", "driver02", Role.DRIVER)

        broadcaster.register(dispatcherSession)
        broadcaster.register(ownerDriverSession)
        broadcaster.register(otherDriverSession)

        val payload = TripResponse(
            id = 42L,
            code = "TRP-42",
            origin = "Jakarta",
            destination = "Surabaya",
            vehiclePlate = "B 1234 FLOW",
            driverUsername = "driver01",
            status = TripStatus.IN_PROGRESS,
            etaMinutes = 60,
            startedAt = Instant.parse("2026-12-02T10:00:00Z"),
            completedAt = null,
            latitude = -6.2,
            longitude = 106.8,
            lastLocationAt = Instant.parse("2026-12-02T10:15:30Z")
        )

        broadcaster.broadcast("trip.location", payload)

        val captor = ArgumentCaptor.forClass(TextMessage::class.java)
        verify(dispatcherSession).sendMessage(captor.capture())
        verify(ownerDriverSession).sendMessage(captor.capture())
        verify(otherDriverSession, never()).sendMessage(org.mockito.Mockito.any())

        val json = captor.value.payload
        assertTrue(json.contains("\"lastLocationAt\":\"2026-12-02T10:15:30Z\""), "Expected ISO-8601 timestamp in: $json")
        assertTrue(json.contains("\"startedAt\":\"2026-12-02T10:00:00Z\""), "Expected ISO-8601 startedAt in: $json")
    }

    @Test
    fun `vehicle events are not sent to driver sessions and disconnectUser closes matching sessions`() {
        val mapper = JacksonConfig().objectMapper()
        val broadcaster = OpsEventBroadcaster(mapper)

        val managerSession = mockSession("ws-1", "manager01", Role.FLEET_MANAGER)
        val driverSession = mockSession("ws-2", "driver01", Role.DRIVER)

        broadcaster.register(managerSession)
        broadcaster.register(driverSession)

        val vehiclePayload = VehicleResponse(
            id = 7L,
            plateNumber = "B 9999 FLOW",
            model = "Hino",
            type = "Truck",
            status = VehicleStatus.MAINTENANCE
        )
        broadcaster.broadcast("vehicle.status", vehiclePayload)

        verify(managerSession).sendMessage(org.mockito.Mockito.any())
        verify(driverSession, never()).sendMessage(org.mockito.Mockito.any())

        broadcaster.disconnectUser("driver01")
        verify(driverSession).close(CloseStatus.POLICY_VIOLATION)
    }

    private fun mockSession(id: String, username: String, role: Role): WebSocketSession {
        val session = mock(WebSocketSession::class.java)
        `when`(session.id).thenReturn(id)
        `when`(session.isOpen).thenReturn(true)
        `when`(session.attributes).thenReturn(
            mutableMapOf<String, Any>("username" to username, "role" to role)
        )
        return session
    }
}
