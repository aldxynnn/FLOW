package com.aldxynnn.flowbackend.bridge

import com.aldxynnn.flowbackend.pod.PodVerificationResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/api/driver-bridge")
@Tag(name = "Driver Bridge & Anti-Fraud POD")
class DriverBridgeController(
    private val service: DriverBridgeService
) {

    @PreAuthorize("hasAnyRole('ADMIN','DISPATCHER')")
    @PostMapping("/pair")
    fun pair(
        @Valid @RequestBody(required = false) request: PairPhoneRequest?,
        authentication: Authentication
    ): PairPhoneResponse = service.pairPhone(request, authentication.name)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/sessions")
    fun listSessions(): List<DriverBridgeSessionSnapshot> = service.listActiveSessions()

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/sessions/{sessionId}")
    fun getSession(@PathVariable sessionId: String): DriverBridgeSessionSnapshot =
        service.getSessionForOps(sessionId)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/pod-verifications")
    fun listRecentPodVerifications(): List<PodVerificationResponse> =
        service.listRecentPodVerifications()

    // --- Ephemeral Bridge-Token-Authorized Endpoints (no JWT required; strictly signed HMAC + 30m TTL) ---

    @GetMapping("/live/{token}")
    fun getLiveSession(@PathVariable token: String): DriverBridgeSessionSnapshot =
        service.getLiveSession(token)

    @PostMapping("/live/{token}/telemetry")
    fun ingestTelemetry(
        @PathVariable token: String,
        @Valid @RequestBody request: DriverBridgeTelemetryRequest
    ): DriverBridgeTelemetryAck = service.ingestTelemetry(token, listOf(request))

    @PostMapping("/live/{token}/telemetry/batch")
    fun ingestTelemetryBatch(
        @PathVariable token: String,
        @Valid @RequestBody request: DriverBridgeTelemetryBatchRequest
    ): DriverBridgeTelemetryAck = service.ingestTelemetry(token, request.pings)

    @PostMapping("/live/{token}/disconnect")
    fun disconnect(@PathVariable token: String): DriverBridgeSessionSnapshot =
        service.markDisconnected(token)

    @PostMapping("/live/{token}/pod", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun submitPod(
        @PathVariable token: String,
        @RequestParam recipientName: String,
        @RequestParam(required = false) notes: String?,
        @RequestParam(required = false) latitude: Double?,
        @RequestParam(required = false) longitude: Double?,
        @RequestParam(required = false, defaultValue = "PWA_CAMERA_BRIDGE") captureSource: String,
        @RequestParam(required = false) cameraMetadata: String?,
        @RequestPart("photo") photo: MultipartFile
    ): PodVerificationResponse = service.submitPod(
        token = token,
        recipientName = recipientName,
        notes = notes,
        latitude = latitude,
        longitude = longitude,
        captureSource = captureSource,
        cameraMetadata = cameraMetadata,
        photo = photo
    )
}
