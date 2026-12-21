package com.aldxynnn.flowbackend.demo

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.safety.DriverSafetyProfile
import com.aldxynnn.flowbackend.safety.DriverSafetyProfileRepository
import com.aldxynnn.flowbackend.trip.TrackingTokenService
import com.aldxynnn.flowbackend.trip.Trip
import com.aldxynnn.flowbackend.trip.TripLocation
import com.aldxynnn.flowbackend.trip.TripLocationRepository
import com.aldxynnn.flowbackend.trip.TripPod
import com.aldxynnn.flowbackend.trip.TripPodRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.vehicle.MaintenanceStatus
import com.aldxynnn.flowbackend.vehicle.Vehicle
import com.aldxynnn.flowbackend.vehicle.VehicleMaintenanceLog
import com.aldxynnn.flowbackend.vehicle.VehicleMaintenanceLogRepository
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.any
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.security.crypto.password.PasswordEncoder
import java.time.Instant
import java.util.Optional
import java.util.concurrent.atomic.AtomicLong

@ExtendWith(MockitoExtension::class)
class DemoDataSeederTest {

    @Mock
    lateinit var users: UserRepository

    @Mock
    lateinit var vehicles: VehicleRepository

    @Mock
    lateinit var maintenanceLogs: VehicleMaintenanceLogRepository

    @Mock
    lateinit var trips: TripRepository

    @Mock
    lateinit var tripLocations: TripLocationRepository

    @Mock
    lateinit var tripPods: TripPodRepository

    @Mock
    lateinit var passwordEncoder: PasswordEncoder

    @Mock
    lateinit var geofenceService: GeofenceService

    @Mock
    lateinit var safetyProfiles: DriverSafetyProfileRepository

    private lateinit var seeder: DemoDataSeeder

    @BeforeEach
    fun setUp() {
        seeder = DemoDataSeeder(
            users = users,
            vehicles = vehicles,
            maintenanceLogs = maintenanceLogs,
            trips = trips,
            tripLocations = tripLocations,
            tripPods = tripPods,
            passwordEncoder = passwordEncoder,
            trackingTokenService = TrackingTokenService("test-jwt-secret-key-at-least-32-bytes-long-for-hmac"),
            geofenceService = geofenceService,
            safetyProfiles = safetyProfiles
        )
    }

    @Test
    fun `seeder is strictly opt-in via ConditionalOnProperty`() {
        val annotation = DemoDataSeeder::class.java.getAnnotation(ConditionalOnProperty::class.java)
        assertNotNull(annotation)
        assertEquals(listOf("flow.demo.seed-enabled"), annotation.name.toList())
        assertEquals("true", annotation.havingValue)
    }

