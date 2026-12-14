package com.aldxynnn.flowbackend.demo

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.trip.CancelTripRequest
import com.aldxynnn.flowbackend.trip.TrackingTokenService
import com.aldxynnn.flowbackend.trip.Trip
import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripService
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.vehicle.Vehicle
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import org.mockito.Mockito.`when`
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.SimpleTransactionStatus
import java.time.Instant
import java.time.temporal.ChronoUnit

class DemoShowcaseMaintenanceTest {
    private val trips = mock(TripRepository::class.java)
    private val tripLocations = mock(TripLocationRepository::class.java)
    private val vehicles = mock(VehicleRepository::class.java)
    private val tripService = mock(TripService::class.java)
    private val auditService = mock(AuditService::class.java)
    private val txManager = mock(PlatformTransactionManager::class.java)
    private val now = Instant.parse("2026-12-14T05:00:00Z")
    private lateinit var maintenance: DemoShowcaseMaintenance

    @BeforeEach
    fun setUp() {
        `when`(txManager.getTransaction(any())).thenReturn(SimpleTransactionStatus())
        maintenance = DemoShowcaseMaintenance(
            trips = trips,
            tripLocations = tripLocations,
            vehicles = vehicles,
            tripService = tripService,
            trackingTokenService = TrackingTokenService("test-jwt-secret-key-at-least-32-bytes-long-for-hmac"),
            auditService = auditService,
            transactionManager = txManager
        )
    }

    private fun trip(id: Long, status: TripStatus, lastAt: Instant?) = Trip(
        id = id,
        code = "TRP-$id",
        origin = "A",
        destination = "B",
        vehiclePlate = "B 9101 FLW",
        driverUsername = "demo_driver",
        status = status,
        lastLocationAt = lastAt
    )

    @Test
    fun `cancels only in-progress trips without recent driver activity`() {
        val stale = trip(1, TripStatus.IN_PROGRESS, now.minus(3, ChronoUnit.DAYS))
        val fresh = trip(2, TripStatus.IN_PROGRESS, now.minus(10, ChronoUnit.MINUTES))
        val completed = trip(3, TripStatus.COMPLETED, now.minus(5, ChronoUnit.DAYS))
        `when`(trips.findAllByOrderByIdDesc()).thenReturn(listOf(stale, fresh, completed))

        val cancelled = maintenance.cancelAbandonedTrips(now)

        assertEquals(1, cancelled)
        verify(tripService).cancel(
            1L,
            Role.ADMIN,
            CancelTripRequest("Auto-closed by demo maintenance: no driver activity for 20h")
        )
        verifyNoMoreInteractions(tripService)
    }

    @Test
    fun `does not start a showcase trip when one is already in progress`() {
        `when`(trips.countByStatus(TripStatus.IN_PROGRESS)).thenReturn(1L)

        assertFalse(maintenance.ensureOneLiveTrip(now))
        verify(trips, never()).save(any(Trip::class.java))
    }

    @Test
    fun `starts one realistic showcase trip on a free vehicle when the map is empty`() {
        val vehicle = Vehicle(id = 7L, plateNumber = "B 9101 FLW", model = "Isuzu Elf", type = "TRUCK", status = VehicleStatus.AVAILABLE)
        `when`(trips.countByStatus(TripStatus.IN_PROGRESS)).thenReturn(0L)
        `when`(vehicles.findForUpdateByPlateNumber("B 9101 FLW")).thenReturn(vehicle)
        `when`(trips.save(any(Trip::class.java))).thenAnswer { (it.arguments[0] as Trip).apply { id = 99L } }

        assertTrue(maintenance.ensureOneLiveTrip(now))

        val tripCaptor = ArgumentCaptor.forClass(Trip::class.java)
        verify(trips).save(tripCaptor.capture())
        val saved = tripCaptor.value
        assertEquals(TripStatus.IN_PROGRESS, saved.status)
        assertTrue(saved.code.startsWith("TRP-DEMO-LIVE-"))
        assertTrue(saved.code.length <= 40)
        assertEquals(VehicleStatus.ON_TRIP, vehicle.status)
        verify(tripLocations, times(8)).save(any(TripLocation::class.java))
        verifyNoInteractions(tripService)
    }

    @Test
    fun `queues one assigned demo trip only when at least two demo vehicles are free`() {
        val v3 = Vehicle(id = 8L, plateNumber = "B 9103 FLW", model = "Hino", type = "TRUCK", status = VehicleStatus.AVAILABLE)
        val v2 = Vehicle(id = 9L, plateNumber = "B 9102 FLW", model = "Mitsubishi", type = "VAN", status = VehicleStatus.AVAILABLE)
        `when`(trips.countByStatus(TripStatus.ASSIGNED)).thenReturn(0L)
        `when`(vehicles.findForUpdateByPlateNumber("B 9103 FLW")).thenReturn(v3)
        `when`(vehicles.findForUpdateByPlateNumber("B 9102 FLW")).thenReturn(v2)
        `when`(trips.save(any(Trip::class.java))).thenAnswer { (it.arguments[0] as Trip).apply { id = 100L } }

        assertTrue(maintenance.ensureOneAssignedTrip(now))
        assertEquals(VehicleStatus.ON_TRIP, v3.status)
        assertEquals(VehicleStatus.AVAILABLE, v2.status)
    }
}
