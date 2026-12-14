package com.aldxynnn.flowbackend.vehicle

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class VehicleControllerTest {

    @Mock
    lateinit var vehicles: VehicleRepository

    @Mock
    lateinit var trips: TripRepository

    @Mock
    lateinit var maintenanceLogs: VehicleMaintenanceLogRepository

    @Mock
    lateinit var auditService: AuditService

    @Mock
    lateinit var broadcaster: OpsEventBroadcaster

    @Test
    fun `rejects changing status of vehicle on active trip`() {
        val controller = VehicleController(vehicles, trips, maintenanceLogs, auditService, broadcaster)
        val vehicle = Vehicle(id = 1L, plateNumber = "B 1234 FLOW", model = "Isuzu", type = "Truck", status = VehicleStatus.ON_TRIP)
        `when`(vehicles.findById(1L)).thenReturn(Optional.of(vehicle))
        `when`(trips.existsByVehiclePlateAndStatusIn("B 1234 FLOW", listOf(TripStatus.ASSIGNED, TripStatus.IN_PROGRESS)))
            .thenReturn(true)

        assertThrows(ConflictException::class.java) {
            controller.setStatus(1L, VehicleStatus.AVAILABLE, null)
        }
    }

    @Test
    fun `allows setting maintenance when vehicle has no active trip`() {
        val controller = VehicleController(vehicles, trips, maintenanceLogs, auditService, broadcaster)
        val vehicle = Vehicle(id = 1L, plateNumber = "B 1234 FLOW", model = "Isuzu", type = "Truck", status = VehicleStatus.AVAILABLE)
        `when`(vehicles.findById(1L)).thenReturn(Optional.of(vehicle))
        `when`(trips.existsByVehiclePlateAndStatusIn("B 1234 FLOW", listOf(TripStatus.ASSIGNED, TripStatus.IN_PROGRESS)))
            .thenReturn(false)
        `when`(vehicles.save(vehicle)).thenReturn(vehicle)

        val response = controller.setStatus(1L, VehicleStatus.MAINTENANCE, "Brake check")
        assertEquals(VehicleStatus.MAINTENANCE, response.status)
        assertEquals("Brake check", response.maintenanceNotes)
    }
}