    @Test
    fun `seedDemoData creates demo users, vehicles, maintenance log, trips, gps history, and pod`() {
        val idGen = AtomicLong(1L)

        `when`(passwordEncoder.encode(DemoDataSeeder.DEMO_PASSWORD)).thenReturn("\$2a\$10\$encodedDemoHash")
        `when`(users.findByUsername(org.mockito.ArgumentMatchers.anyString())).thenReturn(null)
        `when`(users.save(any(User::class.java))).thenAnswer { it.arguments[0] as User }

        `when`(vehicles.findByPlateNumber(org.mockito.ArgumentMatchers.anyString())).thenReturn(null)
        `when`(vehicles.save(any(Vehicle::class.java))).thenAnswer { inv ->
            val v = inv.arguments[0] as Vehicle
            v.apply { id = idGen.getAndIncrement() }
        }

        `when`(maintenanceLogs.findAllByVehicleIdOrderByScheduledAtDesc(org.mockito.ArgumentMatchers.anyLong()))
            .thenReturn(emptyList())
        `when`(maintenanceLogs.save(any(VehicleMaintenanceLog::class.java))).thenAnswer { it.arguments[0] as VehicleMaintenanceLog }

        `when`(trips.findByCode(org.mockito.ArgumentMatchers.anyString())).thenReturn(null)
        `when`(trips.save(any(Trip::class.java))).thenAnswer { inv ->
            val t = inv.arguments[0] as Trip
            t.apply { id = idGen.getAndIncrement() }
        }

        `when`(tripLocations.findAllByTripIdOrderByRecordedAtAsc(org.mockito.ArgumentMatchers.anyLong()))
            .thenReturn(emptyList())
        `when`(tripLocations.save(any(TripLocation::class.java))).thenAnswer { it.arguments[0] as TripLocation }

        `when`(tripPods.findByTripId(org.mockito.ArgumentMatchers.anyLong())).thenReturn(null)
        `when`(tripPods.save(any(TripPod::class.java))).thenAnswer { it.arguments[0] as TripPod }

        `when`(safetyProfiles.findById(org.mockito.ArgumentMatchers.anyString())).thenReturn(Optional.empty())
        `when`(safetyProfiles.save(any(DriverSafetyProfile::class.java))).thenAnswer { it.arguments[0] as DriverSafetyProfile }

        seeder.seedDemoData(Instant.parse("2026-12-03T00:00:00Z"))

        verify(users, times(5)).save(any(User::class.java))
        verify(vehicles, times(4)).save(any(Vehicle::class.java)) // 3 seeded + B 9103 FLW marked ON_TRIP for TRP-DEMO-003
        verify(maintenanceLogs, times(1)).save(any(VehicleMaintenanceLog::class.java))
        verify(trips, times(3)).save(any(Trip::class.java))
        verify(tripLocations, times(13)).save(any(TripLocation::class.java))
        verify(tripPods, times(1)).save(any(TripPod::class.java))
        verify(safetyProfiles, times(2)).save(any(DriverSafetyProfile::class.java))
        verify(geofenceService, times(1)).seedGeofenceIfMissing(
            "Jakarta Logistics Hub",
            GeofenceZoneType.HUB,
            listOf(
                listOf(106.855, -6.100),
                listOf(106.950, -6.100),
                listOf(106.950, -6.205),
                listOf(106.855, -6.205),
                listOf(106.855, -6.100)
            ),
            "demo_admin"
        )
        verify(geofenceService, times(1)).seedGeofenceIfMissing(
            "Cikarang Cold Storage",
            GeofenceZoneType.COLD_STORAGE,
            listOf(
                listOf(107.115, -6.275),
                listOf(107.205, -6.275),
                listOf(107.205, -6.355),
                listOf(107.115, -6.355),
                listOf(107.115, -6.275)
            ),
            "demo_admin"
        )
        verify(geofenceService, times(1)).seedGeofenceIfMissing(
            "Bandung Distribution Center",
            GeofenceZoneType.WAREHOUSE,
            listOf(
                listOf(107.575, -6.905),
                listOf(107.665, -6.905),
                listOf(107.665, -6.975),
                listOf(107.575, -6.975),
                listOf(107.575, -6.905)
            ),
            "demo_admin"
        )
    }

