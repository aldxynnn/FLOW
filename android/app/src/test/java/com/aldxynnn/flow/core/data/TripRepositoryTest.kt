package com.aldxynnn.flow.core.data

import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.aldxynnn.flow.core.network.ApiService
import com.aldxynnn.flow.core.network.LogoutRequest
import com.aldxynnn.flow.core.network.ReportTripIssueRequest
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripIssueStatus
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.core.network.TripRoute
import com.aldxynnn.flow.core.session.SessionStore
import com.aldxynnn.flow.core.work.OfflineSyncScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class TripRepositoryTest {

    private lateinit var api: ApiService
    private lateinit var session: SessionStore
    private lateinit var offlineQueue: OfflineQueueStore
    private lateinit var syncScheduler: OfflineSyncScheduler
    private lateinit var repository: TripRepository

    private val sampleTrip = Trip(
        id = 7L,
        code = "TRP-7",
        origin = "Jakarta",
        destination = "Surabaya",
        vehiclePlate = "B9090FL",
        driverUsername = "driver01",
        status = "ASSIGNED",
        etaMinutes = 120,
        startedAt = null,
        completedAt = null,
        latitude = null,
        longitude = null,
        lastLocationAt = null
    )

    @Before
    fun setUp() {
        api = mockk()
        session = mockk(relaxed = true)
        offlineQueue = mockk(relaxed = true)
        syncScheduler = mockk(relaxed = true)
        every { offlineQueue.pendingCount } returns flowOf(0)
        repository = TripRepository(api, session, offlineQueue, syncScheduler, Dispatchers.Unconfined)
    }

    @Test
    fun `startTrip queues offline action and schedules sync on IOException`() = runTest {
        coEvery { api.startTrip(7L) } throws IOException("no network")
        coEvery { session.cachedTrips() } returns listOf(sampleTrip)

        val result = repository.startTrip(sampleTrip)

        assertTrue(result is ActionResult.Queued)
        assertEquals("IN_PROGRESS", (result as ActionResult.Queued).trip?.status)
        coVerify(exactly = 1) { offlineQueue.enqueueStart(7L) }
        verify(exactly = 1) { syncScheduler.enqueue() }
        coVerify(exactly = 1) { session.updateCachedTrip(match { it.status == "IN_PROGRESS" }) }
    }

    @Test
    fun `updateLocation queues coordinate in Room when server returns 503`() = runTest {
        val body = """{"message":"unavailable"}""".toResponseBody("application/json".toMediaType())
        coEvery { api.updateLocation(7L, any(), any()) } throws HttpException(Response.error<Any>(503, body))
        coEvery { session.cachedTrips() } returns listOf(sampleTrip)

        val result = repository.updateLocation(7L, -6.2, 106.8, harshBrakingCount = 1)

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) {
            offlineQueue.enqueueLocation(
                tripId = 7L,
                latitude = -6.2,
                longitude = 106.8,
                recordedAtIso = any(),
                idempotencyKey = any(),
                speedKmh = null,
                harshBrakingCount = 1,
                rapidAccelerationCount = 0,
                overspeedCount = 0
            )
        }
        verify(exactly = 1) { syncScheduler.enqueue() }
    }

    @Test
    fun `getPod returns null when backend returns 404`() = runTest {
        val body = """{"message":"not found"}""".toResponseBody("application/json".toMediaType())
        coEvery { api.getPod(7L) } throws HttpException(Response.error<Any>(404, body))

        val result = repository.getPod(7L)

        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun `submitPod sends multipart parts with photo and recipient`() = runTest {
        val recipientSlot = slot<MultipartBody.Part>()
        val photoSlot = slot<MultipartBody.Part>()
        val expectedPod = TripPod(
            id = 1L,
            tripId = 7L,
            driverUsername = "driver01",
            recipientName = "Budi",
            notes = "Diterima baik",
            hasPhoto = true,
            photoUrl = "/api/trips/7/pod/photo",
            photoContentType = "image/jpeg",
            photoSizeBytes = 4L,
            latitude = -6.2,
            longitude = 106.8,
            submittedBy = "driver01",
            submittedAt = "2026-12-02T12:00:00Z"
        )
        coEvery {
            api.submitPod(
                id = 7L,
                recipientName = capture(recipientSlot),
                notes = any(),
                latitude = any(),
                longitude = any(),
                photo = capture(photoSlot)
            )
        } returns expectedPod

        val result = repository.submitPod(
            tripId = 7L,
            recipientName = " Budi ",
            notes = "Diterima baik",
            latitude = -6.2,
            longitude = 106.8,
            photoBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()),
            photoFileName = "pod.jpg"
        )

        assertTrue(result.isSuccess)
        assertEquals(expectedPod, result.getOrNull())
        assertTrue(recipientSlot.captured.headers?.get("Content-Disposition")?.contains("recipientName") == true)
        assertTrue(photoSlot.captured.headers?.get("Content-Disposition")?.contains("photo") == true)
    }

    @Test
    fun `reportIssue delegates trimmed description and coordinates`() = runTest {
        val reqSlot = slot<ReportTripIssueRequest>()
        val issue = TripIssue(
            id = 3L,
            tripId = 7L,
            tripCode = "TRP-7",
            driverUsername = "driver01",
            category = TripIssueCategory.TRAFFIC_DELAY,
            severity = TripIssueSeverity.HIGH,
            status = TripIssueStatus.OPEN,
            description = "Macet total",
            latitude = -6.2,
            longitude = 106.8,
            reportedBy = "driver01",
            reportedAt = "2026-12-02T12:00:00Z",
            resolutionNote = null,
            resolvedBy = null,
            resolvedAt = null
        )
        coEvery { api.reportIssue(7L, capture(reqSlot)) } returns issue

        val result = repository.reportIssue(
            tripId = 7L,
            category = TripIssueCategory.TRAFFIC_DELAY,
            severity = TripIssueSeverity.HIGH,
            description = "  Macet total  ",
            latitude = -6.2,
            longitude = 106.8
        )

        assertTrue(result.isSuccess)
        assertEquals("Macet total", reqSlot.captured.description)
        assertEquals(TripIssueSeverity.HIGH, reqSlot.captured.severity)
    }

    @Test
    fun `tripRoute returns route summary`() = runTest {
        val route = TripRoute(
            tripId = 7L,
            tripCode = "TRP-7",
            status = "IN_PROGRESS",
            pointCount = 2,
            totalDistanceMeters = 1250.0,
            startedAt = "2026-12-02T10:00:00Z",
            completedAt = null,
            coordinates = listOf(listOf(106.8, -6.2), listOf(106.81, -6.21)),
            points = emptyList()
        )
        coEvery { api.tripRoute(7L) } returns route

        val result = repository.tripRoute(7L)

        assertTrue(result.isSuccess)
        assertEquals(1250.0, result.getOrNull()?.totalDistanceMeters ?: 0.0, 0.01)
    }

    @Test
    fun `logout revokes refresh token and clears sync queue and session`() = runTest {
        every { session.currentRefreshToken() } returns "refresh-123"
        coEvery { api.logout(LogoutRequest(refreshToken = "refresh-123")) } returns Response.success(Unit)

        repository.logout()

        coVerify(exactly = 1) { api.logout(LogoutRequest(refreshToken = "refresh-123")) }
        verify(exactly = 1) { syncScheduler.cancel() }
        coVerify(exactly = 1) { offlineQueue.clear() }
        coVerify(exactly = 1) { session.clear() }
    }
}
