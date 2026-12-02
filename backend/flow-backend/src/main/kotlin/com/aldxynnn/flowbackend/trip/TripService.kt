package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Instant
import java.util.UUID

@Service
class TripService(
    private val trips: TripRepository,
    private val users: UserRepository,
    private val vehicles: VehicleRepository,
    private val broadcaster: OpsEventBroadcaster,
    private val locationHistory: TripLocationRepository
) {
    fun listFor(username: String, role: Role): List<TripResponse> {
        val source = if (role == Role.DRIVER) {
            trips.findAllByDriverUsernameOrderByIdDesc(username)
        } else {
            trips.findAllByOrderByIdDesc()
        }
        return source.map(TripResponse::from)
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
        val trip = trips.save(
            Trip(
                code = code,
                origin = request.origin.trim(),
                destination = request.destination.trim(),
                vehiclePlate = normalizedPlate,
                driverUsername = request.driverUsername.trim(),
                etaMinutes = request.etaMinutes
            )
        )
        vehicle.status = VehicleStatus.ON_TRIP
        vehicles.save(vehicle)
        return TripResponse.from(trip).also { broadcastAfterCommit("trip.created", it) }
    }

    @Transactional
    fun assign(id: Long, request: AssignTripRequest): TripResponse {
        val driver = users.findByUsername(request.driverUsername.trim())
        require(driver?.role == Role.DRIVER && driver.enabled) { "Enabled driver not found" }
        val trip = get(id)
        require(trip.status !in NON_REASSIGNABLE_STATUSES) {
            "Trip in status ${trip.status} cannot be reassigned"
        }
        trip.driverUsername = request.driverUsername.trim()
        trip.status = TripStatus.ASSIGNED
        return TripResponse.from(trips.save(trip)).also { broadcastAfterCommit("trip.assigned", it) }
    }

    @Transactional
    fun start(id: Long, username: String): TripResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.ASSIGNED) { "Trip cannot be started from status ${trip.status}" }
        trip.status = TripStatus.IN_PROGRESS
        vehicles.findByPlateNumber(trip.vehiclePlate)?.let { it.status = VehicleStatus.ON_TRIP; vehicles.save(it) }
        trip.startedAt = Instant.now()
        return TripResponse.from(trips.save(trip)).also { broadcastAfterCommit("trip.started", it) }
    }

    @Transactional
    fun complete(id: Long, username: String): TripResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.IN_PROGRESS) { "Trip must be in progress before completion" }
        trip.status = TripStatus.COMPLETED
        vehicles.findByPlateNumber(trip.vehiclePlate)?.let { it.status = VehicleStatus.AVAILABLE; vehicles.save(it) }
        trip.completedAt = Instant.now()
        trip.etaMinutes = 0
        return TripResponse.from(trips.save(trip)).also { broadcastAfterCommit("trip.completed", it) }
    }

    @Transactional
    fun location(id: Long, username: String, request: LocationRequest): TripResponse {
        val trip = get(id)
        ensureAssignedDriver(trip, username)
        require(trip.status == TripStatus.IN_PROGRESS) { "Location can only be updated for an active trip" }
        require(request.latitude.isFinite() && request.latitude in -90.0..90.0) { "Latitude out of range" }
        require(request.longitude.isFinite() && request.longitude in -180.0..180.0) { "Longitude out of range" }
        val now = Instant.now()
        trip.latitude = request.latitude
        trip.longitude = request.longitude
        trip.lastLocationAt = now
        locationHistory.save(
            TripLocation(
                tripId = requireNotNull(trip.id),
                latitude = request.latitude,
                longitude = request.longitude,
                recordedAt = now
            )
        )
        return TripResponse.from(trips.save(trip)).also { broadcastAfterCommit("trip.location", it) }
    }

    @Transactional(readOnly = true)
    fun locations(id: Long, username: String, role: Role): List<TripLocationResponse> {
        val trip = get(id)
        if (role == Role.DRIVER) {
            ensureAssignedDriver(trip, username)
        }
        val history = locationHistory.findAllByTripIdOrderByRecordedAtAsc(id)
        if (history.isNotEmpty()) {
            return history.map(TripLocationResponse::from)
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
    }
}
