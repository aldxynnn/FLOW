package com.aldxynnn.flowbackend.vehicle

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "vehicles")
class Vehicle(
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @Column(nullable = false, unique = true, length = 30)
    var plateNumber: String,
    @Column(nullable = false, length = 80)
    var model: String,
    @Column(nullable = false, length = 20)
    var type: String,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: VehicleStatus = VehicleStatus.AVAILABLE,
    @Column(name = "last_maintenance_at")
    var lastMaintenanceAt: Instant? = null,
    @Column(name = "next_maintenance_at")
    var nextMaintenanceAt: Instant? = null,
    @Column(name = "maintenance_notes", columnDefinition = "text")
    var maintenanceNotes: String? = null
)
