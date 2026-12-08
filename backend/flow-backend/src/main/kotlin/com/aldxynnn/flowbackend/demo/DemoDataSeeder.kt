package com.aldxynnn.flowbackend.demo

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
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
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Opt-in demo dataset seeder for live showcase deployments (activated only when
 * `flow.demo.seed-enabled=true`). Completely idempotent on repeated startups.
 */
@Component
@ConditionalOnProperty(name = ["flow.demo.seed-enabled"], havingValue = "true")
class DemoDataSeeder(
    private val users: UserRepository,
    private val vehicles: VehicleRepository,
    private val maintenanceLogs: VehicleMaintenanceLogRepository,
    private val trips: TripRepository,
    private val tripLocations: TripLocationRepository,
    private val tripPods: TripPodRepository,
    private val passwordEncoder: PasswordEncoder,
    private val trackingTokenService: TrackingTokenService,
    private val geofenceService: GeofenceService? = null
) : ApplicationRunner {

    @Transactional
    override fun run(args: ApplicationArguments) {
        seedDemoData()
    }

    @Transactional
    fun seedDemoData(now: Instant = Instant.now()) {
        seedDemoUsers()
        val seededVehicles = seedDemoVehicles(now)
        seedDemoMaintenanceLog(seededVehicles.getValue("B 9102 FLW"), now)
        seedActiveTrip(now)
        seedCompletedTrip(now)
        seedDemoGeofences()
    }

    private fun seedDemoGeofences() {
        val service = geofenceService ?: return
        // 1. Jakarta Logistics Hub (Tanjung Priok / Cakung Logistics Corridor)
        service.seedGeofenceIfMissing(
            name = "Jakarta Logistics Hub",
            zoneType = GeofenceZoneType.HUB,
            polygon = listOf(
                listOf(106.855, -6.100),
                listOf(106.950, -6.100),
                listOf(106.950, -6.205),
                listOf(106.855, -6.205),
                listOf(106.855, -6.100)
            )
        )
        // 2. Cikarang Cold Storage (Kawasan Industri Cikarang / Jababeka)
        service.seedGeofenceIfMissing(
            name = "Cikarang Cold Storage",
            zoneType = GeofenceZoneType.COLD_STORAGE,
            polygon = listOf(
                listOf(107.115, -6.275),
                listOf(107.205, -6.275),
                listOf(107.205, -6.355),
                listOf(107.115, -6.355),
                listOf(107.115, -6.275)
            )
        )
        // 3. Bandung Distribution Center (Soekarno-Hatta Industrial Zone)
        service.seedGeofenceIfMissing(
            name = "Bandung Distribution Center",
            zoneType = GeofenceZoneType.WAREHOUSE,
            polygon = listOf(
                listOf(107.575, -6.905),
                listOf(107.665, -6.905),
                listOf(107.665, -6.975),
                listOf(107.575, -6.975),
                listOf(107.575, -6.905)
            )
        )
    }

    private fun seedDemoUsers() {
        val demoAccounts = listOf(
            "demo_admin" to Role.ADMIN,
            "demo_manager" to Role.FLEET_MANAGER,
            "demo_dispatcher" to Role.DISPATCHER,
            "demo_driver" to Role.DRIVER
        )
        demoAccounts.forEach { (username, role) ->
            if (users.findByUsername(username) == null) {
                val encodedPassword = passwordEncoder.encode(DEMO_PASSWORD)
                    ?: throw IllegalStateException("Password encoder returned null")
                users.save(
                    User(
                        username = username,
                        passwordHash = encodedPassword,
                        role = role,
                        enabled = true
                    )
                )
            }
        }
    }

    private fun seedDemoVehicles(now: Instant): Map<String, Vehicle> {
        val specs = listOf(
            Vehicle(
                plateNumber = "B 9101 FLW",
                model = "Isuzu Elf NMR 71",
                type = "TRUCK",
                status = VehicleStatus.ON_TRIP,
                lastMaintenanceAt = now.minus(14, ChronoUnit.DAYS),
                nextMaintenanceAt = now.plus(45, ChronoUnit.DAYS)
            ),
            Vehicle(
                plateNumber = "B 9102 FLW",
                model = "Mitsubishi Colt Diesel FE 74",
                type = "VAN",
                status = VehicleStatus.AVAILABLE,
                lastMaintenanceAt = now.minus(30, ChronoUnit.DAYS),
                nextMaintenanceAt = now.plus(15, ChronoUnit.DAYS),
                maintenanceNotes = "Scheduled 20,000 km brake & fluid inspection"
            ),
            Vehicle(
                plateNumber = "B 9103 FLW",
                model = "Hino Dutro 130 HD",
                type = "TRUCK",
                status = VehicleStatus.AVAILABLE,
                lastMaintenanceAt = now.minus(7, ChronoUnit.DAYS),
                nextMaintenanceAt = now.plus(60, ChronoUnit.DAYS)
            )
        )

        return specs.associate { spec ->
            val existing = vehicles.findByPlateNumber(spec.plateNumber)
            val persisted = existing ?: vehicles.save(spec)
            spec.plateNumber to persisted
        }
    }

    private fun seedDemoMaintenanceLog(vehicle: Vehicle, now: Instant) {
        val vehicleId = requireNotNull(vehicle.id) { "Persisted vehicle must have an id" }
        if (maintenanceLogs.findAllByVehicleIdOrderByScheduledAtDesc(vehicleId).isEmpty()) {
            maintenanceLogs.save(
                VehicleMaintenanceLog(
                    vehicleId = vehicleId,
                    title = "20,000 km Periodic Service & Brake Inspection",
                    description = "Routine oil change, brake pad check, and tire rotation for Jakarta–Bandung corridor.",
                    status = MaintenanceStatus.SCHEDULED,
                    scheduledAt = now.plus(3, ChronoUnit.DAYS),
                    createdBy = "demo_manager",
                    createdAt = now.minus(1, ChronoUnit.DAYS)
                )
            )
        }
    }

    private fun seedActiveTrip(now: Instant) {
        val trip = trips.findByCode("TRP-DEMO-001")?.also {
            if (it.trackingToken.isNullOrBlank()) {
                it.trackingToken = trackingTokenService.generateToken()
                it.trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
                trips.save(it)
            }
        } ?: trips.save(
            Trip(
                code = "TRP-DEMO-001",
                origin = "Tanjung Priok Logistics Hub, Jakarta Utara",
                destination = "Kawasan Industri Cikarang, Bekasi",
                vehiclePlate = "B 9101 FLW",
                driverUsername = "demo_driver",
                status = TripStatus.IN_PROGRESS,
                etaMinutes = 42,
                startedAt = now.minus(35, ChronoUnit.MINUTES),
                latitude = -6.2475,
                longitude = 106.8768,
                lastLocationAt = now.minus(30, ChronoUnit.SECONDS),
                trackingToken = trackingTokenService.generateToken(),
                trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            )
        )

        val tripId = requireNotNull(trip.id) { "Persisted trip TRP-DEMO-001 must have an id" }
        if (tripLocations.findAllByTripIdOrderByRecordedAtAsc(tripId).isEmpty()) {
            val points = listOf(
                Triple(-6.1045, 106.8805, now.minus(35, ChronoUnit.MINUTES)),
                Triple(-6.1380, 106.8720, now.minus(26, ChronoUnit.MINUTES)),
                Triple(-6.1754, 106.8650, now.minus(18, ChronoUnit.MINUTES)),
                Triple(-6.2146, 106.8685, now.minus(10, ChronoUnit.MINUTES)),
                Triple(-6.2475, 106.8768, now.minus(30, ChronoUnit.SECONDS))
            )
            points.forEach { (lat, lng, recordedAt) ->
                tripLocations.save(
                    TripLocation(
                        tripId = tripId,
                        latitude = lat,
                        longitude = lng,
                        recordedAt = recordedAt
                    )
                )
            }
        }
    }

    private fun seedCompletedTrip(now: Instant) {
        val completedAt = now.minus(3, ChronoUnit.HOURS)
        val trip = trips.findByCode("TRP-DEMO-002")?.also {
            if (it.trackingToken.isNullOrBlank()) {
                it.trackingToken = trackingTokenService.generateToken()
                it.trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
                trips.save(it)
            }
        } ?: trips.save(
            Trip(
                code = "TRP-DEMO-002",
                origin = "Jakarta Distribution Center, Cakung",
                destination = "Bandung Central Warehouse, Soekarno-Hatta",
                vehiclePlate = "B 9102 FLW",
                driverUsername = "demo_driver",
                status = TripStatus.COMPLETED,
                etaMinutes = 0,
                startedAt = now.minus(6, ChronoUnit.HOURS),
                completedAt = completedAt,
                latitude = -6.9415,
                longitude = 107.6185,
                lastLocationAt = completedAt,
                trackingToken = trackingTokenService.generateToken(),
                trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            )
        )

        val tripId = requireNotNull(trip.id) { "Persisted trip TRP-DEMO-002 must have an id" }
        if (tripLocations.findAllByTripIdOrderByRecordedAtAsc(tripId).isEmpty()) {
            val points = listOf(
                Triple(-6.1865, 106.9420, now.minus(360, ChronoUnit.MINUTES)),
                Triple(-6.2560, 106.9890, now.minus(335, ChronoUnit.MINUTES)),
                Triple(-6.3180, 107.1450, now.minus(310, ChronoUnit.MINUTES)),
                Triple(-6.3640, 107.3020, now.minus(285, ChronoUnit.MINUTES)),
                Triple(-6.4530, 107.4480, now.minus(260, ChronoUnit.MINUTES)),
                Triple(-6.6120, 107.4410, now.minus(235, ChronoUnit.MINUTES)),
                Triple(-6.8450, 107.4920, now.minus(205, ChronoUnit.MINUTES)),
                Triple(-6.9415, 107.6185, now.minus(180, ChronoUnit.MINUTES))
            )
            points.forEach { (lat, lng, recordedAt) ->
                tripLocations.save(
                    TripLocation(
                        tripId = tripId,
                        latitude = lat,
                        longitude = lng,
                        recordedAt = recordedAt
                    )
                )
            }
        }

        if (tripPods.findByTripId(tripId) == null) {
            tripPods.save(
                TripPod(
                    tripId = tripId,
                    recipientName = "Hendra Wijaya (Warehouse Supervisor)",
                    notes = "All 24 pallets received in good condition. Seal #FLW-88412 verified.",
                    photoPath = null,
                    latitude = -6.9415,
                    longitude = 107.6185,
                    submittedBy = "demo_driver",
                    submittedAt = completedAt
                )
            )
        }
    }

    companion object {
        const val DEMO_PASSWORD = "FlowDemo!2026"
    }
}
