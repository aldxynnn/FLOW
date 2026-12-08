package com.aldxynnn.flowbackend.bridge

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.coldchain.ColdChainAnomalyService
import com.aldxynnn.flowbackend.common.GoneException
import com.aldxynnn.flowbackend.geofence.GeofenceService
import com.aldxynnn.flowbackend.ops.BufferedTelemetryEntry
import com.aldxynnn.flowbackend.ops.TelemetryBatchWriter
import com.aldxynnn.flowbackend.pod.PodAuditRequest
import com.aldxynnn.flowbackend.pod.PodVerificationResponse
import com.aldxynnn.flowbackend.pod.PodVerificationService
import com.aldxynnn.flowbackend.trip.PodStorageService
import com.aldxynnn.flowbackend.trip.TripPod
import com.aldxynnn.flowbackend.trip.TripPodRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import java.time.Instant
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@Service
class DriverBridgeService(
    private val tokenService: DriverBridgeTokenService,
    private val trips: TripRepository,
    private val tripPods: TripPodRepository,
    private val podStorage: PodStorageService,
    private val podVerificationService: PodVerificationService,
    private val auditService: AuditService,
    private val broadcaster: OpsEventBroadcaster,
    private val geofenceService: GeofenceService? = null,
    private val coldChainAnomalyService: ColdChainAnomalyService? = null,
    private val telemetryBatchWriter: TelemetryBatchWriter? = null
) {
    private val sessions = ConcurrentHashMap<String, BridgeSessionState>()
    private val counter = AtomicInteger(1)

    fun pairPhone(request: PairPhoneRequest?, issuedBy: String): PairPhoneResponse {
        evictExpiredSessions()
        val now = Instant.now()
        val seq = counter.getAndIncrement()
        val sessionId = "BRG-${seq.toString().padStart(2, '0')}-${UUID.randomUUID().toString().substring(0, 6).uppercase()}"

        val linkedTrip = request?.tripId?.let { trips.findById(it).orElse(null) }
        val driverLabel = request?.driverLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: linkedTrip?.driverUsername
            ?: "Live Phone #${seq.toString().padStart(2, '0')}"
        val vehiclePlate = request?.vehiclePlate?.trim()?.takeIf { it.isNotEmpty() }
            ?: linkedTrip?.vehiclePlate
            ?: "B 99${(seq % 100).toString().padStart(2, '0')} PWA"
        val destinationName = request?.destinationName?.trim()?.takeIf { it.isNotEmpty() }
            ?: linkedTrip?.destination
            ?: "Jakarta Logistics Hub"

        val resolvedDest = if (request?.destinationLat != null && request.destinationLng != null) {
            request.destinationLat to request.destinationLng
        } else {
            val resolved = podVerificationService.resolveDestinationCoordinates(
                destination = destinationName,
                fallbackLat = linkedTrip?.latitude ?: DEFAULT_DEST_LAT,
                fallbackLng = linkedTrip?.longitude ?: DEFAULT_DEST_LNG
            )
            (resolved?.lat ?: DEFAULT_DEST_LAT) to (resolved?.lng ?: DEFAULT_DEST_LNG)
        }

        val issued = tokenService.issueToken(sessionId, now)
        val state = BridgeSessionState(
            sessionId = sessionId,
            driverLabel = driverLabel,
            vehiclePlate = vehiclePlate,
            tripId = linkedTrip?.id,
            tripCode = linkedTrip?.code,
            destinationName = destinationName,
            destinationLat = resolvedDest.first,
            destinationLng = resolvedDest.second,
            createdAt = now,
            expiresAt = issued.expiresAt
        )
        sessions[sessionId] = state

        auditService.record(
            action = "DRIVER_BRIDGE_PAIRED",
            entityType = "DRIVER_BRIDGE",
            entityId = sessionId,
            details = "Paired Phone-as-a-Truck session $sessionId ($vehiclePlate, driver=$driverLabel) by $issuedBy"
        )

        return PairPhoneResponse(
            sessionId = sessionId,
            token = issued.token,
            pairingPath = "/driver-live/${issued.token}",
            driverLabel = driverLabel,
            vehiclePlate = vehiclePlate,
            tripId = linkedTrip?.id,
            tripCode = linkedTrip?.code,
            destinationName = destinationName,
            destinationLat = resolvedDest.first,
            destinationLng = resolvedDest.second,
            status = state.status,
            createdAt = now,
            expiresAt = issued.expiresAt
        )
    }

    fun getLiveSession(token: String): DriverBridgeSessionSnapshot {
        val state = requireValidSession(token)
        if (state.status == DriverBridgeStatus.WAITING || state.status == DriverBridgeStatus.DISCONNECTED) {
            state.status = DriverBridgeStatus.CONNECTED
            if (state.connectedAt == null) {
                state.connectedAt = Instant.now()
            }
            broadcaster.broadcast("DRIVER_BRIDGE_CONNECTED", state.toSnapshot())
        }
        return state.toSnapshot()
    }

    fun markConnected(token: String): DriverBridgeSessionSnapshot {
        val state = requireValidSession(token)
        state.status = DriverBridgeStatus.CONNECTED
        state.connectedAt = Instant.now()
        val snapshot = state.toSnapshot()
        broadcaster.broadcast("DRIVER_BRIDGE_CONNECTED", snapshot)
        return snapshot
    }

    fun markDisconnected(token: String): DriverBridgeSessionSnapshot {
        val state = requireValidSession(token)
        state.status = DriverBridgeStatus.DISCONNECTED
        val snapshot = state.toSnapshot()
        broadcaster.broadcast("DRIVER_BRIDGE_DISCONNECTED", snapshot)
        return snapshot
    }

    fun ingestTelemetry(token: String, pings: List<DriverBridgeTelemetryRequest>): DriverBridgeTelemetryAck {
        val state = requireValidSession(token)
        require(pings.isNotEmpty() && pings.size <= MAX_BATCH_SIZE) {
            "Telemetry batch must contain between 1 and $MAX_BATCH_SIZE pings"
        }

        val now = Instant.now()
        var accepted = 0
        var duplicates = 0

        pings.forEach { ping ->
            require(ping.latitude in -90.0..90.0 && ping.longitude in -180.0..180.0) {
                "Invalid GPS coordinates"
            }
            val key = ping.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            if (key != null && !state.seenIdempotencyKeys.add(key)) {
                duplicates++
                return@forEach
            }
            state.latitude = ping.latitude
            state.longitude = ping.longitude
            state.heading = ping.heading?.let { ((it % 360.0) + 360.0) % 360.0 } ?: state.heading
            state.speedKmh = ping.speedKmh?.coerceIn(0.0, 300.0) ?: state.speedKmh
            state.accuracyMeters = ping.accuracyMeters ?: state.accuracyMeters
            state.lastPingAt = ping.capturedAt ?: now
            if (state.connectedAt == null) {
                state.connectedAt = now
            }
            state.status = DriverBridgeStatus.STREAMING
            state.pingCount.incrementAndGet()
            telemetryBatchWriter?.enqueue(
                BufferedTelemetryEntry(
                    source = "DRIVER_BRIDGE",
                    tripId = state.tripId,
                    subjectId = state.sessionId,
                    latitude = ping.latitude,
                    longitude = ping.longitude,
                    recordedAt = ping.capturedAt ?: now,
                    cargoTempCelsius = ping.cargoTempCelsius,
                    doorOpen = ping.doorOpen,
                    fuelPercent = ping.fuelPercent
                )
            )
            accepted++
        }

        if (accepted > 0) {
            // If linked to a real IN_PROGRESS trip, keep the trip's last location synchronized too
            state.tripId?.let { tripId ->
                val lat = state.latitude
                val lng = state.longitude
                if (lat != null && lng != null) {
                    runCatching {
                        trips.findById(tripId).ifPresent { trip ->
                            if (trip.status == TripStatus.IN_PROGRESS) {
                                trip.latitude = lat
                                trip.longitude = lng
                                trip.lastLocationAt = state.lastPingAt ?: now
                                trips.save(trip)
                            }
                        }
                    }
                }
            }
            broadcaster.broadcast("DRIVER_BRIDGE_TELEMETRY", state.toSnapshot())
            val lat = state.latitude
            val lng = state.longitude
            val latestPing = pings.lastOrNull()
            if (lat != null && lng != null) {
                val containingGeofences = runCatching {
                    geofenceService?.evaluateTelemetry(
                        subjectId = state.sessionId,
                        vehiclePlate = state.vehiclePlate,
                        tripCode = state.tripCode,
                        latitude = lat,
                        longitude = lng,
                        now = now
                    ) ?: emptyList()
                }.getOrDefault(emptyList())

                if (latestPing?.cargoTempCelsius != null || latestPing?.doorOpen == true) {
                    runCatching {
                        coldChainAnomalyService?.evaluateTelemetry(
                            subjectId = state.sessionId,
                            vehiclePlate = state.vehiclePlate,
                            tripCode = state.tripCode,
                            isColdChain = latestPing.cargoTempCelsius != null,
                            latitude = lat,
                            longitude = lng,
                            cargoTempCelsius = latestPing.cargoTempCelsius,
                            doorOpen = latestPing.doorOpen,
                            fuelPercent = latestPing.fuelPercent,
                            containingGeofences = containingGeofences,
                            now = now
                        )
                    }
                }
            }
        }

        return DriverBridgeTelemetryAck(
            sessionId = state.sessionId,
            acceptedCount = accepted,
            duplicatesIgnored = duplicates,
            status = state.status,
            serverTimestamp = now
        )
    }

    @Transactional
    fun submitPod(
        token: String,
        recipientName: String,
        notes: String?,
        latitude: Double?,
        longitude: Double?,
        captureSource: String,
        cameraMetadata: String?,
        photo: MultipartFile
    ): PodVerificationResponse {
        val state = requireValidSession(token)
        val cleanRecipient = recipientName.trim()
        require(cleanRecipient.isNotEmpty() && cleanRecipient.length <= 120) {
            "Recipient name must be between 1 and 120 characters"
        }
        require(!photo.isEmpty) { "Live camera POD photo is required" }

        val effectiveLat = latitude ?: state.latitude
        val effectiveLng = longitude ?: state.longitude
        if (effectiveLat != null && effectiveLng != null) {
            require(effectiveLat in -90.0..90.0 && effectiveLng in -180.0..180.0) {
                "Invalid POD GPS coordinates"
            }
        }

        val imageBytes = photo.bytes
        val storedPhoto = podStorage.store(state.tripId ?: 0L, photo)

        var savedPodId: Long? = null
        val linkedTripId = state.tripId
        if (linkedTripId != null) {
            val existingPod = tripPods.findByTripId(linkedTripId)
            val pod = existingPod ?: TripPod(
                tripId = linkedTripId,
                recipientName = cleanRecipient,
                submittedBy = state.driverLabel
            )
            pod.recipientName = cleanRecipient
            pod.notes = notes?.trim()?.takeIf { it.isNotEmpty() }
            pod.latitude = effectiveLat
            pod.longitude = effectiveLng
            pod.photoPath = storedPhoto.relativePath
            pod.photoContentType = storedPhoto.contentType
            pod.photoSizeBytes = storedPhoto.sizeBytes
            pod.submittedBy = state.driverLabel
            pod.submittedAt = Instant.now()
            savedPodId = tripPods.save(pod).id
        }

        val effectiveMetadata = cameraMetadata?.trim()?.takeIf { it.isNotEmpty() }
            ?: "source=$captureSource;mime=${storedPhoto.contentType};size=${storedPhoto.sizeBytes};bridge=${state.sessionId}"

        val verification = podVerificationService.runAndPersist(
            PodAuditRequest(
                tripId = linkedTripId,
                podId = savedPodId,
                bridgeSessionId = state.sessionId,
                recipientName = cleanRecipient,
                driverUsername = state.driverLabel,
                captureLatitude = effectiveLat,
                captureLongitude = effectiveLng,
                destinationLatitude = state.destinationLat,
                destinationLongitude = state.destinationLng,
                captureSource = captureSource.ifBlank { "PWA_CAMERA_BRIDGE" },
                cameraMetadata = effectiveMetadata,
                imageBytes = imageBytes,
                contentType = storedPhoto.contentType,
                photoPath = storedPhoto.relativePath,
                waybillHint = state.tripCode ?: state.sessionId
            )
        )

        state.latestPodVerification = verification
        return verification
    }

    fun listActiveSessions(): List<DriverBridgeSessionSnapshot> {
        evictExpiredSessions()
        val now = Instant.now()
        return sessions.values
            .filter { it.expiresAt.isAfter(now) }
            .sortedByDescending { it.createdAt }
            .map { it.toSnapshot() }
    }

    fun getSessionForOps(sessionId: String): DriverBridgeSessionSnapshot {
        val state = sessions[sessionId] ?: throw NoSuchElementException("Driver bridge session not found")
        return state.toSnapshot()
    }

    fun listRecentPodVerifications(): List<PodVerificationResponse> =
        podVerificationService.listRecent()

    fun requireValidSession(token: String, now: Instant = Instant.now()): BridgeSessionState {
        val validated = tokenService.validateToken(token, now)
        val state = sessions[validated.sessionId]
            ?: throw GoneException("Driver bridge session is no longer active. Generate a new QR code in the Operations Console.")
        if (!state.expiresAt.isAfter(now)) {
            sessions.remove(validated.sessionId)
            throw GoneException("Driver bridge pairing token has expired.")
        }
        return state
    }

    private fun evictExpiredSessions() {
        val cutoff = Instant.now().minusSeconds(600)
        sessions.entries.removeIf { it.value.expiresAt.isBefore(cutoff) }
    }

    class BridgeSessionState(
        val sessionId: String,
        val driverLabel: String,
        val vehiclePlate: String,
        val tripId: Long?,
        val tripCode: String?,
        val destinationName: String,
        val destinationLat: Double,
        val destinationLng: Double,
        val createdAt: Instant,
        val expiresAt: Instant
    ) {
        @Volatile var status: DriverBridgeStatus = DriverBridgeStatus.WAITING
        @Volatile var connectedAt: Instant? = null
        @Volatile var lastPingAt: Instant? = null
        @Volatile var latitude: Double? = null
        @Volatile var longitude: Double? = null
        @Volatile var heading: Double? = null
        @Volatile var speedKmh: Double? = null
        @Volatile var accuracyMeters: Double? = null
        @Volatile var latestPodVerification: PodVerificationResponse? = null
        val pingCount: AtomicLong = AtomicLong(0)
        val seenIdempotencyKeys: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

        fun toSnapshot() = DriverBridgeSessionSnapshot(
            sessionId = sessionId,
            driverLabel = driverLabel,
            vehiclePlate = vehiclePlate,
            tripId = tripId,
            tripCode = tripCode,
            destinationName = destinationName,
            destinationLat = destinationLat,
            destinationLng = destinationLng,
            status = status,
            connectedAt = connectedAt,
            lastPingAt = lastPingAt,
            latitude = latitude,
            longitude = longitude,
            heading = heading,
            speedKmh = speedKmh,
            accuracyMeters = accuracyMeters,
            pingCount = pingCount.get(),
            expiresAt = expiresAt,
            latestPodVerification = latestPodVerification
        )
    }

    companion object {
        private const val DEFAULT_DEST_LAT = -6.2088
        private const val DEFAULT_DEST_LNG = 106.8456
        private const val MAX_BATCH_SIZE = 100
    }
}