    @Test
    fun `seedDemoData is idempotent when demo records already exist`() {
        val now = Instant.parse("2026-12-03T00:00:00Z")
        val futureExpiry = now.plusSeconds(7 * 24 * 3600L)

        `when`(users.findByUsername("demo_admin")).thenReturn(User(1L, "demo_admin", "h", Role.ADMIN))
        `when`(users.findByUsername("demo_manager")).thenReturn(User(2L, "demo_manager", "h", Role.FLEET_MANAGER))
        `when`(users.findByUsername("demo_dispatcher")).thenReturn(User(3L, "demo_dispatcher", "h", Role.DISPATCHER))
        `when`(users.findByUsername("demo_driver")).thenReturn(User(4L, "demo_driver", "h", Role.DRIVER))
        `when`(users.findByUsername("demo_driver2")).thenReturn(User(5L, "demo_driver2", "h", Role.DRIVER))

        `when`(vehicles.findByPlateNumber("B 9101 FLW")).thenReturn(Vehicle(10L, "B 9101 FLW", "Isuzu", "TRUCK", VehicleStatus.ON_TRIP))
        `when`(vehicles.findByPlateNumber("B 9102 FLW")).thenReturn(Vehicle(11L, "B 9102 FLW", "Mitsubishi", "VAN", VehicleStatus.AVAILABLE))
        `when`(vehicles.findByPlateNumber("B 9103 FLW")).thenReturn(Vehicle(12L, "B 9103 FLW", "Hino", "TRUCK", VehicleStatus.ON_TRIP))

        `when`(maintenanceLogs.findAllByVehicleIdOrderByScheduledAtDesc(11L)).thenReturn(
            listOf(
                VehicleMaintenanceLog(
                    id = 20L,
                    vehicleId = 11L,
                    title = "Existing log",
                    status = MaintenanceStatus.SCHEDULED,
                    scheduledAt = now,
                    createdBy = "demo_manager",
                    createdAt = now
                )
            )
        )

        val activeTrip = Trip(
            30L, "TRP-DEMO-001", "Jakarta", "Cikarang", "B 9101 FLW", "demo_driver",
            TripStatus.IN_PROGRESS,
            latitude = -6.2475,
            longitude = 106.8768,
            lastLocationAt = now.minusSeconds(30),
            trackingToken = "existing.token1",
            trackingTokenExpiresAt = futureExpiry,
            originLatitude = -6.1045,
            originLongitude = 106.8805,
            destinationLatitude = -6.3150,
            destinationLongitude = 107.1600
        )
        val completedTrip = Trip(
            31L, "TRP-DEMO-002", "Jakarta", "Bandung", "B 9102 FLW", "demo_driver",
            TripStatus.COMPLETED,
            trackingToken = "existing.token2",
            trackingTokenExpiresAt = futureExpiry,
            originLatitude = -6.1865,
            originLongitude = 106.9420,
            destinationLatitude = -6.9415,
            destinationLongitude = 107.6185
        )
        val assignedTrip = Trip(
            32L, "TRP-DEMO-003", "Cikarang", "Tanjung Priok", "B 9103 FLW", "demo_driver",
            TripStatus.ASSIGNED,
            trackingToken = "existing.token3",
            trackingTokenExpiresAt = futureExpiry,
            originLatitude = -6.2980,
            originLongitude = 107.1450,
            destinationLatitude = -6.1045,
            destinationLongitude = 106.8805
        )
        `when`(trips.findByCode("TRP-DEMO-001")).thenReturn(activeTrip)
        `when`(trips.findByCode("TRP-DEMO-002")).thenReturn(completedTrip)
        `when`(trips.findByCode("TRP-DEMO-003")).thenReturn(assignedTrip)
        `when`(trips.findAllByOrderByIdDesc()).thenReturn(listOf(activeTrip, completedTrip, assignedTrip))

        `when`(tripLocations.findAllByTripIdOrderByRecordedAtAsc(30L)).thenReturn(
            listOf(TripLocation(100L, 30L, -6.2, 106.8, now))
        )
        `when`(tripLocations.findAllByTripIdOrderByRecordedAtAsc(31L)).thenReturn(
            listOf(TripLocation(101L, 31L, -6.9, 107.6, now))
        )
        `when`(tripPods.findByTripId(31L)).thenReturn(
            TripPod(id = 40L, tripId = 31L, recipientName = "Hendra", submittedBy = "demo_driver", submittedAt = now)
        )
        `when`(safetyProfiles.findById("demo_driver")).thenReturn(
            Optional.of(DriverSafetyProfile("demo_driver", safetyScore = 96, harshBrakingCount = 1, totalTelemetryPings = 48L, updatedAt = now))
        )
        `when`(safetyProfiles.findById("demo_driver2")).thenReturn(
            Optional.of(DriverSafetyProfile("demo_driver2", safetyScore = 88, harshBrakingCount = 1, rapidAccelerationCount = 1, overspeedCount = 1, totalTelemetryPings = 34L, updatedAt = now))
        )

        seeder.seedDemoData(now)

        verify(users, never()).save(any(User::class.java))
        verify(vehicles, never()).save(any(Vehicle::class.java))
        verify(maintenanceLogs, never()).save(any(VehicleMaintenanceLog::class.java))
        verify(trips, never()).save(any(Trip::class.java))
        verify(tripLocations, never()).save(any(TripLocation::class.java))
        verify(tripPods, never()).save(any(TripPod::class.java))
        verify(safetyProfiles, never()).save(any(DriverSafetyProfile::class.java))
    }

