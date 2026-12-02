package com.aldxynnn.flowbackend.vehicle

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import java.time.Instant

enum class MaintenanceStatus {
    SCHEDULED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}

@Entity
@Table(
    name = "vehicle_maintenance_logs",
    indexes = [
        Index(name = "idx_vehicle_maintenance_vehicle_time", columnList = "vehicle_id,scheduled_at"),
        Index(name = "idx_vehicle_maintenance_status", columnList = "status")
    ]
)
class VehicleMaintenanceLog(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(name = "vehicle_id", nullable = false)
    var vehicleId: Long,

    @Column(nullable = false, length = 120)
    var title: String,

    @Column(columnDefinition = "text")
    var description: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: MaintenanceStatus = MaintenanceStatus.SCHEDULED,

    @Column(name = "scheduled_at", nullable = false)
    var scheduledAt: Instant,

    @Column(name = "completed_at")
    var completedAt: Instant? = null,

    @Column(name = "created_by", nullable = false, length = 80)
    var createdBy: String,

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now()
)
