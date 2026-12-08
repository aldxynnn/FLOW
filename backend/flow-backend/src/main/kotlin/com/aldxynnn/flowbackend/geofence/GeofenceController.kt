package com.aldxynnn.flowbackend.geofence

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/geofences")
@Tag(name = "PostGIS Geofencing")
class GeofenceController(
    private val geofenceService: GeofenceService
) {

    @Operation(summary = "List all configured geofence polygons")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping
    fun list(): List<GeofenceResponse> = geofenceService.listAll()

    @Operation(summary = "Get a single geofence by ID")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/{id}")
    fun get(@PathVariable id: Long): GeofenceResponse = geofenceService.get(id)

    @Operation(summary = "Create a new polygon geofence (SRID 4326)")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @Valid @RequestBody request: CreateGeofenceRequest,
        authentication: Authentication?
    ): GeofenceResponse = geofenceService.create(request, authentication?.name)

    @Operation(summary = "Update an existing geofence polygon or metadata")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PutMapping("/{id}")
    fun update(
        @PathVariable id: Long,
        @Valid @RequestBody request: UpdateGeofenceRequest
    ): GeofenceResponse = geofenceService.update(id, request)

    @Operation(summary = "Enable or disable a geofence")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @PatchMapping("/{id}/toggle")
    fun toggle(
        @PathVariable id: Long,
        @RequestBody request: ToggleGeofenceRequest
    ): GeofenceResponse = geofenceService.toggleActive(id, request.active)

    @Operation(summary = "Delete a geofence")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: Long) {
        geofenceService.delete(id)
    }

    @Operation(summary = "List recent geofence ENTER / EXIT events with dwell times")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER','DISPATCHER')")
    @GetMapping("/events")
    fun recentEvents(
        @RequestParam(defaultValue = "50") limit: Int
    ): List<GeofenceEventResponse> = geofenceService.listRecentEvents(limit)
}
