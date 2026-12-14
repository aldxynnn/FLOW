package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.pod.PodVerificationService
import com.aldxynnn.flowbackend.vehicle.Vehicle
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.any
import org.mockito.Mockito.lenient
import org.mockito.Mockito.verify
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.security.access.AccessDeniedException
import java.time.Instant
import java.util.Optional

@ExtendWith(MockitoExtension::class)
class TripServiceTest {

    @Mock
    lateinit var trips: TripRepository

    @Mock
    lateinit var users: UserRepository

    @Mock
    lateinit var vehicles: VehicleRepository

    @Mock
    lateinit var broadcaster: OpsEventBroadcaster

    @Mock
    lateinit var locationHistory: TripLocationRepository

    @Mock
    lateinit var pods: TripPodRepository

    @Mock
    lateinit var issues: TripIssueRepository

    @Mock
    lateinit var podStorage: PodStorageService

    @Mock
    lateinit var auditService: AuditService

    @Mock
    lateinit var podVerificationService: PodVerificationService

    private lateinit var service: TripService
    private lateinit var trip: Trip
    private lateinit var vehicle: Vehicle
    private lateinit var driver: User
    private lateinit var secondDriver: User

    @BeforeEach
    fun setUp() {
        service = TripService(
            trips = trips,
            users = users,
            vehicles = vehicles,
            broadcaster = broadcaster,
            locationHistory = locationHistory,
            pods = pods,
            issues = issues,
            podStorage = podStorage,
            auditService = auditService,
            meterRegistry = SimpleMeterRegistry(),
            trackingTokenService = TrackingTokenService("test-jwt-secret-key-at-least-32-bytes-long-for-hmac"),
            podVerificationService = podVerificationService
        )

        trip = Trip(
            id = 10L,
            code = "TRP-10",
            origin = "Jakarta",
            destination = "Bekasi",
            vehiclePlate = "B 1234 FLOW",
            driverUsername = "driver01",
            status = TripStatus.ASSIGNED,
            etaMinutes = 30
        )

        vehicle = Vehicle(
            1L,
            "B 1234 FLOW",
            "Isuzu",
            "Truck",
            VehicleStatus.AVAILABLE
        )

        driver = User(id = 2L, username = "driver01", passwordHash = "hash", role = Role.DRIVER, enabled = true)
        secondDriver = User(id = 3L, username = "driver02", passwordHash = "hash", role = Role.DRIVER, enabled = true)

        lenient().`when`(trips.findById(10L)).thenReturn(Optional.of(trip))
    }

    @Test
    fun `create locks available vehicle and generates unique trip code`() {
        `when`(users.findByUsername("driver01")).thenReturn(driver)
        `when`(vehicles.findForUpdateByPlateNumber("B 1234 FLOW")).thenReturn(vehicle)
        `when`(trips.save(any(Trip::class.java))).thenAnswer { invocation ->
            (invocation.arguments[0] as Trip).apply { id = 99L }
        }

        val first = service.create(
            CreateTripRequest(
                origin = "Jakarta",
                destination = "Bandung",
                vehiclePlate = "b 1234 flow",
                driverUsername = "driver01",
                etaMinutes = 120
            )
        )

        assertEquals(VehicleStatus.ON_TRIP, vehicle.status)
        assertTrue(first.code.startsWith("TRP-"))
        assertTrue(first.code.length > 18)
        verify(vehicles).findForUpdateByPlateNumber("B 1234 FLOW")
        verify(vehicles).save(vehicle)
        verify(broadcaster).broadcast("trip.created", first)
    }

    @Test
    fun `create generates distinct codes across back to back calls`() {
        `when`(users.findByUsername("driver01")).thenReturn(driver)
        `when`(vehicles.findForUpdateByPlateNumber("B 1234 FLOW")).thenAnswer {
            Vehicle(1L, "B 1234 FLOW", "Isuzu", "Truck", VehicleStatus.AVAILABLE)
        }
        `when`(trips.save(any(Trip::class.java))).thenAnswer { invocation ->
            (invocation.arguments[0] as Trip).apply { id = 100L }
        }

        val req = CreateTripRequest("Jakarta", "Depok", "B 1234 FLOW", "driver01", 45)
        val a = service.create(req)
        val b = service.create(req)

        assertNotEquals(a.code, b.code)
    }

    @Test
    fun `assign allows reassigning assigned trip`() {
        `when`(users.findByUsername("driver02")).thenReturn(secondDriver)
        `when`(trips.save(trip)).thenAnswer { it.arguments[0] }

        val result = service.assign(10L, AssignTripRequest("driver02"))

        assertEquals("driver02", result.driverUsername)
        assertEquals(TripStatus.ASSIGNED, result.status)
        verify(broadcaster).broadcast("trip.assigned", result)
    }

    @Test
    fun `assign rejects in progress, completed, and cancelled trips`() {
        `when`(users.findByUsername("driver02")).thenReturn(secondDriver)

        for (blocked in listOf(TripStatus.IN_PROGRESS, TripStatus.COMPLETED, TripStatus.CANCELLED)) {
            trip.status = blocked
            assertThrows(IllegalArgumentException::class.java) {
                service.assign(10L, AssignTripRequest("driver02"))
            }
        }
    }

