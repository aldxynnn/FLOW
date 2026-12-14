package com.aldxynnn.flowbackend.vehicle

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.ConflictException
import com.aldxynnn.flowbackend.common.runAfterCommit
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.trip.TripStatus
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

@RestController
@RequestMapping("/api/vehicles")
@Tag(name = "Vehicles")
class VehicleController(
    private val repository: VehicleRepository,
    private val trips: TripRepository,
    private val maintenanceLogs: VehicleMaintenanceLogRepository,
    private val auditService: AuditService,
    private val broadcaster: OpsEventBroadcaster
) {
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping
    @Transactional(readOnly = true)
    fun list(): List<VehicleResponse> = repository.findAll().map(VehicleResponse::from)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PostMapping
    @Transactional
    fun create(@Valid @RequestBody request: VehicleRequest): VehicleResponse {
        val plate = request.plateNumber.trim().uppercase()
        require(repository.findByPlateNumber(plate) == null) { "Vehicle plate already exists" }
        val v = repository.save(
            Vehicle(
                plateNumber = plate,
                model = request.model.trim(),
                type = request.type.trim(),
                status = request.status ?: VehicleStatus.AVAILABLE
            )
        )
        auditService.record(
            action = "VEHICLE_CREATED",
            entityType = "VEHICLE",
            entityId = v.id?.toString(),
            details = "Created vehicle ${v.plateNumber} (${v.model}, ${v.type}, status=${v.status})"
        )
        return VehicleResponse.from(v)
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PatchMapping("/{id}/status")
    @Transactional
    fun setStatus(
        @PathVariable id: Long,
        @RequestParam status: VehicleStatus,
        @RequestParam(required = false) notes: String?
    ): VehicleResponse {
        val v = lockVehicle(id)
        if (status != VehicleStatus.ON_TRIP &&
            trips.existsByVehiclePlateAndStatusIn(v.plateNumber, ACTIVE_TRIP_STATUSES)
        ) {
            throw ConflictException("Cannot change status of a vehicle assigned to an active trip")
        }
        v.status = status
        if (notes != null) {
            v.maintenanceNotes = notes.trim().takeIf { it.isNotEmpty() }
        }
        val saved = repository.save(v)
        val response = VehicleResponse.from(saved)
        auditService.record(
            action = "VEHICLE_STATUS_CHANGED",
            entityType = "VEHICLE",
            entityId = saved.id?.toString(),
            details = "Changed vehicle ${saved.plateNumber} status to ${saved.status}"
        )
        runAfterCommit { broadcaster.broadcast("vehicle.status", response) }
        return response
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/{id}/maintenance")
    @Transactional(readOnly = true)
    fun listMaintenance(@PathVariable id: Long): List<VehicleMaintenanceResponse> {
        val v = repository.findById(id).orElseThrow { NoSuchElementException("Vehicle not found") }
        return maintenanceLogs.findAllByVehicleIdOrderByScheduledAtDesc(id)
            .map { VehicleMaintenanceResponse.from(it, v.plateNumber) }
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PostMapping("/{id}/maintenance")
    @Transactional
    fun createMaintenance(
        @PathVariable id: Long,
        @Valid @RequestBody request: CreateMaintenanceRequest,
        authentication: Authentication
    ): VehicleMaintenanceResponse {
        val v = lockVehicle(id)
        val requestedStatus = request.status ?: MaintenanceStatus.SCHEDULED
        if (requestedStatus == MaintenanceStatus.IN_PROGRESS &&
            trips.existsByVehiclePlateAndStatusIn(v.plateNumber, ACTIVE_TRIP_STATUSES)
        ) {
            throw ConflictException("Cannot start maintenance while vehicle is assigned to an active trip")
        }

        val now = Instant.now()
        val log = maintenanceLogs.save(
            VehicleMaintenanceLog(
                vehicleId = requireNotNull(v.id),
                title = request.title.trim(),
                description = request.description?.trim()?.takeIf { it.isNotEmpty() },
                status = requestedStatus,
                scheduledAt = request.scheduledAt,
                completedAt = if (requestedStatus == MaintenanceStatus.COMPLETED) now else null,
                createdBy = authentication.name,
                createdAt = now
            )
        )

        when (requestedStatus) {
            MaintenanceStatus.SCHEDULED -> v.nextMaintenanceAt = request.scheduledAt
            MaintenanceStatus.IN_PROGRESS -> {
                v.status = VehicleStatus.MAINTENANCE
                v.maintenanceNotes = request.description?.trim()?.takeIf { it.isNotEmpty() } ?: request.title.trim()
            }
            MaintenanceStatus.COMPLETED -> v.lastMaintenanceAt = now
            MaintenanceStatus.CANCELLED -> Unit
        }
        repository.save(v)

        val response = VehicleMaintenanceResponse.from(log, v.plateNumber)
        auditService.record(
            action = "VEHICLE_MAINTENANCE_CREATED",
            entityType = "VEHICLE_MAINTENANCE",
            entityId = log.id?.toString(),
            details = "Scheduled maintenance '${log.title}' (${log.status}) for ${v.plateNumber}"
        )
        runAfterCommit { broadcaster.broadcast("vehicle.maintenance", response) }
        return response
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PatchMapping("/{id}/maintenance/{logId}")
    @Transactional
    fun updateMaintenance(
        @PathVariable id: Long,
        @PathVariable logId: Long,
        @Valid @RequestBody request: UpdateMaintenanceRequest
    ): VehicleMaintenanceResponse {
        val v = lockVehicle(id)
        val log = maintenanceLogs.findById(logId).orElseThrow { NoSuchElementException("Maintenance log not found") }
        if (log.vehicleId != id) {
            throw NoSuchElementException("Maintenance log not found")
        }

        if (request.status == MaintenanceStatus.IN_PROGRESS &&
            trips.existsByVehiclePlateAndStatusIn(v.plateNumber, ACTIVE_TRIP_STATUSES)
        ) {
            throw ConflictException("Cannot start maintenance while vehicle is assigned to an active trip")
        }

        val now = Instant.now()
        log.status = request.status
        request.description?.trim()?.takeIf { it.isNotEmpty() }?.let { log.description = it }
        if (request.status == MaintenanceStatus.COMPLETED) {
            log.completedAt = now
            v.lastMaintenanceAt = now
            if (v.status == VehicleStatus.MAINTENANCE &&
                !maintenanceLogs.existsByVehicleIdAndStatusAndIdNot(id, MaintenanceStatus.IN_PROGRESS, logId)
            ) {
                v.status = VehicleStatus.AVAILABLE
            }
        } else if (request.status == MaintenanceStatus.IN_PROGRESS) {
            v.status = VehicleStatus.MAINTENANCE
        } else if (request.status == MaintenanceStatus.CANCELLED &&
            v.status == VehicleStatus.MAINTENANCE &&
            !maintenanceLogs.existsByVehicleIdAndStatusAndIdNot(id, MaintenanceStatus.IN_PROGRESS, logId)
        ) {
            v.status = VehicleStatus.AVAILABLE
        }

        val savedLog = maintenanceLogs.save(log)
        repository.save(v)

        val response = VehicleMaintenanceResponse.from(savedLog, v.plateNumber)
        auditService.record(
            action = "VEHICLE_MAINTENANCE_UPDATED",
            entityType = "VEHICLE_MAINTENANCE",
            entityId = savedLog.id?.toString(),
            details = "Updated maintenance #${savedLog.id} for ${v.plateNumber} to ${savedLog.status}"
        )
        runAfterCommit { broadcaster.broadcast("vehicle.maintenance", response) }
        return response
    }

    private fun lockVehicle(id: Long): Vehicle =
        repository.findForUpdateById(id)
            ?: repository.findById(id).orElseThrow { NoSuchElementException("Vehicle not found") }

    companion object {
        private val ACTIVE_TRIP_STATUSES = listOf(TripStatus.ASSIGNED, TripStatus.IN_PROGRESS)
    }
}
