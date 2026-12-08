package com.aldxynnn.flowbackend.bridge

import com.aldxynnn.flowbackend.pod.PodVerificationResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Size
import java.time.Instant

enum class DriverBridgeStatus {
    WAITING,
    CONNECTED,
    STREAMING,
    DISCONNECTED
}

data class PairPhoneRequest(
    val tripId: Long? = null,
    @field:Size(max = 80) val driverLabel: String? = null,
    @field:Size(max = 30) val vehiclePlate: String? = null,
    @field:Size(max = 120) val destinationName: String? = null,
    @field:DecimalMin("-90.0") @field:DecimalMax("90.0") val destinationLat: Double? = null,
    @field:DecimalMin("-180.0") @field:DecimalMax("180.0") val destinationLng: Double? = null
)

data class PairPhoneResponse(
    val sessionId: String,
    val token: String,
    val pairingPath: String,
    val driverLabel: String,
    val vehiclePlate: String,
    val tripId: Long?,
    val tripCode: String?,
    val destinationName: String,
    val destinationLat: Double,
    val destinationLng: Double,
    val status: DriverBridgeStatus,
    val createdAt: Instant,
    val expiresAt: Instant
)

data class DriverBridgeSessionSnapshot(
    val sessionId: String,
    val driverLabel: String,
    val vehiclePlate: String,
    val tripId: Long?,
    val tripCode: String?,
    val destinationName: String,
    val destinationLat: Double,
    val destinationLng: Double,
    val status: DriverBridgeStatus,
    val connectedAt: Instant?,
    val lastPingAt: Instant?,
    val latitude: Double?,
    val longitude: Double?,
    val heading: Double?,
    val speedKmh: Double?,
    val accuracyMeters: Double?,
    val pingCount: Long,
    val expiresAt: Instant,
    val latestPodVerification: PodVerificationResponse? = null
)

data class DriverBridgeTelemetryRequest(
    @field:DecimalMin("-90.0") @field:DecimalMax("90.0") val latitude: Double,
    @field:DecimalMin("-180.0") @field:DecimalMax("180.0") val longitude: Double,
    @field:DecimalMin("0.0") @field:DecimalMax("360.0") val heading: Double? = null,
    @field:DecimalMin("0.0") @field:DecimalMax("300.0") val speedKmh: Double? = null,
    @field:DecimalMin("0.0") @field:DecimalMax("50000.0") val accuracyMeters: Double? = null,
    @field:Size(max = 96) val idempotencyKey: String? = null,
    val capturedAt: Instant? = null,
    @field:DecimalMin("-40.0") @field:DecimalMax("60.0") val cargoTempCelsius: Double? = null,
    val doorOpen: Boolean? = null,
    @field:DecimalMin("0.0") @field:DecimalMax("100.0") val fuelPercent: Double? = null
)

data class DriverBridgeTelemetryBatchRequest(
    @field:Valid val pings: List<DriverBridgeTelemetryRequest>
)

data class DriverBridgeTelemetryAck(
    val sessionId: String,
    val acceptedCount: Int,
    val duplicatesIgnored: Int,
    val status: DriverBridgeStatus,
    val serverTimestamp: Instant
)