    @Test
    fun `driver can start assigned trip`() {
        `when`(vehicles.findByPlateNumber("B 1234 FLOW")).thenReturn(vehicle)
        `when`(trips.save(trip)).thenAnswer { it.arguments[0] }

        val result = service.start(10L, "driver01")

        assertEquals(TripStatus.IN_PROGRESS, result.status)
        verify(vehicles).save(vehicle)
        verify(broadcaster).broadcast("trip.started", result)
    }

    @Test
    fun `different driver receives AccessDeniedException on trip actions`() {
        trip.status = TripStatus.IN_PROGRESS

        assertThrows(AccessDeniedException::class.java) {
            service.start(10L, "driver02")
        }
        assertThrows(AccessDeniedException::class.java) {
            service.complete(10L, "driver02")
        }
        assertThrows(AccessDeniedException::class.java) {
            service.location(10L, "driver02", LocationRequest(-6.2, 106.8))
        }
        assertThrows(AccessDeniedException::class.java) {
            service.locations(10L, "driver02", Role.DRIVER)
        }
    }

    @Test
    fun `driver can complete active trip`() {
        trip.status = TripStatus.IN_PROGRESS
        vehicle.status = VehicleStatus.ON_TRIP

        `when`(vehicles.findByPlateNumber("B 1234 FLOW")).thenReturn(vehicle)
        `when`(trips.save(trip)).thenAnswer { it.arguments[0] }

        val result = service.complete(10L, "driver01")

        assertEquals(TripStatus.COMPLETED, result.status)
        assertEquals(0, result.etaMinutes)
        assertEquals(VehicleStatus.AVAILABLE, vehicle.status)
        verify(vehicles).save(vehicle)
        verify(broadcaster).broadcast("trip.completed", result)
    }

    @Test
    fun `cancel releases vehicle and rejects completed trip`() {
        vehicle.status = VehicleStatus.ON_TRIP
        `when`(vehicles.findByPlateNumber("B 1234 FLOW")).thenReturn(vehicle)
        `when`(trips.save(trip)).thenAnswer { it.arguments[0] }

        val cancelled = service.cancel(10L, Role.DISPATCHER, CancelTripRequest("Customer rescheduled"))
        assertEquals(TripStatus.CANCELLED, cancelled.status)
        assertEquals(VehicleStatus.AVAILABLE, vehicle.status)
        verify(broadcaster).broadcast("trip.cancelled", cancelled)

        trip.status = TripStatus.COMPLETED
        assertThrows(ConflictException::class.java) {
            service.cancel(10L, Role.ADMIN, null)
        }
    }

    @Test
    fun `driver location update changes last known location`() {
        trip.status = TripStatus.IN_PROGRESS

        `when`(trips.save(trip)).thenAnswer { it.arguments[0] }

        val result = service.location(
            10L,
            "driver01",
            LocationRequest(latitude = -6.2, longitude = 106.8)
        )

        assertEquals(-6.2, result.latitude)
        assertEquals(106.8, result.longitude)
        verify(locationHistory).save(any(TripLocation::class.java))
        verify(broadcaster).broadcast("trip.location", result)
    }

    @Test
    fun `trip location history and route return ordered polyline and positive distance`() {
        `when`(locationHistory.findAllByTripIdOrderByRecordedAtAsc(10L))
            .thenReturn(
                listOf(
                    TripLocation(
                        id = 1L,
                        tripId = 10L,
                        latitude = -6.2,
                        longitude = 106.8,
                        recordedAt = Instant.parse("2026-09-24T06:00:00Z")
                    ),
                    TripLocation(
                        id = 2L,
                        tripId = 10L,
                        latitude = -6.21,
                        longitude = 106.81,
                        recordedAt = Instant.parse("2026-09-24T06:00:15Z")
                    )
                )
            )

        val result = service.locations(10L, "driver01", Role.DRIVER)
        assertEquals(2, result.size)
        assertEquals(-6.2, result[0].latitude)
        assertEquals(106.81, result[1].longitude)

        val route = service.route(10L, "driver01", Role.DRIVER)
        assertEquals(2, route.pointCount)
        assertEquals(listOf(106.8, -6.2), route.coordinates[0])
        assertTrue(route.totalDistanceMeters > 1000.0)
    }

    @Test
    fun `route distance ignores impossible GPS teleports but keeps long offline gaps`() {
        val t0 = Instant.parse("2026-12-01T06:00:00Z")
        val points = listOf(
            // Jakarta, normal ~1.5 km hop in 2 minutes
            TripLocationResponse(-6.2000, 106.8000, t0),
            TripLocationResponse(-6.2100, 106.8100, t0.plusSeconds(120)),
            // Teleport to Bandung 1 second later (~115 km) -> must be ignored
            TripLocationResponse(-6.9175, 107.6191, t0.plusSeconds(121)),
            // Teleport back to Jakarta 1 second later -> must be ignored
            TripLocationResponse(-6.2110, 106.8110, t0.plusSeconds(122)),
            // Legit offline gap: ~60 km after 2 hours (30 km/h) -> must be counted
            TripLocationResponse(-6.3500, 107.3000, t0.plusSeconds(122 + 7200))
        )

        val meters = service.calculateTotalDistanceMeters(points)

        assertTrue(meters in 50_000.0..70_000.0, "Expected ~57 km, got ${meters / 1000} km")
    }
}
