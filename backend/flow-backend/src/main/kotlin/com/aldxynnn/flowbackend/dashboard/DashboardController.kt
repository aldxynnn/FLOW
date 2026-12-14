package com.aldxynnn.flowbackend.dashboard

import com.aldxynnn.flowbackend.auth.Role
import com.aldxynnn.flowbackend.auth.UserRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.vehicle.VehicleRepository
import com.aldxynnn.flowbackend.vehicle.VehicleStatus
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DashboardSummary(
    val activeTrips: Long,
    val assignedTrips: Long,
    val completedTrips: Long,
    val totalTrips: Long,
    val activeDrivers: Long,
    val activeVehicles: Long,
    val availableVehicles: Long
)

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard")
class DashboardController(
    private val trips: TripRepository,
    private val users: UserRepository,
    private val vehicles: VehicleRepository
) {
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/summary")
    @Transactional(readOnly = true)
    fun summary(): DashboardSummary = DashboardSummary(
        activeTrips = trips.countByStatus(TripStatus.IN_PROGRESS),
        assignedTrips = trips.countByStatus(TripStatus.ASSIGNED),
        completedTrips = trips.countByStatus(TripStatus.COMPLETED),
        totalTrips = trips.count(),
        activeDrivers = users.countByRoleAndEnabled(Role.DRIVER, true),
        activeVehicles = vehicles.countByStatus(VehicleStatus.ON_TRIP),
        availableVehicles = vehicles.countByStatus(VehicleStatus.AVAILABLE)
    )
}
