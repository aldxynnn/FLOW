package com.aldxynnn.flowbackend.trip

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/public/track")
@Tag(name = "Public Customer Tracking")
class PublicTrackingController(
    private val publicTrackingService: PublicTrackingService
) {

    @Operation(summary = "Read-only sanitized shipment status and live location via signed tracking token")
    @GetMapping("/{token}")
    fun track(@PathVariable token: String): PublicTrackingResponse =
        publicTrackingService.getPublicTracking(token)

    @Operation(summary = "Read-only verified POD photo via signed tracking token")
    @GetMapping("/{token}/pod/photo")
    fun podPhoto(@PathVariable token: String): ResponseEntity<ByteArray> {
        val (contentType, bytes) = publicTrackingService.getPublicPodPhoto(token)
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(contentType))
            .header("Content-Disposition", "inline")
            .header("Cache-Control", "private, max-age=60")
            .body(bytes)
    }
}
