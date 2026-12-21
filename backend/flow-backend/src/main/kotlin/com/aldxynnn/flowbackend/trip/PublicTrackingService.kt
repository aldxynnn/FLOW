package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.common.GoneException
import com.aldxynnn.flowbackend.ops.GeoMath
import com.aldxynnn.flowbackend.ops.TelemetryBatchWriter
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

data class PublicTrackingMilestone(
    val step: String,
    val label: String,
    val status: String, // COMPLETED | CURRENT | UPCOMING
    val timestamp: Instant?
)

data class PublicPodSummary(
    val recipientName: String,
    val submittedAt: Instant,
    val hasPhoto: Boolean,
    val photoUrl: String?
)

/**
 * Strictly sanitized customer-facing shipment view.
 * Intentionally excludes driver PII (username, identity), internal vehicle plates,
 * internal POD notes, and internal database IDs.
 */
data class PublicTrackingResponse(
    val tripCode: String,
    val origin: String,
    val destination: String,
    val status: TripStatus,
    val etaMinutes: Int,
    val progressPercent: Int,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val latitude: Double?,
    val longitude: Double?,
    val lastLocationAt: Instant?,
    val routeCoordinates: List<List<Double>>,
    val timeline: List<PublicTrackingMilestone>,
    val pod: PublicPodSummary?,
    val expiresAt: Instant?,
    val originLatitude: Double? = null,
    val originLongitude: Double? = null,
    val destinationLatitude: Double? = null,
    val destinationLongitude: Double? = null
)