    @Test
    fun `seedDemoData auto-renews expiring tracking tokens on existing demo trips`() {
        val now = Instant.parse("2026-12-14T10:00:00Z")
        val expiringSoon = now.plusSeconds(6 * 3600L) // < 48h threshold

        `when`(users.findByUsername(org.mockito.ArgumentMatchers.anyString())).thenReturn(User(1L, "u", "h", Role.ADMIN))
        `when`(vehicles.findByPlateNumber("B 9101 FLW")).thenReturn(Vehicle(10L, "B 9101 FLW", "Isuzu", "TRUCK", VehicleStatus.ON_TRIP))
        `when`(vehicles.findByPlateNumber("B 9102 FLW")).thenReturn(Vehicle(11L, "B 9102 FLW", "Mitsubishi", "VAN", VehicleStatus.AVAILABLE))
        `when`(vehicles.findByPlateNumber("B 9103 FLW")).thenReturn(Vehicle(12L, "B 9103 FLW", "Hino", "TRUCK", VehicleStatus.AVAILABLE))
        `when`(maintenanceLogs.findAllByVehicleIdOrderByScheduledAtDesc(11L)).thenReturn(
            listOf(VehicleMaintenanceLog(20L, 11L, "Log", null, MaintenanceStatus.SCHEDULED, now, null, "demo_manager", now))
        )

        val trip1 = Trip(
            30L, "TRP-DEMO-001", "Jakarta", "Cikarang", "B 9101 FLW", "demo_driver",
            TripStatus.IN_PROGRESS, latitude = -6.2475, longitude = 106.8768, lastLocationAt = now,
            trackingToken = "tok1", trackingTokenExpiresAt = expiringSoon
        )
        val trip2 = Trip(
            31L, "TRP-DEMO-002", "Jakarta", "Bandung", "B 9102 FLW", "demo_driver",
            TripStatus.COMPLETED, trackingToken = "tok2", trackingTokenExpiresAt = now.minusSeconds(3600)
        )
        val trip3 = Trip(
            32L, "TRP-DEMO-003", "Cikarang", "Tanjung Priok", "B 9103 FLW", "demo_driver",
            TripStatus.ASSIGNED, trackingToken = "tok3", trackingTokenExpiresAt = expiringSoon
        )
        `when`(trips.findByCode("TRP-DEMO-001")).thenReturn(trip1)
        `when`(trips.findByCode("TRP-DEMO-002")).thenReturn(trip2)
        `when`(trips.findByCode("TRP-DEMO-003")).thenReturn(trip3)
        `when`(trips.findAllByOrderByIdDesc()).thenReturn(listOf(trip1, trip2, trip3))
        `when`(trips.save(any(Trip::class.java))).thenAnswer { it.arguments[0] as Trip }
        `when`(tripLocations.findAllByTripIdOrderByRecordedAtAsc(org.mockito.ArgumentMatchers.anyLong())).thenReturn(
            listOf(TripLocation(100L, 30L, -6.2, 106.8, now))
        )
        `when`(tripPods.findByTripId(31L)).thenReturn(
            TripPod(40L, 31L, "Hendra", submittedBy = "demo_driver", submittedAt = now)
        )
        `when`(safetyProfiles.findById(org.mockito.ArgumentMatchers.anyString())).thenReturn(
            Optional.of(DriverSafetyProfile("demo_driver", safetyScore = 96, harshBrakingCount = 1, totalTelemetryPings = 48L, updatedAt = now))
        )

        seeder.seedDemoData(now)

        org.junit.jupiter.api.Assertions.assertTrue(trip1.trackingTokenExpiresAt!!.isAfter(now.plusSeconds(6 * 24 * 3600L)))
        org.junit.jupiter.api.Assertions.assertTrue(trip2.trackingTokenExpiresAt!!.isAfter(now.plusSeconds(6 * 24 * 3600L)))
        org.junit.jupiter.api.Assertions.assertTrue(trip3.trackingTokenExpiresAt!!.isAfter(now.plusSeconds(6 * 24 * 3600L)))
    }
}
