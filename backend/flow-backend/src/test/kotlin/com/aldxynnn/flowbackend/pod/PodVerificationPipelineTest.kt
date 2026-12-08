package com.aldxynnn.flowbackend.pod

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class PodVerificationPipelineTest {

    private val objectMapper = ObjectMapper()
    private val visionService = PodVisionAuditService(
        objectMapper = objectMapper,
        geminiApiKey = "",
        geminiModel = "gemini-2.5-flash"
    )
    private val verificationService = PodVerificationService(
        repository = mock(PodVerificationRepository::class.java),
        visionAuditService = visionService,
        auditService = mock(AuditService::class.java),
        broadcaster = mock(OpsEventBroadcaster::class.java)
    )

    @Test
    fun `layer 1 geo-lock passes within 150m and flags OUT_OF_GEOFENCE beyond 150m`() {
        val destLat = -6.2088
        val destLng = 106.8456

        // ~55 meters north (~0.0005 deg lat)
        val within = verificationService.evaluateGeoLock(
            captureLat = destLat + 0.0005,
            captureLng = destLng,
            destinationLat = destLat,
            destinationLng = destLng
        )
        assertEquals(GeoLockStatus.PASS, within.status)
        assertNotNull(within.distanceMeters)
        assertTrue(within.distanceMeters!! <= PodVerificationService.GEO_LOCK_MAX_METERS)

        // ~222 meters north (~0.0020 deg lat) -> exceeds 150m threshold
        val outside = verificationService.evaluateGeoLock(
            captureLat = destLat + 0.0020,
            captureLng = destLng,
            destinationLat = destLat,
            destinationLng = destLng
        )
        assertEquals(GeoLockStatus.OUT_OF_GEOFENCE, outside.status)
        assertNotNull(outside.distanceMeters)
        assertTrue(outside.distanceMeters!! > PodVerificationService.GEO_LOCK_MAX_METERS)

        // Missing coordinates -> UNAVAILABLE
        val unavailable = verificationService.evaluateGeoLock(null, null, destLat, destLng)
        assertEquals(GeoLockStatus.UNAVAILABLE, unavailable.status)
        assertNull(unavailable.distanceMeters)
    }

    @Test
    fun `layer 2 integrity validates mime type, magic bytes, and camera metadata`() {
        val validPng = createTestPng(320, 240, dark = false, textured = true)
        val ok = verificationService.evaluateIntegrity(
            imageBytes = validPng,
            contentType = "image/png",
            captureSource = "PWA_CAMERA_BRIDGE",
            cameraMetadata = "facing=environment;width=320;height=240"
        )
        assertTrue(ok.passed)

        // Missing camera metadata fails Layer 2
        val noMeta = verificationService.evaluateIntegrity(
            imageBytes = validPng,
            contentType = "image/png",
            captureSource = "PWA_CAMERA_BRIDGE",
            cameraMetadata = ""
        )
        assertFalse(noMeta.passed)
        assertTrue(noMeta.notes.contains("camera capture metadata", ignoreCase = true))

        // Spoofed MIME type (PNG bytes declared as JPEG) fails Layer 2
        val spoofed = verificationService.evaluateIntegrity(
            imageBytes = validPng,
            contentType = "image/jpeg",
            captureSource = "PWA_CAMERA_BRIDGE",
            cameraMetadata = "facing=environment"
        )
        assertFalse(spoofed.passed)
        assertTrue(spoofed.notes.contains("signature mismatch", ignoreCase = true))
    }

    @Test
    fun `layer 3 parses structured Gemini JSON including markdown fences`() {
        val rawGeminiResponse = """
            ```json
            {
              "aiStatus": "VERIFIED",
              "aiConfidence": 0.942,
              "extractedWaybill": "FLW-WB-88291",
              "aiSummary": "Clear daylight photo showing sealed cardboard parcel with visible waybill label and recipient signature."
            }
            ```
        """.trimIndent()

        val parsed = visionService.parseGeminiJson(rawGeminiResponse)
        assertEquals(PodAiStatus.VERIFIED, parsed.aiStatus)
        assertEquals(0.94, parsed.aiConfidence)
        assertEquals("FLW-WB-88291", parsed.extractedWaybill)
        assertEquals(PodAuditProvider.GEMINI, parsed.provider)
        assertTrue(parsed.aiSummary.contains("cardboard parcel"))
    }

    @Test
    fun `layer 3 deterministic heuristic fallback classifies sharp, dark, and blank images`() {
        // Sharp, bright, high-contrast image -> VERIFIED
        val sharpPng = createTestPng(400, 300, dark = false, textured = true)
        val verified = visionService.audit(sharpPng, "image/png", waybillHint = "TRIP-1001")
        assertEquals(PodAiStatus.VERIFIED, verified.aiStatus)
        assertEquals(PodAuditProvider.HEURISTIC, verified.provider)
        assertEquals("TRIP-1001", verified.extractedWaybill)
        assertTrue(verified.aiConfidence >= 0.80)

        // Pitch-dark image -> REJECTED
        val darkPng = createTestPng(400, 300, dark = true, textured = false)
        val darkResult = visionService.audit(darkPng, "image/png")
        assertEquals(PodAiStatus.REJECTED, darkResult.aiStatus)
        assertEquals(PodAuditProvider.HEURISTIC, darkResult.provider)
        assertTrue(darkResult.aiSummary.contains("dark", ignoreCase = true))

        // Uniform flat bright image (simulates extreme blur/blank wall) -> REJECTED
        val flatPng = createTestPng(400, 300, dark = false, textured = false)
        val flatResult = visionService.audit(flatPng, "image/png")
        assertEquals(PodAiStatus.REJECTED, flatResult.aiStatus)
        assertTrue(flatResult.aiSummary.contains("blank", ignoreCase = true) || flatResult.aiSummary.contains("blurred", ignoreCase = true))

        // Tiny low-res thumbnail -> REJECTED
        val tinyPng = createTestPng(32, 32, dark = false, textured = true)
        val tinyResult = visionService.audit(tinyPng, "image/png")
        assertEquals(PodAiStatus.REJECTED, tinyResult.aiStatus)
        assertTrue(tinyResult.aiSummary.contains("resolution", ignoreCase = true))
    }

    private fun createTestPng(width: Int, height: Int, dark: Boolean, textured: Boolean): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        if (dark) {
            g.color = Color(8, 8, 10)
            g.fillRect(0, 0, width, height)
        } else if (!textured) {
            g.color = Color(180, 180, 180)
            g.fillRect(0, 0, width, height)
        } else {
            // High-contrast checkerboard + label box representing a parcel/waybill
            for (y in 0 until height step 20) {
                for (x in 0 until width step 20) {
                    val bright = ((x / 20) + (y / 20)) % 2 == 0
                    g.color = if (bright) Color(235, 235, 230) else Color(45, 55, 65)
                    g.fillRect(x, y, 20, 20)
                }
            }
        }
        g.dispose()
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }
}