@Service
class PublicTrackingService @Autowired constructor(
    private val trips: TripRepository,
    private val locationHistory: TripLocationRepository,
    private val pods: TripPodRepository,
    private val podStorage: PodStorageService,
    private val tokenService: TrackingTokenService,
    private val telemetryBatchWriter: TelemetryBatchWriter? = null
) {

    @Transactional(readOnly = true)
    fun getPublicTracking(token: String, now: Instant = Instant.now()): PublicTrackingResponse {
        val trip = resolveValidTrip(token, now)
        val tripId = requireNotNull(trip.id)

        val persisted = locationHistory.findAllByTripIdOrderByRecordedAtAsc(tripId)
        val pending = telemetryBatchWriter?.pendingLocationsForTrip(tripId).orEmpty()
        val history = if (pending.isEmpty()) {
            persisted
        } else {
            (persisted + pending).sortedBy { it.recordedAt }
        }

        val routeCoordinates = if (history.isNotEmpty()) {
            history.map { listOf(it.longitude, it.latitude) }
        } else if (trip.latitude != null && trip.longitude != null) {
            listOf(listOf(trip.longitude!!, trip.latitude!!))
        } else {
            emptyList()
        }

        val pod = pods.findByTripId(tripId)?.let {
            val photoAvailable = it.photoPath?.let { path -> podStorage.exists(path) } ?: false
            PublicPodSummary(
                recipientName = it.recipientName,
                submittedAt = it.submittedAt,
                hasPhoto = photoAvailable,
                photoUrl = if (photoAvailable) "/api/public/track/$token/pod/photo" else null
            )
        }

        return PublicTrackingResponse(
            tripCode = trip.code,
            origin = trip.origin,
            destination = trip.destination,
            originLatitude = trip.originLatitude,
            originLongitude = trip.originLongitude,
            destinationLatitude = trip.destinationLatitude,
            destinationLongitude = trip.destinationLongitude,
            status = trip.status,
            etaMinutes = trip.etaMinutes,
            progressPercent = computeProgress(trip, history.size),
            startedAt = trip.startedAt,
            completedAt = trip.completedAt,
            latitude = trip.latitude,
            longitude = trip.longitude,
            lastLocationAt = trip.lastLocationAt,
            routeCoordinates = routeCoordinates,
            timeline = buildTimeline(trip, pod),
            pod = pod,
            expiresAt = trip.trackingTokenExpiresAt
        )
    }

    @Transactional(readOnly = true)
    fun getPublicPodPhoto(token: String, now: Instant = Instant.now()): Pair<String, ByteArray> {
        val trip = resolveValidTrip(token, now)
        val tripId = requireNotNull(trip.id)
        val pod = pods.findByTripId(tripId) ?: throw NoSuchElementException("Proof of delivery not found")
        val path = pod.photoPath ?: throw NoSuchElementException("POD photo not found")
        val contentType = pod.photoContentType ?: "application/octet-stream"
        return contentType to podStorage.load(path)
    }

    private fun resolveValidTrip(token: String, now: Instant): Trip {
        if (!tokenService.isSignatureValid(token)) {
            throw NoSuchElementException("Tracking link not found")
        }
        val trip = trips.findByTrackingToken(token)
            ?: throw NoSuchElementException("Tracking link not found")
        val expiresAt = trip.trackingTokenExpiresAt
        if (expiresAt != null && expiresAt.isBefore(now)) {
            throw GoneException("This tracking link has expired")
        }
        return trip
    }

    private fun computeProgress(trip: Trip, locationCount: Int): Int = when (trip.status) {
        TripStatus.ASSIGNED -> 0
        TripStatus.IN_PROGRESS -> {
            val oLat = trip.originLatitude
            val oLng = trip.originLongitude
            val dLat = trip.destinationLatitude
            val dLng = trip.destinationLongitude
            val curLat = trip.latitude
            val curLng = trip.longitude
            if (oLat != null && oLng != null && dLat != null && dLng != null && curLat != null && curLng != null) {
                val totalMeters = GeoMath.haversineMeters(oLat, oLng, dLat, dLng)
                if (totalMeters > 100.0) {
                    val remainingMeters = GeoMath.haversineMeters(curLat, curLng, dLat, dLng)
                    (((totalMeters - remainingMeters) / totalMeters) * 100.0).toInt().coerceIn(5, 95)
                } else {
                    50
                }
            } else {
                val fromPoints = (25 + locationCount * 8).coerceAtMost(88)
                val fromEta = if (trip.etaMinutes > 0) (95 - trip.etaMinutes.coerceAtMost(70)) else fromPoints
                ((fromPoints + fromEta) / 2).coerceIn(15, 95)
            }
        }
        TripStatus.COMPLETED -> 100
        TripStatus.CANCELLED -> 0
    }

    private fun buildTimeline(trip: Trip, pod: PublicPodSummary?): List<PublicTrackingMilestone> {
        val dispatchedDone = trip.status != TripStatus.CANCELLED
        val inTransitDone = trip.status == TripStatus.COMPLETED
        val inTransitCurrent = trip.status == TripStatus.IN_PROGRESS
        val deliveredDone = trip.status == TripStatus.COMPLETED

        return listOf(
            PublicTrackingMilestone(
                step = "DISPATCHED",
                label = "Shipment Dispatched",
                status = if (dispatchedDone) "COMPLETED" else "UPCOMING",
                timestamp = trip.startedAt
            ),
            PublicTrackingMilestone(
                step = "IN_TRANSIT",
                label = "In Transit to ${trip.destination}",
                status = when {
                    inTransitDone -> "COMPLETED"
                    inTransitCurrent -> "CURRENT"
                    else -> "UPCOMING"
                },
                timestamp = trip.lastLocationAt ?: trip.startedAt
            ),
            PublicTrackingMilestone(
                step = "DELIVERED",
                label = if (trip.status == TripStatus.CANCELLED) "Shipment Cancelled" else "Delivered & Verified",
                status = when {
                    deliveredDone -> "COMPLETED"
                    trip.status == TripStatus.CANCELLED -> "CURRENT"
                    else -> "UPCOMING"
                },
                timestamp = pod?.submittedAt ?: trip.completedAt
            )
        )
    }
}
