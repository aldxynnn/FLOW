package com.aldxynnn.flow.core.work

import com.aldxynnn.flow.core.local.OfflineActionEntity
import com.aldxynnn.flow.core.local.OfflineActionType
import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.aldxynnn.flow.core.network.ApiService
import com.aldxynnn.flow.core.network.LocationRequest
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.session.SessionStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class OfflineSyncProcessorTest {

    private lateinit var api: ApiService
    private lateinit var sessionStore: SessionStore
    private lateinit var offlineQueue: OfflineQueueStore
    private lateinit var processor: OfflineSyncProcessor

    private val sampleTrip = Trip(
        id = 10L,
        code = "TRP-10",
        origin = "Jakarta",
        destination = "Bandung",
        vehiclePlate = "B1234CD",
        driverUsername = "driver01",
        status = "IN_PROGRESS",
        etaMinutes = 90,
        startedAt = "2026-12-02T10:00:00Z",
        completedAt = null,
        latitude = -6.2,
        longitude = 106.8,
        lastLocationAt = "2026-12-02T10:05:00Z"
    )

    @Before
    fun setUp() {
        api = mockk()
        sessionStore = mockk(relaxed = true)
        offlineQueue = mockk(relaxed = true)
        processor = OfflineSyncProcessor(api, sessionStore, offlineQueue)
    }

    @Test
    fun `processes start location and complete in strict FIFO order with recordedAt`() = runTest {
        val actions = listOf(
            OfflineActionEntity(id = 1L, type = OfflineActionType.START, tripId = 10L),
            OfflineActionEntity(
                id = 2L,
                type = OfflineActionType.LOCATION,
                tripId = 10L,
                latitude = -6.2,
                longitude = 106.8,
                recordedAtIso = "2026-12-02T10:04:00Z"
            ),
            OfflineActionEntity(id = 3L, type = OfflineActionType.COMPLETE, tripId = 10L)
        )
        val expectedLocation = LocationRequest(-6.2, 106.8, recordedAt = "2026-12-02T10:04:00Z")
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.startTrip(10L) } returns sampleTrip
        coEvery { api.updateLocation(10L, expectedLocation) } returns sampleTrip
        coEvery { api.completeTrip(10L) } returns sampleTrip.copy(status = "COMPLETED")

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.SUCCESS, outcome)
        coVerifyOrder {
            api.startTrip(10L)
            offlineQueue.deleteById(1L)
            api.updateLocation(10L, expectedLocation)
            offlineQueue.deleteById(2L)
            api.completeTrip(10L)
            offlineQueue.deleteById(3L)
        }
    }

    @Test
    fun `propagates idempotency key, recordedAt, and aggregated safety events on location sync`() = runTest {
        val actions = listOf(
            OfflineActionEntity(
                id = 5L,
                type = OfflineActionType.LOCATION,
                tripId = 10L,
                latitude = -6.21,
                longitude = 106.85,
                recordedAtIso = "2026-12-02T10:15:00Z",
                idempotencyKey = "loc-10-fixed-uuid",
                speedKmh = 94.0,
                harshBrakingCount = 2,
                rapidAccelerationCount = 1,
                overspeedCount = 1
            )
        )
        val expectedPayload = LocationRequest(
            latitude = -6.21,
            longitude = 106.85,
            recordedAt = "2026-12-02T10:15:00Z",
            speedKmh = 94.0,
            harshBrakingCount = 2,
            rapidAccelerationCount = 1,
            overspeedCount = 1
        )
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.updateLocation(10L, expectedPayload, "loc-10-fixed-uuid") } returns sampleTrip

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.SUCCESS, outcome)
        coVerify(exactly = 1) { api.updateLocation(10L, expectedPayload, "loc-10-fixed-uuid") }
        coVerify(exactly = 1) { offlineQueue.deleteById(5L) }
    }

    @Test
    fun `isolates FIFO blocking per trip so Trip B still syncs when Trip A fails with IOException`() = runTest {
        val actions = listOf(
            OfflineActionEntity(id = 1L, type = OfflineActionType.START, tripId = 10L),
            OfflineActionEntity(id = 2L, type = OfflineActionType.LOCATION, tripId = 10L, latitude = -6.2, longitude = 106.8),
            OfflineActionEntity(
                id = 3L,
                type = OfflineActionType.LOCATION,
                tripId = 20L,
                latitude = -6.9,
                longitude = 107.6,
                recordedAtIso = "2026-12-02T10:20:00Z"
            )
        )
        val tripBPayload = LocationRequest(-6.9, 107.6, recordedAt = "2026-12-02T10:20:00Z")
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.startTrip(10L) } throws IOException("timeout")
        coEvery { api.updateLocation(20L, tripBPayload) } returns sampleTrip.copy(id = 20L)

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.RETRY, outcome)
        coVerify(exactly = 1) { offlineQueue.markFailedAttempt(1L, "timeout") }
        coVerify(exactly = 0) { api.updateLocation(10L, any()) }
        coVerify(exactly = 1) { api.updateLocation(20L, tripBPayload) }
        coVerify(exactly = 1) { offlineQueue.deleteById(3L) }
    }

    @Test
    fun `drops poison queue item after MAX_RETRY_ATTEMPTS and processes remaining items`() = runTest {
        val actions = listOf(
            OfflineActionEntity(
                id = 1L,
                type = OfflineActionType.START,
                tripId = 10L,
                attempts = OfflineSyncProcessor.MAX_RETRY_ATTEMPTS
            ),
            OfflineActionEntity(id = 2L, type = OfflineActionType.COMPLETE, tripId = 20L)
        )
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.completeTrip(20L) } returns sampleTrip.copy(id = 20L, status = "COMPLETED")

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.SUCCESS, outcome)
        coVerify(exactly = 1) { offlineQueue.deleteById(1L) }
        coVerify(exactly = 0) { api.startTrip(10L) }
        coVerify(exactly = 1) { api.completeTrip(20L) }
        coVerify(exactly = 1) { offlineQueue.deleteById(2L) }
    }

    @Test
    fun `handles unexpected runtime exceptions gracefully without crashing sync worker`() = runTest {
        val actions = listOf(
            OfflineActionEntity(id = 1L, type = OfflineActionType.START, tripId = 10L)
        )
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.startTrip(10L) } throws IllegalStateException("Malformed JSON body")

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.RETRY, outcome)
        coVerify(exactly = 1) { offlineQueue.markFailedAttempt(1L, "Malformed JSON body") }
    }

    @Test
    fun `clears auth and retains remaining queue items on 401`() = runTest {
        val actions = listOf(
            OfflineActionEntity(id = 1L, type = OfflineActionType.START, tripId = 10L),
            OfflineActionEntity(id = 2L, type = OfflineActionType.LOCATION, tripId = 10L, latitude = -6.2, longitude = 106.8)
        )
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.startTrip(10L) } throws httpException(401)

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.SESSION_EXPIRED, outcome)
        coVerify(exactly = 1) { sessionStore.clearAuthentication() }
        coVerify(exactly = 0) { offlineQueue.deleteById(any()) }
    }

    @Test
    fun `drops action on 409 conflict and continues`() = runTest {
        val actions = listOf(
            OfflineActionEntity(id = 1L, type = OfflineActionType.START, tripId = 10L),
            OfflineActionEntity(
                id = 2L,
                type = OfflineActionType.LOCATION,
                tripId = 20L,
                latitude = -6.9,
                longitude = 107.6,
                recordedAtIso = "2026-12-02T10:30:00Z"
            )
        )
        val expected = LocationRequest(-6.9, 107.6, recordedAt = "2026-12-02T10:30:00Z")
        coEvery { offlineQueue.getAllOrdered() } returns actions
        coEvery { api.startTrip(10L) } throws httpException(409)
        coEvery { api.updateLocation(20L, expected) } returns sampleTrip.copy(id = 20L)

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.SUCCESS, outcome)
        coVerify(exactly = 1) { offlineQueue.deleteById(1L) }
        coVerify(exactly = 1) { offlineQueue.deleteById(2L) }
    }

    @Test
    fun `drops corrupt location row with null coordinates without failing batch`() = runTest {
        val actions = listOf(
            OfflineActionEntity(id = 1L, type = OfflineActionType.LOCATION, tripId = 10L, latitude = null, longitude = null)
        )
        coEvery { offlineQueue.getAllOrdered() } returns actions

        val outcome = processor.processQueue()

        assertEquals(SyncOutcome.SUCCESS, outcome)
        coVerify(exactly = 1) { offlineQueue.deleteById(1L) }
        coVerify(exactly = 0) { api.updateLocation(any(), any()) }
    }

    private fun httpException(code: Int): HttpException {
        val body = """{"message":"error"}""".toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(code, body))
    }
}
