package com.aldxynnn.flowbackend.demo

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.User
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.geofence.GeofenceZoneType
import com.aldxynnn.flowbackend.pod.PodAuditRequest
import com.aldxynnn.flowbackend.pod.PodVerificationRepository
import com.aldxynnn.flowbackend.pod.PodVerificationService
import com.aldxynnn.flowbackend.safety.DriverSafetyProfile
import com.aldxynnn.flowbackend.safety.DriverSafetyProfileRepository
import com.aldxynnn.flowbackend.safety.DriverSafetyService
import com.aldxynnn.flowbackend.trip.PodStorageService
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
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.core.io.ClassPathResource
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Opt-in demo dataset seeder for live showcase deployments (activated only when
 * `flow.demo.seed-enabled=true`). Completely idempotent on repeated startups:
 * - Auto-renews expired or near-expiring public tracking tokens.
 * - Restores demo POD photos onto ephemeral container volumes after redeploy.
 * - Normalizes legacy test artifacts (`juejs`, `PWA_CAMERA_BRIDGE`) on showcase DBs.
 */
@Component
@ConditionalOnProperty(name = ["flow.demo.seed-enabled"], havingValue = "true")
class DemoDataSeeder @Autowired constructor(
    private val users: UserRepository,
    private val vehicles: VehicleRepository,
    private val maintenanceLogs: VehicleMaintenanceLogRepository,
    private val trips: TripRepository,
    private val tripLocations: TripLocationRepository,
    private val tripPods: TripPodRepository,
    private val passwordEncoder: PasswordEncoder,
    private val trackingTokenService: TrackingTokenService,
    private val geofenceService: GeofenceService? = null,
    private val podStorage: PodStorageService? = null,
    private val podVerificationRepository: PodVerificationRepository? = null,
    private val podVerificationService: PodVerificationService? = null,
    private val safetyProfiles: DriverSafetyProfileRepository? = null
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(javaClass)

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
        seedAssignedTrip(seededVehicles.getValue("B 9103 FLW"), now)
        seedDemoGeofences()
        seedDemoSafetyProfiles(now)
        refreshExpiringTrackingTokensAndDemoPods(now)
    }

    private fun seedDemoGeofences() {
        val service = geofenceService ?: return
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
            "demo_driver" to Role.DRIVER,
            "demo_driver2" to Role.DRIVER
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
            var dirty = ensureFreshTrackingToken(it, now)
            if (it.originLatitude == null || it.destinationLatitude == null) {
                it.originLatitude = -6.1045
                it.originLongitude = 106.8805
                it.destinationLatitude = -6.3150
                it.destinationLongitude = 107.1600
                dirty = true
            }
            if (it.status == TripStatus.IN_PROGRESS && isStaleOrInvalidDemoLocation(it, now)) {
                it.latitude = -6.2475
                it.longitude = 106.8768
                it.lastLocationAt = now.minus(30, ChronoUnit.SECONDS)
                dirty = true
            }
            if (dirty) {
                trips.save(it)
            }
        } ?: trips.save(
            Trip(
                code = "TRP-DEMO-001",
                origin = "Tanjung Priok Logistics Hub, Jakarta Utara",
                destination = "Kawasan Industri Cikarang, Bekasi",
                originLatitude = -6.1045,
                originLongitude = 106.8805,
                destinationLatitude = -6.3150,
                destinationLongitude = 107.1600,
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
            var dirty = ensureFreshTrackingToken(it, now)
            if (it.originLatitude == null || it.destinationLatitude == null) {
                it.originLatitude = -6.1865
                it.originLongitude = 106.9420
                it.destinationLatitude = -6.9415
                it.destinationLongitude = 107.6185
                dirty = true
            }
            if (dirty) {
                trips.save(it)
            }
        } ?: trips.save(
            Trip(
                code = "TRP-DEMO-002",
                origin = "Jakarta Distribution Center, Cakung",
                destination = "Bandung Central Warehouse, Soekarno-Hatta",
                originLatitude = -6.1865,
                originLongitude = 106.9420,
                destinationLatitude = -6.9415,
                destinationLongitude = 107.6185,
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

        val existingPod = tripPods.findByTripId(tripId)
        val storedSample = restoreSamplePodPhoto(tripId)
        val pod = if (existingPod == null) {
            tripPods.save(
                TripPod(
                    tripId = tripId,
                    recipientName = "Hendra Wijaya (Warehouse Supervisor)",
                    notes = "All 24 pallets received in good condition. Seal #FLW-88412 verified.",
                    photoPath = storedSample?.relativePath,
                    photoContentType = storedSample?.contentType,
                    photoSizeBytes = storedSample?.sizeBytes,
                    latitude = -6.9415,
                    longitude = 107.6185,
                    submittedBy = "demo_driver",
                    submittedAt = completedAt
                )
            )
        } else {
            val missingPhoto = existingPod.photoPath.isNullOrBlank() ||
                (podStorage != null && !podStorage.exists(existingPod.photoPath!!))
            if (missingPhoto && storedSample != null) {
                existingPod.photoPath = storedSample.relativePath
                existingPod.photoContentType = storedSample.contentType
                existingPod.photoSizeBytes = storedSample.sizeBytes
                tripPods.save(existingPod)
            } else {
                existingPod
            }
        }

        val sampleBytes = loadSamplePodBytes()
        if (podVerificationService != null &&
            podVerificationRepository != null &&
            podVerificationRepository.findTopByTripIdOrderByAuditedAtDesc(tripId) == null &&
            storedSample != null &&
            sampleBytes != null
        ) {
            val audit = podVerificationService.evaluateAudit(
                imageBytes = sampleBytes,
                contentType = storedSample.contentType,
                captureSource = "MOBILE_CAMERA",
                waybillHint = trip.code
            )
            podVerificationService.persistVerification(
                PodAuditRequest(
                    tripId = tripId,
                    podId = pod.id,
                    recipientName = pod.recipientName,
                    driverUsername = trip.driverUsername,
                    captureLatitude = pod.latitude,
                    captureLongitude = pod.longitude,
                    captureSource = "MOBILE_CAMERA",
                    imageBytes = sampleBytes,
                    contentType = storedSample.contentType,
                    photoPath = storedSample.relativePath,
                    waybillHint = trip.code
                ),
                audit
            )
        }
    }

    private fun seedAssignedTrip(vehicle: Vehicle, now: Instant) {
        val existing = trips.findByCode("TRP-DEMO-003")
        if (existing != null) {
            var dirty = ensureFreshTrackingToken(existing, now)
            if (existing.originLatitude == null || existing.destinationLatitude == null) {
                existing.originLatitude = -6.2980
                existing.originLongitude = 107.1450
                existing.destinationLatitude = -6.1045
                existing.destinationLongitude = 106.8805
                dirty = true
            }
            if (dirty) {
                trips.save(existing)
            }
            return
        }
        if (vehicle.status != VehicleStatus.AVAILABLE) {
            return
        }
        trips.save(
            Trip(
                code = "TRP-DEMO-003",
                origin = "Cikarang Dry Port, Bekasi",
                destination = "Pelabuhan Tanjung Priok, Jakarta Utara",
                originLatitude = -6.2980,
                originLongitude = 107.1450,
                destinationLatitude = -6.1045,
                destinationLongitude = 106.8805,
                vehiclePlate = vehicle.plateNumber,
                driverUsername = "demo_driver",
                status = TripStatus.ASSIGNED,
                etaMinutes = 55,
                trackingToken = trackingTokenService.generateToken(),
                trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            )
        )
        vehicle.status = VehicleStatus.ON_TRIP
        vehicles.save(vehicle)
    }

    private fun seedDemoSafetyProfiles(now: Instant) {
        val repo = safetyProfiles ?: return
        val baselines = listOf(
            DriverSafetyProfile(
                driverUsername = "demo_driver",
                safetyScore = DriverSafetyService.computeScore(1, 0, 0),
                harshBrakingCount = 1,
                rapidAccelerationCount = 0,
                overspeedCount = 0,
                totalTelemetryPings = 48L,
                lastEventAt = now.minus(2, ChronoUnit.HOURS),
                updatedAt = now.minus(5, ChronoUnit.MINUTES)
            ),
            DriverSafetyProfile(
                driverUsername = "demo_driver2",
                safetyScore = DriverSafetyService.computeScore(1, 1, 1),
                harshBrakingCount = 1,
                rapidAccelerationCount = 1,
                overspeedCount = 1,
                totalTelemetryPings = 34L,
                lastEventAt = now.minus(5, ChronoUnit.HOURS),
                updatedAt = now.minus(12, ChronoUnit.MINUTES)
            )
        )
        baselines.forEach { baseline ->
            val existing = repo.findById(baseline.driverUsername).orElse(null)
            if (existing == null) {
                repo.save(baseline)
            } else if (
                existing.totalTelemetryPings < DEMO_SAFETY_MIN_PINGS &&
                existing.harshBrakingCount == 0 &&
                existing.rapidAccelerationCount == 0 &&
                existing.overspeedCount == 0
            ) {
                existing.safetyScore = baseline.safetyScore
                existing.harshBrakingCount = baseline.harshBrakingCount
                existing.rapidAccelerationCount = baseline.rapidAccelerationCount
                existing.overspeedCount = baseline.overspeedCount
                existing.totalTelemetryPings = baseline.totalTelemetryPings
                existing.lastEventAt = baseline.lastEventAt
                existing.updatedAt = baseline.updatedAt
                repo.save(existing)
            }
        }
    }

    /**
     * Keeps all showcase trips healthy across container redeploys:
     * - Extends expiring/expired public tracking tokens so demo links never return 410 Gone.
     * - Restores missing POD image files on ephemeral container volumes so photos never return 404.
     * - Cleans up legacy scratch test entries (`juejs`, `PWA_CAMERA_BRIDGE`).
     */
    private fun refreshExpiringTrackingTokensAndDemoPods(now: Instant) {
        val allTrips = trips.findAllByOrderByIdDesc()
        allTrips.forEach { trip ->
            if (ensureFreshTrackingToken(trip, now)) {
                trips.save(trip)
            }
            val tripId = trip.id ?: return@forEach
            val pod = tripPods.findByTripId(tripId) ?: return@forEach
            var podDirty = false

            if (pod.recipientName.equals("juejs", ignoreCase = true) || pod.recipientName.isBlank()) {
                pod.recipientName = "PT Nusantara Logistics Receiving"
                podDirty = true
            }

            if (pod.photoPath != null && podStorage != null && !podStorage.exists(pod.photoPath!!)) {
                val restored = restoreSamplePodPhoto(tripId)
                if (restored != null) {
                    pod.photoPath = restored.relativePath
                    pod.photoContentType = restored.contentType
                    pod.photoSizeBytes = restored.sizeBytes
                    podDirty = true
                }
            }

            if (podDirty) {
                tripPods.save(pod)
            }

            podVerificationRepository?.findTopByTripIdOrderByAuditedAtDesc(tripId)?.let { verification ->
                var verDirty = false
                if (verification.captureSource.equals("PWA_CAMERA_BRIDGE", ignoreCase = true)) {
                    verification.captureSource = "MOBILE_CAMERA"
                    verDirty = true
                }
                if (verification.recipientName.equals("juejs", ignoreCase = true)) {
                    verification.recipientName = pod.recipientName
                    verDirty = true
                }
                if (verDirty) {
                    podVerificationRepository.save(verification)
                }
            }
        }
    }

    private fun ensureFreshTrackingToken(trip: Trip, now: Instant): Boolean {
        val renewThreshold = now.plus(TRACKING_RENEW_WINDOW_HOURS, ChronoUnit.HOURS)
        val expiresAt = trip.trackingTokenExpiresAt
        if (trip.trackingToken.isNullOrBlank()) {
            trip.trackingToken = trackingTokenService.generateToken()
            trip.trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            return true
        }
        if (expiresAt == null || expiresAt.isBefore(renewThreshold)) {
            trip.trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            return true
        }
        return false
    }

    private fun isStaleOrInvalidDemoLocation(trip: Trip, now: Instant): Boolean {
        val lat = trip.latitude ?: return true
        val lng = trip.longitude ?: return true
        val outOfIndonesia = lat < -11.5 || lat > 6.5 || lng < 94.0 || lng > 142.0
        val lastAt = trip.lastLocationAt ?: return true
        val stale = lastAt.isBefore(now.minus(15, ChronoUnit.MINUTES))
        return outOfIndonesia || stale
    }

    private fun restoreSamplePodPhoto(tripId: Long) =
        podStorage?.let { storage ->
            val bytes = loadSamplePodBytes() ?: return@let null
            runCatching {
                storage.storeBytes("demo-pod-trip-$tripId.jpg", "image/jpeg", bytes)
            }.onFailure { err ->
                log.warn("Could not restore demo POD photo for trip {}: {}", tripId, err.message)
            }.getOrNull()
        }

    private fun loadSamplePodBytes(): ByteArray? =
        runCatching {
            val resource = ClassPathResource(SAMPLE_POD_CLASSPATH)
            if (resource.exists()) resource.inputStream.use { it.readBytes() } else null
        }.getOrNull()

    companion object {
        const val DEMO_PASSWORD = "FlowDemo!2026"
        private const val TRACKING_RENEW_WINDOW_HOURS = 48L
        private const val DEMO_SAFETY_MIN_PINGS = 10L
        private const val SAMPLE_POD_CLASSPATH = "demo/sample-pod-delivery.jpg"
    }
}
