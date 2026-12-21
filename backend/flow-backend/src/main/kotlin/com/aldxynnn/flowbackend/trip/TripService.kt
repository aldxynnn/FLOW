package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.common.runAfterCommit
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.ops.BufferedTelemetryEntry
import com.aldxynnn.flowbackend.ops.GeoMath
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
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.multipart.MultipartFile
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class TripService @Autowired constructor(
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
    private val telemetryBatchWriter: TelemetryBatchWriter? = null,
    private val driverSafetyService: DriverSafetyService? = null,
    transactionManager: PlatformTransactionManager? = null
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val txTemplate: TransactionTemplate? = transactionManager?.let { TransactionTemplate(it) }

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
        val hasPartialOrigin = (request.originLatitude == null) != (request.originLongitude == null)
        val hasPartialDestination = (request.destinationLatitude == null) != (request.destinationLongitude == null)
        require(!hasPartialOrigin) { "Both originLatitude and originLongitude must be provided together" }
        require(!hasPartialDestination) { "Both destinationLatitude and destinationLongitude must be provided together" }
        val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val code = "TRP-${System.currentTimeMillis()}-$suffix"
        val now = Instant.now()
        val trip = trips.save(
            Trip(
                code = code,
                origin = request.origin.trim(),
                destination = request.destination.trim(),
                originLatitude = request.originLatitude,
                originLongitude = request.originLongitude,
                destinationLatitude = request.destinationLatitude,
                destinationLongitude = request.destinationLongitude,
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
        return TripResponse.from(trip).also { runAfterCommit { broadcaster.broadcast("trip.created", it) } }
    }

    @Transactional
    fun issueTrackingToken(id: Long): TripResponse {
        val trip = getForUpdate(id)
        val now = Instant.now()
        val existingExpiry = trip.trackingTokenExpiresAt
        val renewThreshold = now.plus(TRACKING_RENEW_WINDOW_HOURS, ChronoUnit.HOURS)
        if (trip.trackingToken.isNullOrBlank() || existingExpiry == null || existingExpiry.isBefore(renewThreshold)) {
            if (trip.trackingToken.isNullOrBlank() || existingExpiry == null || existingExpiry.isBefore(now)) {
                trip.trackingToken = trackingTokenService.generateToken()
            }
            trip.trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
            trips.save(trip)
            auditService.record(
                action = "TRIP_TRACKING_TOKEN_ISSUED",
                entityType = "TRIP",
                entityId = trip.id?.toString(),
                details = "Issued or renewed public tracking link for ${trip.code}"
            )
        }
        return TripResponse.from(trip)
    }

    @Transactional
    fun assign(id: Long, request: AssignTripRequest): TripResponse {
        val driver = users.findByUsername(request.driverUsername.trim())
        require(driver?.role == Role.DRIVER && driver.enabled) { "Enabled driver not found" }
        val trip = getForUpdate(id)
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
        return TripResponse.from(saved).also { runAfterCommit { broadcaster.broadcast("trip.assigned", it) } }
    }

    @Transactional
    fun start(id: Long, username: String): TripResponse {
        val trip = getForUpdate(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.ASSIGNED) { "Trip cannot be started from status ${trip.status}" }
        trip.status = TripStatus.IN_PROGRESS
        lockVehicleByPlate(trip.vehiclePlate)?.let {
            it.status = VehicleStatus.ON_TRIP
            vehicles.save(it)
        }
        trip.startedAt = Instant.now()
        val saved = trips.save(trip)

        meterRegistry.counter("flow.trips.transitions.total", "action", "start").increment()
        auditService.record(
            action = "TRIP_STARTED",
            entityType = "TRIP",
            entityId = saved.id?.toString(),
            details = "Driver $username started trip ${saved.code}"
        )
        return TripResponse.from(saved).also { runAfterCommit { broadcaster.broadcast("trip.started", it) } }
    }

    @Transactional
    fun complete(id: Long, username: String): TripResponse {
        val trip = getForUpdate(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.IN_PROGRESS) { "Trip must be in progress before completion" }
        trip.status = TripStatus.COMPLETED
        lockVehicleByPlate(trip.vehiclePlate)?.let {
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
        val subjectId = "TRIP-${saved.id}"
        return TripResponse.from(saved).also { response ->
            runAfterCommit {
                geofenceService?.clearSubject(subjectId)
                broadcaster.broadcast("trip.completed", response)
            }
        }
    }

    @Transactional
    fun cancel(id: Long, role: Role, request: CancelTripRequest?): TripResponse {
        val trip = getForUpdate(id)
        if (trip.status == TripStatus.COMPLETED || trip.status == TripStatus.CANCELLED) {
            throw ConflictException("Trip in status ${trip.status} cannot be cancelled")
        }
        if (trip.status == TripStatus.IN_PROGRESS && role == Role.DISPATCHER) {
            throw AccessDeniedException("Only ADMIN or FLEET_MANAGER can cancel an in-progress trip")
        }

        trip.status = TripStatus.CANCELLED
        trip.etaMinutes = 0
        lockVehicleByPlate(trip.vehiclePlate)?.let {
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
        val subjectId = "TRIP-${saved.id}"
        return TripResponse.from(saved).also { response ->
            runAfterCommit {
                geofenceService?.clearSubject(subjectId)
                broadcaster.broadcast("trip.cancelled", response)
            }
        }
    }

    @Transactional
    fun location(
        id: Long,
        username: String,
        request: LocationRequest,
        idempotencyKey: String? = null
    ): TripResponse {
        val trip = getForUpdate(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.IN_PROGRESS) { "Location can only be updated for an active trip" }
        validateCoordinates(request.latitude, request.longitude)
        val now = Instant.now()
        val recordedAt = resolveRecordedAt(request.recordedAt, now)
        val tripId = requireNotNull(trip.id)

        // Idempotent retry protection: never double-count safety events or duplicate buffered points
        if (driverSafetyService != null && !idempotencyKey.isNullOrBlank()) {
            val claimed = driverSafetyService.claimIdempotencyKey(idempotencyKey, username, tripId, now)
            if (!claimed) {
                return TripResponse.from(trip)
            }
        }

        // Preserve newest live coordinates when older offline pings replay out of real-time order.
        val currentLastAt = trip.lastLocationAt
        if (currentLastAt == null || !recordedAt.isBefore(currentLastAt)) {
            trip.latitude = request.latitude
            trip.longitude = request.longitude
            trip.lastLocationAt = recordedAt
        }

        val entry = BufferedTelemetryEntry(
            source = "DRIVER_API",
            tripId = tripId,
            subjectId = "TRIP-$tripId",
            latitude = request.latitude,
            longitude = request.longitude,
            recordedAt = recordedAt
        )
        if (telemetryBatchWriter == null) {
            locationHistory.save(
                TripLocation(
                    tripId = tripId,
                    latitude = request.latitude,
                    longitude = request.longitude,
                    recordedAt = recordedAt
                )
            )
        }

        driverSafetyService?.recordTelemetrySafety(
            driverUsername = username,
            delta = SafetyTelemetryDelta(
                harshBrakingCount = request.harshBrakingCount ?: 0,
                rapidAccelerationCount = request.rapidAccelerationCount ?: 0,
                overspeedCount = request.overspeedCount ?: 0
            ),
            now = now
        )

        val savedTrip = trips.save(trip)
        val response = TripResponse.from(savedTrip)
        val plate = savedTrip.vehiclePlate
        val code = savedTrip.code

        meterRegistry.counter("flow.trips.locations.total").increment()
        runAfterCommit {
            telemetryBatchWriter?.enqueue(entry)
            runCatching {
                geofenceService?.evaluateTelemetry(
                    subjectId = "TRIP-$tripId",
                    vehiclePlate = plate,
                    tripCode = code,
                    latitude = request.latitude,
                    longitude = request.longitude,
                    now = recordedAt
                )
            }.onFailure { err ->
                log.warn("Post-commit geofence evaluation failed for trip {}: {}", tripId, err.message)
            }
            broadcaster.broadcast("trip.location", response)
        }
        return response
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

    /**
     * Deliberately NOT `@Transactional` at the outer boundary:
     * 1. Validates inputs, writes the uploaded photo to disk, and runs optional external Gemini Vision
     *    HTTP inspection OUTSIDE any database transaction so HikariCP connections are never held
     *    during external network I/O.
     * 2. Persists POD + verification inside a short atomic transaction.
     * 3. Deletes the previous photo only AFTER commit; deletes the newly uploaded photo on any failure.
     */
    fun submitPod(
        id: Long,
        username: String,
        recipientName: String,
        notes: String?,
        latitude: Double?,
        longitude: Double?,
        photo: MultipartFile?,
        captureSource: String = "MOBILE_CAMERA"
    ): TripPodResponse {
        val tripSnapshot = get(id)
        ensureAssignedDriver(tripSnapshot, username)
        if (tripSnapshot.status != TripStatus.IN_PROGRESS && tripSnapshot.status != TripStatus.COMPLETED) {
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

        val photoBytes = if (photo != null && !photo.isEmpty) photo.bytes else null
        val storedPhoto = if (photo != null && !photo.isEmpty) {
            podStorage.store(id, photo)
        } else {
            null
        }

        return try {
            val precomputedAudit = podVerificationService.evaluateAudit(
                imageBytes = photoBytes,
                contentType = storedPhoto?.contentType,
                captureSource = captureSource,
                waybillHint = tripSnapshot.code
            )

            val persistAction = {
                val trip = getForUpdate(id)
                ensureAssignedDriver(trip, username)
                if (trip.status != TripStatus.IN_PROGRESS && trip.status != TripStatus.COMPLETED) {
                    throw ConflictException("Proof of delivery can only be submitted for IN_PROGRESS or COMPLETED trips")
                }

                val existing = pods.findByTripId(id)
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

                val saved = pods.save(pod)

                auditService.record(
                    action = "TRIP_POD_SUBMITTED",
                    entityType = "TRIP",
                    entityId = id.toString(),
                    details = "Submitted POD for ${trip.code} (recipient=${saved.recipientName}, hasPhoto=${saved.photoPath != null})"
                )

                val verification = podVerificationService.persistVerification(
                    PodAuditRequest(
                        tripId = id,
                        podId = saved.id,
                        recipientName = saved.recipientName,
                        driverUsername = trip.driverUsername,
                        captureLatitude = latitude ?: trip.latitude,
                        captureLongitude = longitude ?: trip.longitude,
                        captureSource = captureSource,
                        imageBytes = photoBytes,
                        contentType = storedPhoto?.contentType,
                        photoPath = storedPhoto?.relativePath,
                        waybillHint = trip.code
                    ),
                    precomputedAudit
                )

                val photoAvailable = saved.photoPath != null
                val response = TripPodResponse.from(saved, trip.driverUsername, verification, photoAvailable)
                runAfterCommit {
                    if (storedPhoto != null && oldPhotoPath != null && oldPhotoPath != storedPhoto.relativePath) {
                        runCatching { podStorage.deleteIfExists(oldPhotoPath) }
                    }
                    broadcaster.broadcast("trip.pod", response)
                }
                response
            }

            txTemplate?.execute { persistAction() } ?: persistAction()
        } catch (ex: RuntimeException) {
            storedPhoto?.let { runCatching { podStorage.deleteIfExists(it.relativePath) } }
            throw ex
        }
    }

    @Transactional(readOnly = true)
    fun getPod(id: Long, username: String, role: Role): TripPodResponse {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        val pod = pods.findByTripId(id) ?: throw NoSuchElementException("Proof of delivery not found")
        val verification = podVerificationService.latestForTrip(id)
        val photoAvailable = pod.photoPath?.let { podStorage.exists(it) } ?: false
        return TripPodResponse.from(pod, trip.driverUsername, verification, photoAvailable)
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
                description = request.description.trim(),
                latitude = request.latitude,
                longitude = request.longitude,
                reportedBy = username,
                reportedAt = Instant.now()
            )
        )

        auditService.record(
            action = "TRIP_ISSUE_REPORTED",
            entityType = "TRIP_ISSUE",
            entityId = saved.id?.toString(),
            details = "Reported ${saved.severity} ${saved.category} issue on ${trip.code}"
        )

        val response = TripIssueResponse.from(saved, trip)
        runAfterCommit { broadcaster.broadcast("trip.issue.reported", response) }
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
        runAfterCommit { broadcaster.broadcast("trip.issue.updated", response) }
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

    private fun resolveRecordedAt(requested: Instant?, now: Instant): Instant {
        if (requested == null) return now
        val minAllowed = now.minus(30, ChronoUnit.DAYS)
        val maxAllowed = now.plus(5, ChronoUnit.MINUTES)
        return when {
            requested.isBefore(minAllowed) -> now
            requested.isAfter(maxAllowed) -> now
            else -> requested
        }
    }

    /**
     * Sums haversine segments but skips physically impossible GPS jumps (multi-km
     * teleports at an implied speed above [MAX_PLAUSIBLE_SPEED_KMH]). Such jumps come from
     * cold GPS fixes, mock locations, or replayed pings from another device; counting them
     * once turned a 150 km Jakarta–Bandung route into 28,000 km on the live demo.
     */
    internal fun calculateTotalDistanceMeters(points: List<TripLocationResponse>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val meters = GeoMath.haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            if (meters > JUMP_MIN_METERS) {
                val seconds = (curr.recordedAt.toEpochMilli() - prev.recordedAt.toEpochMilli()) / 1000.0
                val impliedKmh = if (seconds <= 0.0) Double.POSITIVE_INFINITY else (meters / 1000.0) / (seconds / 3600.0)
                if (impliedKmh > MAX_PLAUSIBLE_SPEED_KMH) continue
            }
            total += meters
        }
        return total
    }

    private fun ensureAssignedDriver(trip: Trip, username: String) {
        if (trip.driverUsername != username) {
            throw AccessDeniedException("Trip is not assigned to this driver")
        }
    }

    private fun lockVehicleByPlate(plateNumber: String) =
        vehicles.findForUpdateByPlateNumber(plateNumber) ?: vehicles.findByPlateNumber(plateNumber)

    private fun getForUpdate(id: Long): Trip =
        trips.findForUpdateById(id) ?: get(id)

    private fun get(id: Long): Trip = trips.findById(id).orElseThrow { NoSuchElementException("Trip not found") }

    companion object {
        private val NON_REASSIGNABLE_STATUSES = setOf(
            TripStatus.IN_PROGRESS,
            TripStatus.COMPLETED,
            TripStatus.CANCELLED
        )
        private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\t', '\r')
        private const val TRACKING_RENEW_WINDOW_HOURS = 24L
        const val MAX_POD_NOTES_LENGTH = 1000

        /** Jumps shorter than this are treated as normal GPS jitter and always counted. */
        private const val JUMP_MIN_METERS = 2_000.0

        /** Highest believable ground speed for a delivery truck, with headroom for GPS error. */
        private const val MAX_PLAUSIBLE_SPEED_KMH = 200.0
    }
}
