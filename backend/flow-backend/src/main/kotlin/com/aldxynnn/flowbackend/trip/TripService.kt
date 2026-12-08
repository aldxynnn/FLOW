package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.ops.BufferedTelemetryEntry
import com.aldxynnn.flowbackend.ops.TelemetryBatchWriter
import com.aldxynnn.flowbackend.pod.PodAuditRequest
import com.aldxynnn.flowbackend.pod.PodVerificationService
import com.aldxynnn.flowbackend.safety.DriverSafetyService
import com.aldxynnn.flowbackend.safety.SafetyTelemetryDelta
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.micrometer.core.instrument.MeterRegistry
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.multipart.MultipartFile
import java.time.Instant
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Service
class TripService(
    private val trips: TripRepository,
    private val users: UserRepository,
    private val vehicles: VehicleRepository,
    private val broadcaster: OpsEventBroadcaster,
    private val locationHistory: TripLocationRepository,
    private val pods: TripPodRepository,
    private val issues: TripIssueRepository,
    private val podStorage: PodStorageService,
    private val auditService: AuditService,
    private val meterRegistry: MeterRegistry,
    private val trackingTokenService: TrackingTokenService,
    private val podVerificationService: PodVerificationService,
    private val geofenceService: GeofenceService? = null,
    private val coldChainAnomalyService: ColdChainAnomalyService? = null,
    private val telemetryBatchWriter: TelemetryBatchWriter? = null,
    private val driverSafetyService: DriverSafetyService? = null
) {
    @Transactional(readOnly = true)
    fun listFor(username: String, role: Role): List<TripResponse> {
        val source = if (role == Role.DRIVER) {
            trips.findAllByDriverUsernameOrderByIdDesc(username)
        } else {
            trips.findAllByOrderByIdDesc()
        }
        return source.map(TripResponse::from)
    }

    @Transactional(readOnly = true)
    fun getById(id: Long, username: String, role: Role): TripResponse {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        return TripResponse.from(trip)
    }

    @Transactional
    fun create(request: CreateTripRequest): TripResponse {
        val driver = users.findByUsername(request.driverUsername.trim())
        require(driver?.role == Role.DRIVER && driver.enabled) { "Enabled driver not found" }
        val normalizedPlate = request.vehiclePlate.trim().uppercase()
        val vehicle = vehicles.findForUpdateByPlateNumber(normalizedPlate)
            ?: throw NoSuchElementException("Vehicle not found")
        require(vehicle.status == VehicleStatus.AVAILABLE) { "Vehicle is not available" }
        val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val code = "TRP-${System.currentTimeMillis()}-$suffix"
        val now = Instant.now()
        val trip = trips.save(
            Trip(
                code = code,
                origin = request.origin.trim(),
                destination = request.destination.trim(),
                vehiclePlate = normalizedPlate,
                driverUsername = request.driverUsername.trim(),
                etaMinutes = request.etaMinutes ?: 0,
                trackingToken = trackingTokenService.generateToken(),
                trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            )
        )
        vehicle.status = VehicleStatus.ON_TRIP
        vehicles.save(vehicle)

        meterRegistry.counter("flow.trips.transitions.total", "action", "create").increment()
        auditService.record(
            action = "TRIP_CREATED",
            entityType = "TRIP",
            entityId = trip.id?.toString(),
            details = "Created trip ${trip.code} (${trip.vehiclePlate} -> ${trip.driverUsername})"
        )
        return TripResponse.from(trip).also { broadcastAfterCommit("trip.created", it) }
    }

    @Transactional
    fun issueTrackingToken(id: Long): TripResponse {
        val trip = get(id)
        val now = Instant.now()
        val existingExpiry = trip.trackingTokenExpiresAt
        if (trip.trackingToken.isNullOrBlank() || (existingExpiry != null && existingExpiry.isBefore(now))) {
            trip.trackingToken = trackingTokenService.generateToken()
            trip.trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            trips.save(trip)
            auditService.record(
                action = "TRIP_TRACKING_TOKEN_ISSUED",
                entityType = "TRIP",
                entityId = trip.id?.toString(),
                details = "Issued public tracking link for ${trip.code}"
            )
        }
        return TripResponse.from(trip)
    }

    @Transactional
    fun assign(id: Long, request: AssignTripRequest): TripResponse {
        val driver = users.findByUsername(request.driverUsername.trim())
        require(driver?.role == Role.DRIVER && driver.enabled) { "Enabled driver not found" }
        val trip = get(id)
        require(trip.status !in NON_REASSIGNABLE_STATUSES) {
            "Trip in status ${trip.status} cannot be reassigned"
        }
        val previousDriver = trip.driverUsername
        trip.driverUsername = request.driverUsername.trim()
        trip.status = TripStatus.ASSIGNED
        val saved = trips.save(trip)

        meterRegistry.counter("flow.trips.transitions.total", "action", "assign").increment()
        auditService.record(
            action = "TRIP_ASSIGNED",
            entityType = "TRIP",
            entityId = saved.id?.toString(),
            details = "Reassigned trip ${saved.code} from $previousDriver to ${saved.driverUsername}"
        )
        return TripResponse.from(saved).also { broadcastAfterCommit("trip.assigned", it) }
    }

    @Transactional
    fun start(id: Long, username: String): TripResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.ASSIGNED) { "Trip cannot be started from status ${trip.status}" }
        trip.status = TripStatus.IN_PROGRESS
        vehicles.findByPlateNumber(trip.vehiclePlate)?.let { it.status = VehicleStatus.ON_TRIP; vehicles.save(it) }
        trip.startedAt = Instant.now()
        val saved = trips.save(trip)

        meterRegistry.counter("flow.trips.transitions.total", "action", "start").increment()
        auditService.record(
            action = "TRIP_STARTED",
            entityType = "TRIP",
            entityId = saved.id?.toString(),
            details = "Driver $username started trip ${saved.code}"
        )
        return TripResponse.from(saved).also { broadcastAfterCommit("trip.started", it) }
    }

    @Transactional
    fun complete(id: Long, username: String): TripResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.IN_PROGRESS) { "Trip must be in progress before completion" }
        trip.status = TripStatus.COMPLETED
        vehicles.findByPlateNumber(trip.vehiclePlate)?.let {
            if (it.status == VehicleStatus.ON_TRIP) {
                it.status = VehicleStatus.AVAILABLE
                vehicles.save(it)
            }
        }
        trip.completedAt = Instant.now()
        trip.etaMinutes = 0
        val saved = trips.save(trip)

        meterRegistry.counter("flow.trips.transitions.total", "action", "complete").increment()
        auditService.record(
            action = "TRIP_COMPLETED",
            entityType = "TRIP",
            entityId = saved.id?.toString(),
            details = "Driver $username completed trip ${saved.code}"
        )
        return TripResponse.from(saved).also { broadcastAfterCommit("trip.completed", it) }
    }

    @Transactional
    fun cancel(id: Long, role: Role, request: CancelTripRequest?): TripResponse {
        val trip = get(id)
        if (trip.status == TripStatus.COMPLETED || trip.status == TripStatus.CANCELLED) {
            throw ConflictException("Trip in status ${trip.status} cannot be cancelled")
        }
        if (trip.status == TripStatus.IN_PROGRESS && role == Role.DISPATCHER) {
            throw AccessDeniedException("Only ADMIN or FLEET_MANAGER can cancel an in-progress trip")
        }

        trip.status = TripStatus.CANCELLED
        trip.etaMinutes = 0
        vehicles.findByPlateNumber(trip.vehiclePlate)?.let {
            if (it.status == VehicleStatus.ON_TRIP) {
                it.status = VehicleStatus.AVAILABLE
                vehicles.save(it)
            }
        }
        val saved = trips.save(trip)

        meterRegistry.counter("flow.trips.transitions.total", "action", "cancel").increment()
        val reason = request?.reason?.trim()?.takeIf { it.isNotEmpty() }
        auditService.record(
            action = "TRIP_CANCELLED",
            entityType = "TRIP",
            entityId = saved.id?.toString(),
            details = "Cancelled trip ${saved.code}" + (reason?.let { " (reason: $it)" } ?: "")
        )
        return TripResponse.from(saved).also { broadcastAfterCommit("trip.cancelled", it) }
    }

    @Transactional
    fun location(
        id: Long,
        username: String,
        request: LocationRequest,
        idempotencyKey: String? = null
    ): TripResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.IN_PROGRESS) { "Location can only be updated for an active trip" }
        validateCoordinates(request.latitude, request.longitude)
        val now = Instant.now()
        val tripId = requireNotNull(trip.id)

        // Idempotent retry protection: never double-count safety events or duplicate buffered points
        if (driverSafetyService != null && !idempotencyKey.isNullOrBlank()) {
            val claimed = driverSafetyService.claimIdempotencyKey(idempotencyKey, username, tripId, now)
            if (!claimed) {
                return TripResponse.from(trip)
            }
        }

        trip.latitude = request.latitude
        trip.longitude = request.longitude
        trip.lastLocationAt = now
        if (telemetryBatchWriter != null) {
            telemetryBatchWriter.enqueue(
                BufferedTelemetryEntry(
                    source = "DRIVER_API",
                    tripId = tripId,
                    subjectId = "TRIP-$tripId",
                    latitude = request.latitude,
                    longitude = request.longitude,
                    recordedAt = now,
                    cargoTempCelsius = request.cargoTempCelsius,
                    doorOpen = request.doorOpen,
                    fuelPercent = request.fuelPercent
                )
            )
        } else {
            locationHistory.save(
                TripLocation(
                    tripId = tripId,
                    latitude = request.latitude,
                    longitude = request.longitude,
                    recordedAt = now,
                    cargoTempCelsius = request.cargoTempCelsius,
                    doorOpen = request.doorOpen,
                    fuelPercent = request.fuelPercent
                )
            )
            Unit
        }

        runCatching {
            driverSafetyService?.recordTelemetrySafety(
                driverUsername = username,
                delta = SafetyTelemetryDelta(
                    harshBrakingCount = request.harshBrakingCount ?: 0,
                    rapidAccelerationCount = request.rapidAccelerationCount ?: 0,
                    overspeedCount = request.overspeedCount ?: 0
                ),
                now = now
            )
        }

        val containingGeofences = runCatching {
            geofenceService?.evaluateTelemetry(
                subjectId = "TRIP-${trip.id}",
                vehiclePlate = trip.vehiclePlate,
                tripCode = trip.code,
                latitude = request.latitude,
                longitude = request.longitude,
                now = now
            ) ?: emptyList()
        }.getOrDefault(emptyList())

        if (request.cargoTempCelsius != null || request.doorOpen == true) {
            runCatching {
                coldChainAnomalyService?.evaluateTelemetry(
                    subjectId = "TRIP-${trip.id}",
                    vehiclePlate = trip.vehiclePlate,
                    tripCode = trip.code,
                    isColdChain = request.cargoTempCelsius != null,
                    latitude = request.latitude,
                    longitude = request.longitude,
                    cargoTempCelsius = request.cargoTempCelsius,
                    doorOpen = request.doorOpen,
                    fuelPercent = request.fuelPercent,
                    containingGeofences = containingGeofences,
                    now = now
                )
            }
        }
        meterRegistry.counter("flow.trips.locations.total").increment()
        return TripResponse.from(trips.save(trip)).also { broadcastAfterCommit("trip.location", it) }
    }

    @Transactional(readOnly = true)
    fun locations(id: Long, username: String, role: Role): List<TripLocationResponse> {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        val persisted = locationHistory.findAllByTripIdOrderByRecordedAtAsc(id)
        val pending = telemetryBatchWriter?.pendingLocationsForTrip(id).orEmpty()
        val combined = if (pending.isEmpty()) {
            persisted
        } else {
            (persisted + pending).sortedBy { it.recordedAt }
        }
        if (combined.isNotEmpty()) {
            return combined.map(TripLocationResponse::from)
        }

        val latitude = trip.latitude
        val longitude = trip.longitude
        val recordedAt = trip.lastLocationAt
        return if (latitude != null && longitude != null && recordedAt != null) {
            listOf(
                TripLocationResponse(
                    latitude = latitude,
                    longitude = longitude,
                    recordedAt = recordedAt
                )
            )
        } else {
            emptyList()
        }
    }

    @Transactional(readOnly = true)
    fun route(id: Long, username: String, role: Role): TripRouteResponse {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        val points = locations(id, username, role)
        val coordinates = points.map { listOf(it.longitude, it.latitude) }
        val totalDistanceMeters = calculateTotalDistanceMeters(points)
        return TripRouteResponse(
            tripId = requireNotNull(trip.id),
            tripCode = trip.code,
            status = trip.status,
            pointCount = points.size,
            totalDistanceMeters = totalDistanceMeters,
            startedAt = trip.startedAt,
            completedAt = trip.completedAt,
            coordinates = coordinates,
            points = points
        )
    }

    @Transactional
    fun submitPod(
        id: Long,
        username: String,
        recipientName: String,
        notes: String?,
        latitude: Double?,
        longitude: Double?,
        photo: MultipartFile?,
        captureSource: String = "MOBILE_CAMERA",
        cameraMetadata: String? = null
    ): TripPodResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        if (trip.status != TripStatus.IN_PROGRESS && trip.status != TripStatus.COMPLETED) {
            throw ConflictException("Proof of delivery can only be submitted for IN_PROGRESS or COMPLETED trips")
        }
        val cleanRecipient = recipientName.trim()
        require(cleanRecipient.isNotEmpty() && cleanRecipient.length <= 120) {
            "Recipient name must be between 1 and 120 characters"
        }
        if (latitude != null || longitude != null) {
            require(latitude != null && longitude != null) { "Both latitude and longitude are required together" }
            validateCoordinates(latitude, longitude)
        }
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }
        require(cleanNotes == null || cleanNotes.length <= MAX_POD_NOTES_LENGTH) {
            "POD notes must be at most $MAX_POD_NOTES_LENGTH characters"
        }

        val existing = pods.findByTripId(id)
        val photoBytes = if (photo != null && !photo.isEmpty) photo.bytes else null
        val storedPhoto = if (photo != null && !photo.isEmpty) {
            podStorage.store(id, photo)
        } else {
            null
        }

        val pod = existing ?: TripPod(
            tripId = id,
            recipientName = cleanRecipient,
            submittedBy = username
        )
        val oldPhotoPath = pod.photoPath
        pod.recipientName = cleanRecipient
        pod.notes = cleanNotes
        pod.latitude = latitude
        pod.longitude = longitude
        pod.submittedBy = username
        pod.submittedAt = Instant.now()
        if (storedPhoto != null) {
            pod.photoPath = storedPhoto.relativePath
            pod.photoContentType = storedPhoto.contentType
            pod.photoSizeBytes = storedPhoto.sizeBytes
        }

        val saved = try {
            pods.save(pod)
        } catch (ex: RuntimeException) {
            // Never leave orphaned uploads on disk when persisting the POD fails.
            storedPhoto?.let { runCatching { podStorage.deleteIfExists(it.relativePath) } }
            throw ex
        }
        if (storedPhoto != null && oldPhotoPath != null && oldPhotoPath != storedPhoto.relativePath) {
            runCatching { podStorage.deleteIfExists(oldPhotoPath) }
        }

        auditService.record(
            action = "TRIP_POD_SUBMITTED",
            entityType = "TRIP",
            entityId = id.toString(),
            details = "Submitted POD for ${trip.code} (recipient=${saved.recipientName}, hasPhoto=${saved.photoPath != null})"
        )

        val destCoords = podVerificationService.resolveDestinationCoordinates(
            destination = trip.destination,
            fallbackLat = trip.latitude,
            fallbackLng = trip.longitude
        )
        val effectiveMeta = cameraMetadata?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (storedPhoto != null) "source=$captureSource;mime=${storedPhoto.contentType};size=${storedPhoto.sizeBytes}" else null

        val verification = podVerificationService.runAndPersist(
            PodAuditRequest(
                tripId = id,
                podId = saved.id,
                recipientName = saved.recipientName,
                driverUsername = trip.driverUsername,
                captureLatitude = latitude ?: trip.latitude,
                captureLongitude = longitude ?: trip.longitude,
                destinationLatitude = destCoords?.lat,
                destinationLongitude = destCoords?.lng,
                captureSource = captureSource,
                cameraMetadata = effectiveMeta,
                imageBytes = photoBytes,
                contentType = storedPhoto?.contentType,
                photoPath = storedPhoto?.relativePath,
                waybillHint = trip.code
            )
        )

        val response = TripPodResponse.from(saved, trip.driverUsername, verification)
        broadcastAfterCommit("trip.pod", response)
        return response
    }

    @Transactional(readOnly = true)
    fun getPod(id: Long, username: String, role: Role): TripPodResponse {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        val pod = pods.findByTripId(id) ?: throw NoSuchElementException("Proof of delivery not found")
        val verification = podVerificationService.latestForTrip(id)
        return TripPodResponse.from(pod, trip.driverUsername, verification)
    }

    @Transactional(readOnly = true)
    fun getPodPhoto(id: Long, username: String, role: Role): Pair<String, ByteArray> {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        val pod = pods.findByTripId(id) ?: throw NoSuchElementException("Proof of delivery not found")
        val path = pod.photoPath ?: throw NoSuchElementException("POD photo not found")
        val contentType = pod.photoContentType ?: "application/octet-stream"
        return contentType to podStorage.load(path)
    }

    @Transactional
    fun reportIssue(id: Long, username: String, request: ReportTripIssueRequest): TripIssueResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        if (trip.status != TripStatus.ASSIGNED && trip.status != TripStatus.IN_PROGRESS) {
            throw ConflictException("Issues can only be reported on ASSIGNED or IN_PROGRESS trips")
        }
        if (request.latitude != null || request.longitude != null) {
            require(request.latitude != null && request.longitude != null) {
                "Both latitude and longitude are required together"
            }
            validateCoordinates(request.latitude, request.longitude)
        }

        val saved = issues.save(
            TripIssue(
                tripId = id,
                category = request.category,
                severity = request.severity ?: TripIssueSeverity.MEDIUM,
                status = TripIssueStatus.OPEN,
                description = request.description.trim(),
                latitude = request.latitude,
                longitude = request.longitude,
                reportedBy = username,
                reportedAt = Instant.now()
            )
        )
        meterRegistry.counter("flow.trips.issues.total", "category", saved.category.name).increment()
        auditService.record(
            action = "TRIP_ISSUE_REPORTED",
            entityType = "TRIP_ISSUE",
            entityId = saved.id?.toString(),
            details = "Driver $username reported ${saved.category} (${saved.severity}) on ${trip.code}"
        )

        val response = TripIssueResponse.from(saved, trip)
        broadcastAfterCommit("trip.issue.reported", response)
        return response
    }

    @Transactional(readOnly = true)
    fun listIssues(id: Long, username: String, role: Role): List<TripIssueResponse> {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        return issues.findAllByTripIdOrderByReportedAtDesc(id).map { TripIssueResponse.from(it, trip) }
    }

    @Transactional
    fun updateIssue(
        id: Long,
        issueId: Long,
        actorUsername: String,
        request: UpdateTripIssueRequest
    ): TripIssueResponse {
        val trip = get(id)
        val issue = issues.findById(issueId).orElseThrow { NoSuchElementException("Trip issue not found") }
        if (issue.tripId != id) {
            throw NoSuchElementException("Trip issue not found")
        }
        issue.status = request.status
        request.resolutionNote?.trim()?.takeIf { it.isNotEmpty() }?.let { issue.resolutionNote = it }
        if (request.status == TripIssueStatus.RESOLVED) {
            issue.resolvedBy = actorUsername
            issue.resolvedAt = Instant.now()
        } else if (request.status == TripIssueStatus.OPEN) {
            issue.resolvedBy = null
            issue.resolvedAt = null
        }
        val saved = issues.save(issue)
        auditService.record(
            action = "TRIP_ISSUE_UPDATED",
            entityType = "TRIP_ISSUE",
            entityId = saved.id?.toString(),
            details = "Updated issue #${saved.id} on ${trip.code} to ${saved.status}"
        )

        val response = TripIssueResponse.from(saved, trip)
        broadcastAfterCommit("trip.issue.updated", response)
        return response
    }

    @Transactional
    fun exportCsv(
        status: TripStatus?,
        driverUsername: String?,
        vehiclePlate: String?,
        from: Instant?,
        to: Instant?
    ): String {
        val spec = Specification<Trip> { root, _, cb ->
            val predicates = mutableListOf<Predicate>()
            if (status != null) {
                predicates += cb.equal(root.get<TripStatus>("status"), status)
            }
            if (!driverUsername.isNullOrBlank()) {
                predicates += cb.equal(root.get<String>("driverUsername"), driverUsername.trim())
            }
            if (!vehiclePlate.isNullOrBlank()) {
                predicates += cb.equal(root.get<String>("vehiclePlate"), vehiclePlate.trim().uppercase())
            }
            if (from != null) {
                predicates += cb.greaterThanOrEqualTo(root.get("startedAt"), from)
            }
            if (to != null) {
                predicates += cb.lessThanOrEqualTo(root.get("startedAt"), to)
            }
            cb.and(*predicates.toTypedArray())
        }

        val rows = trips.findAll(spec, Sort.by(Sort.Order.desc("id")))
        val tripIds = rows.mapNotNull { it.id }
        val podTripIds = if (tripIds.isEmpty()) emptySet() else pods.findAllByTripIdIn(tripIds).map { it.tripId }.toSet()
        val openIssueCounts = if (tripIds.isEmpty()) {
            emptyMap()
        } else {
            issues.findAllByTripIdInAndStatusNot(tripIds, TripIssueStatus.RESOLVED)
                .groupingBy { it.tripId }
                .eachCount()
        }

        val sb = StringBuilder()
        sb.appendLine("id,code,origin,destination,vehiclePlate,driverUsername,status,etaMinutes,startedAt,completedAt,latitude,longitude,lastLocationAt,hasPod,openIssues")
        rows.forEach { t ->
            val tid = requireNotNull(t.id)
            sb.append(tid).append(',')
                .append(csvText(t.code)).append(',')
                .append(csvText(t.origin)).append(',')
                .append(csvText(t.destination)).append(',')
                .append(csvText(t.vehiclePlate)).append(',')
                .append(csvText(t.driverUsername)).append(',')
                .append(t.status.name).append(',')
                .append(t.etaMinutes).append(',')
                .append(t.startedAt?.toString() ?: "").append(',')
                .append(t.completedAt?.toString() ?: "").append(',')
                .append(t.latitude?.toString() ?: "").append(',')
                .append(t.longitude?.toString() ?: "").append(',')
                .append(t.lastLocationAt?.toString() ?: "").append(',')
                .append(tid in podTripIds).append(',')
                .append(openIssueCounts[tid] ?: 0)
                .append('\n')
        }

        auditService.record(
            action = "TRIP_CSV_EXPORTED",
            entityType = "TRIP",
            details = "Exported ${rows.size} trip rows (status=$status, driver=$driverUsername, plate=$vehiclePlate)"
        )
        return sb.toString()
    }

    private fun csvText(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in FORMULA_PREFIXES) {
            "'$raw"
        } else {
            raw
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun validateCoordinates(latitude: Double, longitude: Double) {
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitude out of range" }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitude out of range" }
    }

    private fun calculateTotalDistanceMeters(points: List<TripLocationResponse>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until points.size) {
            total += haversineMeters(
                points[i - 1].latitude,
                points[i - 1].longitude,
                points[i].latitude,
                points[i].longitude
            )
        }
        return total
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    private fun ensureAssignedDriver(trip: Trip, username: String) {
        if (trip.driverUsername != username) {
            throw AccessDeniedException("Trip is not assigned to this driver")
        }
    }

    private fun broadcastAfterCommit(type: String, payload: Any) {
        if (TransactionSynchronizationManager.isSynchronizationActive() &&
            TransactionSynchronizationManager.isActualTransactionActive()
        ) {
            TransactionSynchronizationManager.registerSynchronization(
                object : TransactionSynchronization {
                    override fun afterCommit() {
                        broadcaster.broadcast(type, payload)
                    }
                }
            )
        } else {
            broadcaster.broadcast(type, payload)
        }
    }

    private fun get(id: Long): Trip = trips.findById(id).orElseThrow { NoSuchElementException("Trip not found") }

    companion object {
        private val NON_REASSIGNABLE_STATUSES = setOf(
            TripStatus.IN_PROGRESS,
            TripStatus.COMPLETED,
            TripStatus.CANCELLED
        )
        private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\t', '\r')
        const val MAX_POD_NOTES_LENGTH = 1000
    }
}
