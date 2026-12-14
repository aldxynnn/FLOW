package com.aldxynnn.flowbackend.pod

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
    fun `layer 1 integrity validates mime type, magic bytes, file size, and capture source`() {
        val validPng = createTestPng(320, 240, dark = false, textured = true)
        val ok = verificationService.evaluateIntegrity(
            imageBytes = validPng,
            contentType = "image/png",
            captureSource = "MOBILE_CAMERA"
        )
        assertTrue(ok.passed)
        assertTrue(ok.notes.contains("magic-byte signature", ignoreCase = true))

        // Missing capture source fails Layer 1
        val noSource = verificationService.evaluateIntegrity(
            imageBytes = validPng,
            contentType = "image/png",
            captureSource = ""
        )
        assertFalse(noSource.passed)
        assertTrue(noSource.notes.contains("capture source", ignoreCase = true))

        // Spoofed MIME type (PNG bytes declared as JPEG) fails Layer 1
        val spoofed = verificationService.evaluateIntegrity(
            imageBytes = validPng,
            contentType = "image/jpeg",
            captureSource = "MOBILE_CAMERA"
        )
        assertFalse(spoofed.passed)
        assertTrue(spoofed.notes.contains("signature mismatch", ignoreCase = true))

        // Oversized payload fails Layer 1
        val oversized = ByteArray(PodVerificationService.MAX_PHOTO_BYTES + 1).apply {
            this[0] = 0xFF.toByte()
            this[1] = 0xD8.toByte()
            this[2] = 0xFF.toByte()
        }
        val tooBig = verificationService.evaluateIntegrity(
            imageBytes = oversized,
            contentType = "image/jpeg",
            captureSource = "MOBILE_CAMERA"
        )
        assertFalse(tooBig.passed)
        assertTrue(tooBig.notes.contains("5 MB", ignoreCase = true))
    }

    @Test
    fun `layer 2 parses structured Gemini JSON including markdown fences`() {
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
    fun `layer 2 deterministic heuristic fallback classifies sharp, dark, and blank images`() {
        val sharpPng = createTestPng(400, 300, dark = false, textured = true)
        val verified = visionService.audit(sharpPng, "image/png", waybillHint = "TRIP-1001")
        assertEquals(PodAiStatus.VERIFIED, verified.aiStatus)
        assertEquals(PodAuditProvider.HEURISTIC, verified.provider)
        assertEquals("TRIP-1001", verified.extractedWaybill)
        assertTrue(verified.aiConfidence >= 0.80)

        val darkPng = createTestPng(400, 300, dark = true, textured = false)
        val darkResult = visionService.audit(darkPng, "image/png")
        assertEquals(PodAiStatus.REJECTED, darkResult.aiStatus)
        assertEquals(PodAuditProvider.HEURISTIC, darkResult.provider)
        assertTrue(darkResult.aiSummary.contains("dark", ignoreCase = true))

        val flatPng = createTestPng(400, 300, dark = false, textured = false)
        val flatResult = visionService.audit(flatPng, "image/png")
        assertEquals(PodAiStatus.REJECTED, flatResult.aiStatus)
        assertTrue(flatResult.aiSummary.contains("blank", ignoreCase = true) || flatResult.aiSummary.contains("blurred", ignoreCase = true))

        val tinyPng = createTestPng(32, 32, dark = false, textured = true)
        val tinyResult = visionService.audit(tinyPng, "image/png")
        assertEquals(PodAiStatus.REJECTED, tinyResult.aiStatus)
        assertTrue(tinyResult.aiSummary.contains("resolution", ignoreCase = true))
    }

    @Test
    fun `evaluateAudit downgrades VERIFIED to NEEDS_REVIEW when integrity check fails`() {
        val sharpPng = createTestPng(400, 300, dark = false, textured = true)
        val audit = verificationService.evaluateAudit(
            imageBytes = sharpPng,
            contentType = "image/jpeg", // mismatched magic bytes for PNG
            captureSource = "MOBILE_CAMERA",
            waybillHint = "TRP-42"
        )
        assertFalse(audit.integrity.passed)
        assertEquals(PodAiStatus.NEEDS_REVIEW, audit.finalAiStatus)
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
            for (y in 0 until height step 20) {
                for (x in 0 until width step 20) {
                    g.color = if (((x + y) / 20) % 2 == 0) Color(235, 235, 235) else Color(45, 70, 60)
                    g.fillRect(x, y, 20, 20)
                }
            }
            g.color = Color.WHITE
            g.fillRect(width / 4, height / 4, width / 2, height / 2)
            g.color = Color.BLACK
            g.drawRect(width / 4 + 4, height / 4 + 4, width / 2 - 8, height / 2 - 8)
        }
        g.dispose()
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }
}
