package com.aldxynnn.flowbackend.bridge

import com.aldxynnn.flowbackend.audit.AuditService
import com.aldxynnn.flowbackend.common.UnauthorizedException
import com.aldxynnn.flowbackend.pod.GeoLockStatus
import com.aldxynnn.flowbackend.pod.PodAiStatus
import com.aldxynnn.flowbackend.pod.PodVerification
import com.aldxynnn.flowbackend.pod.PodVerificationRepository
import com.aldxynnn.flowbackend.pod.PodVerificationService
import com.aldxynnn.flowbackend.pod.PodVisionAuditService
import com.aldxynnn.flowbackend.trip.PodStorageService
import com.aldxynnn.flowbackend.trip.StoredPodPhoto
import com.aldxynnn.flowbackend.trip.TripPodRepository
import com.aldxynnn.flowbackend.trip.TripRepository
import com.aldxynnn.flowbackend.websocket.OpsEventBroadcaster
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.any
import org.mockito.Mockito.anyLong
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.mock.web.MockMultipartFile
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class DriverBridgeServiceTest {

    private lateinit var service: DriverBridgeService
    private lateinit var broadcaster: OpsEventBroadcaster

    @BeforeEach
    fun setUp() {
        val tokenService = DriverBridgeTokenService("test-bridge-secret-key-at-least-32-chars", 30L)
        val trips = mock(TripRepository::class.java)
        val tripPods = mock(TripPodRepository::class.java)
        val podStorage = object : PodStorageService {
            override fun store(tripId: Long, file: org.springframework.web.multipart.MultipartFile): StoredPodPhoto =
                StoredPodPhoto(
                    relativePath = "bridge-test.png",
                    contentType = file.contentType ?: "image/png",
                    sizeBytes = file.size
                )

            override fun load(relativePath: String): ByteArray = ByteArray(0)
            override fun deleteIfExists(relativePath: String) = Unit
        }
        val podVerificationRepo = mock(PodVerificationRepository::class.java)
        val auditService = mock(AuditService::class.java)
        broadcaster = mock(OpsEventBroadcaster::class.java)

        `when`(podVerificationRepo.save(anyObject())).thenAnswer { inv ->
            val entity = inv.getArgument<PodVerification>(0)
            entity.id = 42L
            entity
        }

        val visionService = PodVisionAuditService(ObjectMapper(), geminiApiKey = "")
        val verificationService = PodVerificationService(
            repository = podVerificationRepo,
            visionAuditService = visionService,
            auditService = auditService,
            broadcaster = broadcaster
        )

        service = DriverBridgeService(
            tokenService = tokenService,
            trips = trips,
            tripPods = tripPods,
            podStorage = podStorage,
            podVerificationService = verificationService,
            auditService = auditService,
            broadcaster = broadcaster
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> anyObject(): T {
        any<T>()
        return null as T
    }

    @Test
    fun `pairs phone, ingests idempotent telemetry, and runs 3-layer POD audit`() {
        val paired = service.pairPhone(
            PairPhoneRequest(
                driverLabel = "Demo Phone Driver",
                vehiclePlate = "B 8801 PWA",
                destinationName = "Jakarta Logistics Hub",
                destinationLat = -6.2088,
                destinationLng = 106.8456
            ),
            issuedBy = "demo_admin"
        )

        assertTrue(paired.pairingPath.startsWith("/driver-live/"))
        assertEquals(DriverBridgeStatus.WAITING, paired.status)

        // Ingest telemetry with duplicate idempotency key
        val ack = service.ingestTelemetry(
            paired.token,
            listOf(
                DriverBridgeTelemetryRequest(
                    latitude = -6.2087,
                    longitude = 106.8456,
                    heading = 180.0,
                    speedKmh = 42.5,
                    accuracyMeters = 8.0,
                    idempotencyKey = "ping-1"
                ),
                DriverBridgeTelemetryRequest(
                    latitude = -6.2087,
                    longitude = 106.8456,
                    heading = 180.0,
                    speedKmh = 42.5,
                    accuracyMeters = 8.0,
                    idempotencyKey = "ping-1"
                )
            )
        )
        assertEquals(1, ack.acceptedCount)
        assertEquals(1, ack.duplicatesIgnored)
        assertEquals(DriverBridgeStatus.STREAMING, ack.status)

        // Submit live camera POD within 150m of destination
        val photoBytes = createSharpPng()
        val multipart = MockMultipartFile("photo", "pod.png", "image/png", photoBytes)
        val verification = service.submitPod(
            token = paired.token,
            recipientName = "Budi Santoso",
            notes = "Left at receiving dock",
            latitude = -6.2087,
            longitude = 106.8456,
            captureSource = "PWA_CAMERA_BRIDGE",
            cameraMetadata = "facing=environment;res=400x300",
            photo = multipart
        )

        assertEquals(GeoLockStatus.PASS, verification.geoLockStatus)
        assertTrue(verification.integrityPassed)
        assertEquals(PodAiStatus.VERIFIED, verification.aiStatus)
        assertEquals(paired.sessionId, verification.bridgeSessionId)
    }

    @Test
    fun `rejects unauthorized telemetry with forged token`() {
        assertThrows(UnauthorizedException::class.java) {
            service.ingestTelemetry(
                "forged.token",
                listOf(DriverBridgeTelemetryRequest(latitude = -6.2, longitude = 106.8))
            )
        }
    }

    private fun createSharpPng(): ByteArray {
        val img = BufferedImage(320, 240, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        for (y in 0 until 240 step 16) {
            for (x in 0 until 320 step 16) {
                g.color = if (((x / 16) + (y / 16)) % 2 == 0) Color(240, 240, 235) else Color(40, 50, 60)
                g.fillRect(x, y, 16, 16)
            }
        }
        g.dispose()
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }
}
