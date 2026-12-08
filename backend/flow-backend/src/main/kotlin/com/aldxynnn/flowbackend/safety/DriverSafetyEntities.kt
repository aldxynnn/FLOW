package com.aldxynnn.flowbackend.safety

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

@Entity
@Table(name = "driver_safety_profiles")
class DriverSafetyProfile(
    @Id
    @Column(name = "driver_username", length = 80, nullable = false)
    var driverUsername: String,

    @Column(name = "safety_score", nullable = false)
    var safetyScore: Int = 100,

    @Column(name = "harsh_braking_count", nullable = false)
    var harshBrakingCount: Int = 0,

    @Column(name = "rapid_acceleration_count", nullable = false)
    var rapidAccelerationCount: Int = 0,

    @Column(name = "overspeed_count", nullable = false)
    var overspeedCount: Int = 0,

    @Column(name = "total_telemetry_pings", nullable = false)
    var totalTelemetryPings: Long = 0L,

    @Column(name = "last_event_at")
    var lastEventAt: Instant? = null,

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
)

@Entity
@Table(name = "telemetry_idempotency_keys")
class TelemetryIdempotencyKey(
    @Id
    @Column(name = "idempotency_key", length = 128, nullable = false)
    var idempotencyKey: String,

    @Column(name = "driver_username", length = 80, nullable = false)
    var driverUsername: String,

    @Column(name = "trip_id", nullable = false)
    var tripId: Long,

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now()
)

interface DriverSafetyProfileRepository : JpaRepository<DriverSafetyProfile, String> {
    fun findAllByOrderBySafetyScoreDescDriverUsernameAsc(): List<DriverSafetyProfile>
}

interface TelemetryIdempotencyKeyRepository : JpaRepository<TelemetryIdempotencyKey, String>
