package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.common.ratelimit.RateLimitService
import com.aldxynnn.flowbackend.common.requireRole
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.nio.charset.StandardCharsets
import java.time.Instant

@RestController
@RequestMapping("/api/trips")
@Tag(name = "Trips")
class TripController(
    private val service: TripService,
    private val rateLimits: RateLimitService? = null
) {

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping
    fun list(authentication: Authentication): List<TripResponse> =
        service.listFor(authentication.name, authentication.requireRole())

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/{id}")
    fun getOne(
        @PathVariable id: Long,
        authentication: Authentication
    ): TripResponse = service.getById(id, authentication.name, authentication.requireRole())

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/export")
    fun exportCsv(
        @RequestParam(required = false) status: TripStatus?,
        @RequestParam(required = false) driverUsername: String?,
        @RequestParam(required = false) vehiclePlate: String?,
        @RequestParam(required = false) from: Instant?,
        @RequestParam(required = false) to: Instant?
    ): ResponseEntity<ByteArray> {
        val csv = service.exportCsv(status, driverUsername, vehiclePlate, from, to)
        return ResponseEntity.ok()
            .contentType(MediaType("text", "csv", StandardCharsets.UTF_8))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"flow-trips-export.csv\"")
            .body(csv.toByteArray(StandardCharsets.UTF_8))
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PostMapping
    fun create(
        @Valid @RequestBody request: CreateTripRequest
    ): TripResponse = service.create(request)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @PostMapping("/{id}/tracking-token")
    fun issueTrackingToken(
        @PathVariable id: Long
    ): TripResponse = service.issueTrackingToken(id)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @PostMapping("/{id}/assign")
    fun assign(
        @PathVariable id: Long,
        @Valid @RequestBody request: AssignTripRequest
    ): TripResponse = service.assign(id, request)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @PostMapping("/{id}/cancel")
    fun cancel(
        @PathVariable id: Long,
        @Valid @RequestBody(required = false) request: CancelTripRequest?,
        authentication: Authentication
    ): TripResponse = service.cancel(id, authentication.requireRole(), request)

    @PreAuthorize("hasRole('DRIVER')")
    @PostMapping("/{id}/start")
    fun start(
        @PathVariable id: Long,
        authentication: Authentication
    ): TripResponse = service.start(id, authentication.name)

    @PreAuthorize("hasRole('DRIVER')")
    @PostMapping("/{id}/complete")
    fun complete(
        @PathVariable id: Long,
        authentication: Authentication
    ): TripResponse = service.complete(id, authentication.name)

    @PreAuthorize("hasRole('DRIVER')")
    @PostMapping("/{id}/location")
    fun location(
        @PathVariable id: Long,
        authentication: Authentication,
        @RequestHeader(value = "Idempotency-Key", required = false) idempotencyKey: String? = null,
        @Valid @RequestBody request: LocationRequest
    ): TripResponse {
        rateLimits?.enforce(rateLimits.telemetryPerUser, authentication.name)
        return service.location(id, authentication.name, request, idempotencyKey)
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/{id}/locations")
    fun locations(
        @PathVariable id: Long,
        authentication: Authentication
    ): List<TripLocationResponse> =
        service.locations(id, authentication.name, authentication.requireRole())

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/{id}/route")
    fun route(
        @PathVariable id: Long,
        authentication: Authentication
    ): TripRouteResponse =
        service.route(id, authentication.name, authentication.requireRole())

    @PreAuthorize("hasRole('DRIVER')")
    @PostMapping("/{id}/pod", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun submitPod(
        @PathVariable id: Long,
        authentication: Authentication,
        @RequestParam recipientName: String,
        @RequestParam(required = false) notes: String?,
        @RequestParam(required = false) latitude: Double?,
        @RequestParam(required = false) longitude: Double?,
        @RequestParam(required = false, defaultValue = "MOBILE_CAMERA") captureSource: String,
        @RequestPart(value = "photo", required = false) photo: MultipartFile?
    ): TripPodResponse {
        rateLimits?.enforce(rateLimits.podUploadPerUser, authentication.name)
        return service.submitPod(
            id = id,
            username = authentication.name,
            recipientName = recipientName,
            notes = notes,
            latitude = latitude,
            longitude = longitude,
            photo = photo,
            captureSource = captureSource
        )
    }

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/{id}/pod")
    fun getPod(
        @PathVariable id: Long,
        authentication: Authentication
    ): TripPodResponse = service.getPod(id, authentication.name, authentication.requireRole())

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/{id}/pod/photo")
    fun getPodPhoto(
        @PathVariable id: Long,
        authentication: Authentication
    ): ResponseEntity<ByteArray> {
        val (contentType, bytes) = service.getPodPhoto(id, authentication.name, authentication.requireRole())
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(contentType))
            .header("Content-Disposition", "inline")
            .header("Cache-Control", "private, no-store")
            .body(bytes)
    }

    @PreAuthorize("hasRole('DRIVER')")
    @PostMapping("/{id}/issues")
    fun reportIssue(
        @PathVariable id: Long,
        authentication: Authentication,
        @Valid @RequestBody request: ReportTripIssueRequest
    ): TripIssueResponse = service.reportIssue(id, authentication.name, request)

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER','DRIVER')")
    @GetMapping("/{id}/issues")
    fun listIssues(
        @PathVariable id: Long,
        authentication: Authentication
    ): List<TripIssueResponse> = service.listIssues(id, authentication.name, authentication.requireRole())

    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @PatchMapping("/{id}/issues/{issueId}")
    fun updateIssue(
        @PathVariable id: Long,
        @PathVariable issueId: Long,
        authentication: Authentication,
        @Valid @RequestBody request: UpdateTripIssueRequest
    ): TripIssueResponse = service.updateIssue(id, issueId, authentication.name, request)
}
