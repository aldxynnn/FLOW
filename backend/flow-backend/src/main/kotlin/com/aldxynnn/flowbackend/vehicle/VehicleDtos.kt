package com.aldxynnn.flowbackend.vehicle

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

data class VehicleRequest(
    @field:NotBlank @field:Size(max = 30) val plateNumber: String,
    @field:NotBlank @field:Size(max = 80) val model: String,
    @field:NotBlank @field:Size(max = 20) val type: String,
    val status: VehicleStatus? = null
)

data class VehicleResponse(
    val id: Long,
    val plateNumber: String,
    val model: String,
    val type: String,
    val status: VehicleStatus,
    val lastMaintenanceAt: Instant? = null,
    val nextMaintenanceAt: Instant? = null,
    val maintenanceNotes: String? = null
) {
    companion object {
        fun from(v: Vehicle) = VehicleResponse(
            id = requireNotNull(v.id),
            plateNumber = v.plateNumber,
            model = v.model,
            type = v.type,
            status = v.status,
            lastMaintenanceAt = v.lastMaintenanceAt,
            nextMaintenanceAt = v.nextMaintenanceAt,
            maintenanceNotes = v.maintenanceNotes
        )
    }
}

data class CreateMaintenanceRequest(
    @field:NotBlank @field:Size(max = 120) val title: String,
    @field:Size(max = 1000) val description: String? = null,
    val scheduledAt: Instant,
    val status: MaintenanceStatus? = null
)

data class UpdateMaintenanceRequest(
    val status: MaintenanceStatus,
    @field:Size(max = 1000) val description: String? = null
)

data class VehicleMaintenanceResponse(
    val id: Long,
    val vehicleId: Long,
    val plateNumber: String,
    val title: String,
    val description: String?,
    val status: MaintenanceStatus,
    val scheduledAt: Instant,
    val completedAt: Instant?,
    val createdBy: String,
    val createdAt: Instant
) {
    companion object {
        fun from(log: VehicleMaintenanceLog, plateNumber: String) = VehicleMaintenanceResponse(
            id = requireNotNull(log.id),
            vehicleId = log.vehicleId,
            plateNumber = plateNumber,
            title = log.title,
            description = log.description,
            status = log.status,
            scheduledAt = log.scheduledAt,
            completedAt = log.completedAt,
            createdBy = log.createdBy,
            createdAt = log.createdAt
        )
    }
}
