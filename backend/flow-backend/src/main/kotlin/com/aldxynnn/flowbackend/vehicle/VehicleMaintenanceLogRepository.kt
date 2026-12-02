package com.aldxynnn.flowbackend.vehicle

import org.springframework.data.jpa.repository.JpaRepository

interface VehicleMaintenanceLogRepository : JpaRepository<VehicleMaintenanceLog, Long> {
    fun findAllByVehicleIdOrderByScheduledAtDesc(vehicleId: Long): List<VehicleMaintenanceLog>
    fun existsByVehicleIdAndStatusAndIdNot(vehicleId: Long, status: MaintenanceStatus, id: Long): Boolean
}
