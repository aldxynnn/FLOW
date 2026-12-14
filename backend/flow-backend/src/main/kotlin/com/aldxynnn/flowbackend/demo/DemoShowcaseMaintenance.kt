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
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Keeps the public showcase deployment readable for first-time visitors
 * (only active when `flow.demo.seed-enabled=true`).
 *
 * Visitors log in as `demo_driver`, start trips, and walk away. Without cleanup the live
 * map fills up with week-old "in progress" trips. Once a day (and on startup) this job:
 * 1. Cancels in-progress trips with no driver activity for [ABANDONED_AFTER_HOURS], through the
 *    normal [TripService.cancel] path so vehicles are released and the audit ledger records it.
 * 2. If no trip is left in progress, starts one fresh demo trip with a short, realistic
 *    Tanjung Priok -> Cikarang route so the dashboard and map are never empty.
 */
@Component
@ConditionalOnProperty(name = ["flow.demo.seed-enabled"], havingValue = "true")
class DemoShowcaseMaintenance(
    private val trips: TripRepository,
    private val tripLocations: TripLocationRepository,
    private val vehicles: VehicleRepository,
    private val tripService: TripService,
    private val trackingTokenService: TrackingTokenService,
    private val auditService: AuditService,
    transactionManager: PlatformTransactionManager
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val tx = TransactionTemplate(transactionManager)

    @EventListener(ApplicationReadyEvent::class)
    fun onStartup() = runSafely()

    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Jakarta")
    fun nightly() = runSafely()

    private fun runSafely() {
        runCatching { refresh(Instant.now()) }
            .onFailure { log.warn("Demo showcase maintenance failed: {}", it.message) }
    }

    fun refresh(now: Instant) {
        val cancelled = cancelAbandonedTrips(now)
        val started = ensureOneLiveTrip(now)
        log.info("Demo showcase maintenance: cancelled={} startedLiveTrip={}", cancelled, started)
    }

    internal fun cancelAbandonedTrips(now: Instant): Int {
        val cutoff = now.minus(ABANDONED_AFTER_HOURS, ChronoUnit.HOURS)
        val abandoned = trips.findAllByOrderByIdDesc().filter { trip ->
            val lastActivity = trip.lastLocationAt ?: trip.startedAt
            trip.status == TripStatus.IN_PROGRESS && (lastActivity == null || lastActivity.isBefore(cutoff))
        }
        abandoned.forEach { trip ->
            tripService.cancel(
                requireNotNull(trip.id),
                Role.ADMIN,
                CancelTripRequest("Auto-closed by demo maintenance: no driver activity for ${ABANDONED_AFTER_HOURS}h")
            )
        }
        return abandoned.size
    }

    internal fun ensureOneLiveTrip(now: Instant): Boolean {
        if (trips.countByStatus(TripStatus.IN_PROGRESS) > 0) return false
        return tx.execute {
            val vehicle = DEMO_PLATES.asSequence()
                .mapNotNull { vehicles.findForUpdateByPlateNumber(it) }
                .firstOrNull { v ->
                    v.status == VehicleStatus.AVAILABLE &&
                        !trips.existsByVehiclePlateAndStatusIn(v.plateNumber, ACTIVE_STATUSES)
                } ?: return@execute false

            val route = LIVE_ROUTE.mapIndexed { index, (lat, lng) ->
                val minutesAgo = (LIVE_ROUTE.size - 1 - index) * ROUTE_STEP_MINUTES
                Triple(lat, lng, now.minus(minutesAgo, ChronoUnit.MINUTES).minusSeconds(30))
            }
            val (lastLat, lastLng, lastAt) = route.last()
            val trip = trips.save(
                Trip(
                    code = "TRP-DEMO-LIVE-" + CODE_FORMAT.format(now),
                    origin = "Tanjung Priok Logistics Hub, Jakarta Utara",
                    destination = "Kawasan Industri Cikarang, Bekasi",
                    vehiclePlate = vehicle.plateNumber,
                    driverUsername = DEMO_DRIVER,
                    status = TripStatus.IN_PROGRESS,
                    etaMinutes = 25,
                    startedAt = route.first().third,
                    latitude = lastLat,
                    longitude = lastLng,
                    lastLocationAt = lastAt,
                    trackingToken = trackingTokenService.generateToken(),
                    trackingTokenExpiresAt = trackingTokenService.defaultExpiry(now)
                )
            )
            val tripId = requireNotNull(trip.id)
            route.forEach { (lat, lng, at) ->
                tripLocations.save(TripLocation(tripId = tripId, latitude = lat, longitude = lng, recordedAt = at))
            }
            vehicle.status = VehicleStatus.ON_TRIP
            vehicles.save(vehicle)
            auditService.record(
                action = "TRIP_CREATED",
                entityType = "TRIP",
                entityId = tripId.toString(),
                details = "Demo maintenance started showcase trip ${trip.code}",
                actorUsername = "demo-maintenance"
            )
            true
        } ?: false
    }

    companion object {
        const val ABANDONED_AFTER_HOURS = 20L
        private const val DEMO_DRIVER = "demo_driver"
        private const val ROUTE_STEP_MINUTES = 5L
        private val DEMO_PLATES = listOf("B 9101 FLW", "B 9102 FLW", "B 9103 FLW")
        private val ACTIVE_STATUSES = listOf(TripStatus.ASSIGNED, TripStatus.IN_PROGRESS)
        private val CODE_FORMAT = DateTimeFormatter.ofPattern("yyMMdd-HHmm").withZone(ZoneOffset.UTC)

        /** Tanjung Priok -> Cikarang toll corridor, ~5 min apart (~45-60 km/h). */
        private val LIVE_ROUTE = listOf(
            -6.1045 to 106.8805,
            -6.1380 to 106.8720,
            -6.1754 to 106.8650,
            -6.2146 to 106.8685,
            -6.2475 to 106.8768,
            -6.2610 to 106.9350,
            -6.2720 to 106.9980,
            -6.2850 to 107.0600
        )
    }
}
