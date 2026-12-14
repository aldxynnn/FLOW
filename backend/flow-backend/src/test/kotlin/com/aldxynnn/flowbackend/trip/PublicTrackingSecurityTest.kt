package com.aldxynnn.flowbackend.trip

import com.aldxynnn.flowbackend.common.GoneException
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Instant
import java.time.temporal.ChronoUnit

@ExtendWith(MockitoExtension::class)
class PublicTrackingSecurityTest {

    @Mock
    lateinit var trips: TripRepository

    @Mock
    lateinit var locationHistory: TripLocationRepository

    @Mock
    lateinit var pods: TripPodRepository

    @Mock
    lateinit var podStorage: PodStorageService

    private lateinit var tokenService: TrackingTokenService
    private lateinit var publicTrackingService: PublicTrackingService
    private val objectMapper = ObjectMapper().registerModule(JavaTimeModule())

    @BeforeEach
    fun setUp() {
        tokenService = TrackingTokenService(
            secret = "super-secret-signing-key-for-public-tracking-tests-2026",
            defaultTtlHours = 48L
        )
        publicTrackingService = PublicTrackingService(
            trips = trips,
            locationHistory = locationHistory,
            pods = pods,
            podStorage = podStorage,
            tokenService = tokenService
        )
    }

    @Test
    fun `signed token validates cleanly and tampered tokens are rejected before hitting DB`() {
        val token = tokenService.generateToken()
        assertTrue(tokenService.isSignatureValid(token))

        val tampered = token.dropLast(1) + (if (token.last() == 'A') 'B' else 'A')
        assertFalse(tokenService.isSignatureValid(tampered))
        assertFalse(tokenService.isSignatureValid("unsigned-token"))
        assertFalse(tokenService.isSignatureValid(""))

        assertThrows(NoSuchElementException::class.java) {
            publicTrackingService.getPublicTracking(tampered)
        }
        verify(trips, never()).findByTrackingToken(tampered)
    }

    @Test
    fun `expired tracking token throws GoneException (HTTP 410)`() {
        val now = Instant.parse("2026-12-08T12:00:00Z")
        val token = tokenService.generateToken()
        val expiredTrip = Trip(
            id = 55L,
            code = "TRP-EXP-01",
            origin = "Jakarta",
            destination = "Bandung",
            vehiclePlate = "B 9999 FLW",
            driverUsername = "sensitive_driver_pii",
            status = TripStatus.IN_PROGRESS,
            trackingToken = token,
            trackingTokenExpiresAt = now.minus(1, ChronoUnit.HOURS)
        )
        `when`(trips.findByTrackingToken(token)).thenReturn(expiredTrip)

        assertThrows(GoneException::class.java) {
            publicTrackingService.getPublicTracking(token, now)
        }
    }

    @Test
    fun `public tracking response strictly excludes driver PII, internal plates, and internal POD notes`() {
        val now = Instant.parse("2026-12-08T12:00:00Z")
        val token = tokenService.generateToken()
        val trip = Trip(
            id = 77L,
            code = "TRP-PUB-77",
            origin = "Jakarta Hub",
            destination = "Surabaya Terminal",
            vehiclePlate = "B 7777 INTERNAL",
            driverUsername = "driver_secret_john_doe",
            status = TripStatus.COMPLETED,
            etaMinutes = 0,
            startedAt = now.minus(5, ChronoUnit.HOURS),
            completedAt = now.minus(10, ChronoUnit.MINUTES),
            latitude = -7.21,
            longitude = 112.72,
            lastLocationAt = now.minus(10, ChronoUnit.MINUTES),
            trackingToken = token,
            trackingTokenExpiresAt = now.plus(24, ChronoUnit.HOURS)
        )
        val pod = TripPod(
            id = 9L,
            tripId = 77L,
            recipientName = "PT Nusantara Logistics",
            notes = "INTERNAL NOTE: customer gate code 99441",
            photoPath = "trip-77/pod.jpg",
            photoContentType = "image/jpeg",
            photoSizeBytes = 12345L,
            submittedBy = "driver_secret_john_doe",
            submittedAt = now.minus(10, ChronoUnit.MINUTES)
        )

        `when`(trips.findByTrackingToken(token)).thenReturn(trip)
        `when`(locationHistory.findAllByTripIdOrderByRecordedAtAsc(77L)).thenReturn(
            listOf(TripLocation(1L, 77L, -6.2, 106.8, now.minus(5, ChronoUnit.HOURS)))
        )
        `when`(pods.findByTripId(77L)).thenReturn(pod)
        `when`(podStorage.exists("trip-77/pod.jpg")).thenReturn(true)

        val response = publicTrackingService.getPublicTracking(token, now)
        val serialized = objectMapper.writeValueAsString(response)

        assertEquals("TRP-PUB-77", response.tripCode)
        assertEquals(100, response.progressPercent)
        assertNotNull(response.pod)
        assertEquals("/api/public/track/$token/pod/photo", response.pod?.photoUrl)

        // Strict PII & internal notes exclusion assertions
        assertFalse(serialized.contains("driver_secret_john_doe"))
        assertFalse(serialized.contains("B 7777 INTERNAL"))
        assertFalse(serialized.contains("INTERNAL NOTE"))
        assertFalse(serialized.contains("99441"))
        assertFalse(serialized.contains("driverUsername"))
        assertFalse(serialized.contains("submittedBy"))
    }
}
