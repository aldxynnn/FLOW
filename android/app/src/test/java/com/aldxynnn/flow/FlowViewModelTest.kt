package com.aldxynnn.flow

import app.cash.turbine.test
import com.aldxynnn.flow.core.data.ActionResult
import com.aldxynnn.flow.core.data.LocalLocationUpdate
import com.aldxynnn.flow.core.data.TripRepository
import com.aldxynnn.flow.core.location.DrivingSafetyMonitor
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.core.location.LocationTrackingStateHolder
import com.aldxynnn.flow.core.media.PodImageCompressor
import com.aldxynnn.flow.core.network.LoginResponse
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripIssueStatus
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.core.network.TripRoute
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.core.session.SessionStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlowViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var repository: TripRepository
    private lateinit var sessionStore: SessionStore
    private lateinit var trackingStateHolder: LocationTrackingStateHolder
    private lateinit var drivingSafetyMonitor: DrivingSafetyMonitor
    private lateinit var podImageCompressor: PodImageCompressor
    private lateinit var sessionFlow: MutableStateFlow<Session?>
    private lateinit var pendingCountFlow: MutableStateFlow<Int>
    private lateinit var locationUpdatesFlow: MutableSharedFlow<LocalLocationUpdate>

    private val assignedTrip = Trip(
        id = 1L,
        code = "TRP-100",
        origin = "Jakarta",
        destination = "Bekasi",
        vehiclePlate = "B1000FL",
        driverUsername = "driver01",
        status = "ASSIGNED",
        etaMinutes = 45,
        startedAt = null,
        completedAt = null,
        latitude = -6.2,
        longitude = 106.8,
        lastLocationAt = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        sessionFlow = MutableStateFlow(null)
        pendingCountFlow = MutableStateFlow(0)
        locationUpdatesFlow = MutableSharedFlow(extraBufferCapacity = 16)

        repository = mockk(relaxed = true)
        sessionStore = mockk(relaxed = true)
        trackingStateHolder = LocationTrackingStateHolder()
        drivingSafetyMonitor = mockk(relaxed = true)
        podImageCompressor = mockk(relaxed = true)
        every { drivingSafetyMonitor.state } returns MutableStateFlow(DrivingSafetyState())

        every { repository.locationUpdates } returns locationUpdatesFlow
        every { repository.pendingOfflineCount } returns pendingCountFlow
        every { sessionStore.session } returns sessionFlow
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): FlowViewModel =
        FlowViewModel(repository, sessionStore, trackingStateHolder, drivingSafetyMonitor, podImageCompressor)

    @Test
    fun `login with blank fields sets validation error in uiState`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.login("", "secret123")
        advanceUntilIdle()

        assertEquals("Username and password are required.", vm.uiState.value.loginError)
        coVerify(exactly = 0) { repository.login(any(), any()) }
    }

    @Test
    fun `login network errors show a retry message without exposing host details`() = runTest {
        coEvery { repository.login(any(), any()) } throws java.net.UnknownHostException("private-api.invalid")
        val vm = createViewModel()
        advanceUntilIdle()

        vm.login("driver01", "password123")
        advanceUntilIdle()

        assertEquals("Couldn’t connect to Flow. Check your connection and try again.", vm.uiState.value.loginError)
        assertEquals(false, vm.uiState.value.authLoading)
        coVerify(exactly = 0) { sessionStore.saveLogin(any()) }
    }

    @Test
    fun `login success saves session and enqueues pending sync`() = runTest {
        val loginResponse = LoginResponse(
            accessToken = "acc-1",
            refreshToken = "ref-1",
            expiresIn = 900,
            role = "DRIVER",
            username = "driver01"
        )
        coEvery { repository.login("driver01", "password123") } returns loginResponse
        coEvery { repository.trips() } returns Result.success(listOf(assignedTrip))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.login("driver01", "password123")
        advanceUntilIdle()

        coVerify(exactly = 1) { sessionStore.saveLogin(loginResponse) }
        coVerify(exactly = 1) { repository.enqueuePendingSync() }
        assertNull(vm.uiState.value.loginError)
    }

    @Test
    fun `token rotation for same user does not re-trigger full refreshAll`() = runTest {
        coEvery { repository.trips() } returns Result.success(listOf(assignedTrip))
        sessionFlow.value = Session("acc-1", "ref-1", 1000L, "driver01", "DRIVER")

        val vm = createViewModel()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.sessionLoaded)
        coVerify(exactly = 1) { repository.trips() }

        // Rotate access + refresh tokens for the same identity
        sessionFlow.value = Session("acc-2", "ref-2", 2000L, "driver01", "DRIVER")
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.trips() }
    }

    @Test
    fun `startTrip applied updates trip status and emits StartLocationTracking event`() = runTest {
        val started = assignedTrip.copy(status = "IN_PROGRESS")
        coEvery { repository.trips() } returns Result.success(listOf(assignedTrip))
        coEvery { repository.startTrip(assignedTrip) } returns ActionResult.Applied(started)
        sessionFlow.value = Session("acc", "ref", 0L, "driver01", "DRIVER")

        val vm = createViewModel()
        advanceUntilIdle()

        vm.events.test {
            vm.startTrip(assignedTrip)
            advanceUntilIdle()

            val msgEvent = awaitItem()
            assertTrue(msgEvent is FlowUiEvent.ShowMessage)
            val trackEvent = awaitItem()
            assertEquals(FlowUiEvent.StartLocationTracking(1L, "TRP-100"), trackEvent)
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals("IN_PROGRESS", vm.uiState.value.trips.first().status)
    }

    @Test
    fun `completeTrip emits StopLocationTracking when no other trip is active`() = runTest {
        val inProgress = assignedTrip.copy(status = "IN_PROGRESS")
        val completed = assignedTrip.copy(status = "COMPLETED")
        coEvery { repository.trips() } returns Result.success(listOf(inProgress))
        coEvery { repository.completeTrip(inProgress) } returns ActionResult.Applied(completed)
        sessionFlow.value = Session("acc", "ref", 0L, "driver01", "DRIVER")

        val vm = createViewModel()
        advanceUntilIdle()

        vm.events.test {
            vm.completeTrip(inProgress)
            advanceUntilIdle()

            assertTrue(awaitItem() is FlowUiEvent.ShowMessage)
            assertEquals(FlowUiEvent.StopLocationTracking, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals("COMPLETED", vm.uiState.value.trips.first().status)
    }

    @Test
    fun `loadTripDetails populates route pod and issues in uiState`() = runTest {
        val route = TripRoute(
            tripId = 1L,
            tripCode = "TRP-100",
            status = "IN_PROGRESS",
            pointCount = 1,
            totalDistanceMeters = 850.0,
            startedAt = null,
            completedAt = null,
            coordinates = listOf(listOf(106.8, -6.2)),
            points = listOf(TripLocation(-6.2, 106.8, "2026-12-02T10:00:00Z"))
        )
        val pod = TripPod(
            id = 5L,
            tripId = 1L,
            driverUsername = "driver01",
            recipientName = "Siti",
            notes = null,
            hasPhoto = false,
            photoUrl = null,
            photoContentType = null,
            photoSizeBytes = null,
            latitude = -6.2,
            longitude = 106.8,
            submittedBy = "driver01",
            submittedAt = "2026-12-02T11:00:00Z"
        )
        val issue = TripIssue(
            id = 9L,
            tripId = 1L,
            tripCode = "TRP-100",
            driverUsername = "driver01",
            category = TripIssueCategory.ROUTE_BLOCKED,
            severity = TripIssueSeverity.MEDIUM,
            status = TripIssueStatus.OPEN,
            description = "Road closed due to flooding",
            latitude = -6.2,
            longitude = 106.8,
            reportedBy = "driver01",
            reportedAt = "2026-12-02T10:30:00Z",
            resolutionNote = null,
            resolvedBy = null,
            resolvedAt = null
        )

        coEvery { repository.tripRoute(1L) } returns Result.success(route)
        coEvery { repository.getPod(1L) } returns Result.success(pod)
        coEvery { repository.tripIssues(1L) } returns Result.success(listOf(issue))

        val vm = createViewModel()
        vm.loadTripDetails(1L)
        advanceUntilIdle()

        assertEquals(route, vm.uiState.value.tripRoutes[1L])
        assertEquals(pod, vm.uiState.value.tripPods[1L])
        assertEquals(listOf(issue), vm.uiState.value.tripIssues[1L])
    }

    @Test
    fun `submitPod and reportIssue update uiState and emit completion events`() = runTest {
        val pod = TripPod(
            id = 11L,
            tripId = 1L,
            driverUsername = "driver01",
            recipientName = "Andi",
            notes = "OK",
            hasPhoto = true,
            photoUrl = "/api/trips/1/pod/photo",
            photoContentType = "image/jpeg",
            photoSizeBytes = 1024L,
            latitude = -6.2,
            longitude = 106.8,
            submittedBy = "driver01",
            submittedAt = "2026-12-02T12:00:00Z"
        )
        val issue = TripIssue(
            id = 12L,
            tripId = 1L,
            tripCode = "TRP-100",
            driverUsername = "driver01",
            category = TripIssueCategory.VEHICLE_BREAKDOWN,
            severity = TripIssueSeverity.CRITICAL,
            status = TripIssueStatus.OPEN,
            description = "Flat tire on toll exit",
            latitude = -6.2,
            longitude = 106.8,
            reportedBy = "driver01",
            reportedAt = "2026-12-02T12:05:00Z",
            resolutionNote = null,
            resolvedBy = null,
            resolvedAt = null
        )

        coEvery { repository.submitPod(1L, "Andi", "OK", -6.2, 106.8, any(), "pod.jpg") } returns Result.success(pod)
        coEvery {
            repository.reportIssue(
                1L,
                TripIssueCategory.VEHICLE_BREAKDOWN,
                TripIssueSeverity.CRITICAL,
                "Flat tire on toll exit",
                -6.2,
                106.8
            )
        } returns Result.success(issue)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.events.test {
            vm.submitPod(1L, "Andi", "OK", -6.2, 106.8, byteArrayOf(1, 2, 3), "pod.jpg")
            advanceUntilIdle()
            assertTrue(awaitItem() is FlowUiEvent.ShowMessage)
            assertEquals(FlowUiEvent.PodSubmitted(1L), awaitItem())

            vm.reportIssue(
                1L,
                TripIssueCategory.VEHICLE_BREAKDOWN,
                TripIssueSeverity.CRITICAL,
                "Flat tire on toll exit",
                -6.2,
                106.8
            )
            advanceUntilIdle()
            assertTrue(awaitItem() is FlowUiEvent.ShowMessage)
            assertEquals(FlowUiEvent.IssueReported(1L), awaitItem())

            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(pod, vm.uiState.value.tripPods[1L])
        assertEquals(listOf(issue), vm.uiState.value.tripIssues[1L])
    }

    @Test
    fun `logout stops tracking and clears uiState while keeping sessionLoaded true`() = runTest {
        coEvery { repository.trips() } returns Result.success(listOf(assignedTrip))
        sessionFlow.value = Session("acc", "ref", 0L, "driver01", "DRIVER")

        val vm = createViewModel()
        advanceUntilIdle()

        vm.events.test {
            vm.logout()
            advanceUntilIdle()
            assertEquals(FlowUiEvent.StopLocationTracking, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 1) { repository.logout() }
        assertEquals(FlowUiState(sessionLoaded = true), vm.uiState.value)
    }
}
