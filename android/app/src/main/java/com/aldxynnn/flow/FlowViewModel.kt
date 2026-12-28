package com.aldxynnn.flow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aldxynnn.flow.core.data.ActionResult
import com.aldxynnn.flow.core.data.TripRepository
import com.aldxynnn.flow.core.location.DrivingSafetyMonitor
import com.aldxynnn.flow.core.location.DrivingSafetyState
import com.aldxynnn.flow.core.location.LocationTrackingStateHolder
import com.aldxynnn.flow.core.location.TrackingState
import com.aldxynnn.flow.core.media.PodImageCompressor
import com.aldxynnn.flow.core.network.CreateTripRequest
import com.aldxynnn.flow.core.network.CreateUserRequest
import com.aldxynnn.flow.core.network.DashboardSummary
import com.aldxynnn.flow.core.network.DriverSummary
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.core.network.TripRoute
import com.aldxynnn.flow.core.network.UserSummary
import com.aldxynnn.flow.core.network.Vehicle
import com.aldxynnn.flow.core.network.VehicleRequest
import com.aldxynnn.flow.core.session.Session
import com.aldxynnn.flow.core.session.SessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FlowUiState(
    val sessionLoaded: Boolean = false,
    val session: Session? = null,
    val trips: List<Trip> = emptyList(),
    val summary: DashboardSummary? = null,
    val drivers: List<DriverSummary> = emptyList(),
    val vehicles: List<Vehicle> = emptyList(),
    val users: List<UserSummary> = emptyList(),
    val tripLocations: Map<Long, List<TripLocation>> = emptyMap(),
    val tripRoutes: Map<Long, TripRoute> = emptyMap(),
    val tripPods: Map<Long, TripPod?> = emptyMap(),
    val tripIssues: Map<Long, List<TripIssue>> = emptyMap(),
    val pendingOfflineCount: Int = 0,
    val trackingState: TrackingState = TrackingState(),
    val safetyState: DrivingSafetyState = DrivingSafetyState(),
    val authLoading: Boolean = false,
    val refreshing: Boolean = false,
    val actionLoading: Boolean = false,
    val loginError: String? = null,
    val podSubmitting: Boolean = false,
    val issueSubmitting: Boolean = false
) {
    val loading: Boolean
        get() = authLoading || refreshing || actionLoading
}

sealed interface FlowUiEvent {
    data class ShowMessage(val text: String, val isError: Boolean = false) : FlowUiEvent
    data class StartLocationTracking(val tripId: Long, val tripCode: String) : FlowUiEvent
    data object StopLocationTracking : FlowUiEvent
    data class PodSubmitted(val tripId: Long) : FlowUiEvent
    data class IssueReported(val tripId: Long) : FlowUiEvent
}

@HiltViewModel
class FlowViewModel @Inject constructor(
    private val repository: TripRepository,
    private val sessionStore: SessionStore,
    private val trackingStateHolder: LocationTrackingStateHolder,
    private val drivingSafetyMonitor: DrivingSafetyMonitor,
    val podImageCompressor: PodImageCompressor
) : ViewModel() {

    private val _uiState = MutableStateFlow(FlowUiState())
    val uiState: StateFlow<FlowUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<FlowUiEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<FlowUiEvent> = _events.asSharedFlow()

    init {
        repository.locationUpdates
            .onEach { update ->
                val point = TripLocation(
                    latitude = update.latitude,
                    longitude = update.longitude,
                    recordedAt = update.recordedAtIso
                )

                _uiState.update { state ->
                    val currentPoints = state.tripLocations[update.tripId].orEmpty()
                    val nextPoints = (currentPoints + point).takeLast(MAX_LIVE_POINTS)
                    val updatedTrips = state.trips.map { trip ->
                        if (trip.id == update.tripId) {
                            trip.copy(
                                latitude = update.latitude,
                                longitude = update.longitude,
                                lastLocationAt = point.recordedAt
                            )
                        } else {
                            trip
                        }
                    }
                    state.copy(
                        tripLocations = state.tripLocations + (update.tripId to nextPoints),
                        trips = updatedTrips
                    )
                }
            }
            .launchIn(viewModelScope)

        repository.pendingOfflineCount
            .onEach { count ->
                _uiState.update { it.copy(pendingOfflineCount = count) }
            }
            .launchIn(viewModelScope)

        trackingStateHolder.state
            .onEach { tracking ->
                _uiState.update { it.copy(trackingState = tracking) }
            }
            .launchIn(viewModelScope)

        drivingSafetyMonitor.state
            .onEach { safety ->
                _uiState.update { it.copy(safetyState = safety) }
            }
            .launchIn(viewModelScope)

        sessionStore.session
            .onEach { current ->
                val previous = _uiState.value.session
                val hadSession = previous != null
                val identityChanged = current != null &&
                    (previous == null || previous.username != current.username || previous.role != current.role)

                _uiState.update { it.copy(sessionLoaded = true, session = current) }

                if (identityChanged) {
                    refreshAll()
                } else if (current == null && hadSession) {
                    _events.tryEmit(FlowUiEvent.StopLocationTracking)
                }
            }
            .launchIn(viewModelScope)
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(loginError = "Username and password are required.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(loginError = null, authLoading = true) }
            try {
                val response = repository.login(username, password)
                sessionStore.saveLogin(response)
                repository.enqueuePendingSync()
            } catch (error: Exception) {
                val msg = when (error) {
                    is kotlinx.coroutines.CancellationException -> throw error
                    is java.io.IOException -> "Couldn’t connect to Flow. Check your connection and try again."
                    is IllegalStateException -> error.message ?: "Couldn’t sign in. Please try again."
                    else -> "Couldn’t sign in. Please try again."
                }
                _uiState.update { it.copy(loginError = msg) }
            } finally {
                _uiState.update { it.copy(authLoading = false) }
            }
        }
    }

    fun dismissLoginError() {
        _uiState.update { it.copy(loginError = null) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(refreshing = true) }
            try {
                val session = _uiState.value.session
                val role = session?.role.orEmpty()
                val username = session?.username.orEmpty()

                repository.trips()
                    .onSuccess { fetchedTrips ->
                        val visibleTrips = if (role == "DRIVER") {
                            fetchedTrips.filter { it.driverUsername == username }
                        } else {
                            fetchedTrips
                        }
                        _uiState.update { it.copy(trips = visibleTrips) }
                    }
                    .onFailure {
                        emitMessage("Couldn’t refresh trips. Check your connection and try again.", isError = true)
                    }

                if (role != "DRIVER" && role.isNotBlank()) {
                    coroutineScope {
                        val summaryDeferred = async { repository.dashboardSummary() }
                        val driversDeferred = async { repository.drivers() }
                        val vehiclesDeferred = async { repository.vehicles() }
                        val usersDeferred = if (role == "ADMIN") async { repository.users() } else null

                        var failedSections = 0
                        summaryDeferred.await()
                            .onSuccess { summary -> _uiState.update { it.copy(summary = summary) } }
                            .onFailure { failedSections++ }

                        driversDeferred.await()
                            .onSuccess { drivers -> _uiState.update { it.copy(drivers = drivers) } }
                            .onFailure { failedSections++ }

                        vehiclesDeferred.await()
                            .onSuccess { vehicles -> _uiState.update { it.copy(vehicles = vehicles) } }
                            .onFailure { failedSections++ }

                        usersDeferred?.await()
                            ?.onSuccess { users -> _uiState.update { it.copy(users = users) } }
                            ?.onFailure { failedSections++ }

                        if (failedSections > 0) {
                            emitMessage("Some details are out of date. Tap Refresh to try again.", isError = true)
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(refreshing = false) }
            }
        }
    }

    fun startTrip(trip: Trip) {
        viewModelScope.launch {
            _uiState.update { it.copy(actionLoading = true) }
            try {
                when (val result = repository.startTrip(trip)) {
                    is ActionResult.Applied -> {
                        replaceTrip(result.trip)
                        emitMessage("Trip started.")
                        _events.emit(FlowUiEvent.StartLocationTracking(trip.id, trip.code))
                    }

                    is ActionResult.Queued -> {
                        result.trip?.let(::replaceTrip)
                        emitMessage("Trip start saved. It will sync when you reconnect.")
                        _events.emit(FlowUiEvent.StartLocationTracking(trip.id, trip.code))
                    }

                    is ActionResult.Failed -> {
                        showActionFailure(result)
                    }
                }
            } finally {
                _uiState.update { it.copy(actionLoading = false) }
            }
        }
    }

    fun completeTrip(trip: Trip) {
        viewModelScope.launch {
            _uiState.update { it.copy(actionLoading = true) }
            try {
                when (val result = repository.completeTrip(trip)) {
                    is ActionResult.Applied -> {
                        replaceTrip(result.trip)
                        emitMessage("Trip completed.")
                        if (_uiState.value.trips.none { it.status == "IN_PROGRESS" && it.id != trip.id }) {
                            _events.emit(FlowUiEvent.StopLocationTracking)
                        }
                    }

                    is ActionResult.Queued -> {
                        result.trip?.let(::replaceTrip)
                        emitMessage("Trip completion saved. It will sync when you reconnect.")
                        if (_uiState.value.trips.none { it.status == "IN_PROGRESS" && it.id != trip.id }) {
                            _events.emit(FlowUiEvent.StopLocationTracking)
                        }
                    }

                    is ActionResult.Failed -> {
                        showActionFailure(result)
                    }
                }
            } finally {
                _uiState.update { it.copy(actionLoading = false) }
            }
        }
    }

    fun loadTripDetails(tripId: Long) {
        viewModelScope.launch {
            val routeDeferred = async { repository.tripRoute(tripId) }
            val podDeferred = async { repository.getPod(tripId) }
            val issuesDeferred = async { repository.tripIssues(tripId) }

            routeDeferred.await()
                .onSuccess { route ->
                    _uiState.update { state ->
                        val existing = state.tripLocations[tripId].orEmpty()
                        val merged = mergeLocations(existing, route.points)
                        state.copy(
                            tripRoutes = state.tripRoutes + (tripId to route),
                            tripLocations = state.tripLocations + (tripId to merged)
                        )
                    }
                }
                .onFailure {
                    repository.tripLocations(tripId).onSuccess { points ->
                        _uiState.update { state ->
                            val existing = state.tripLocations[tripId].orEmpty()
                            state.copy(
                                tripLocations = state.tripLocations + (tripId to mergeLocations(existing, points))
                            )
                        }
                    }
                }

            podDeferred.await().onSuccess { pod ->
                _uiState.update { state ->
                    state.copy(tripPods = state.tripPods + (tripId to pod))
                }
            }

            issuesDeferred.await().onSuccess { issues ->
                _uiState.update { state ->
                    state.copy(tripIssues = state.tripIssues + (tripId to issues))
                }
            }
        }
    }

    fun submitPod(
        tripId: Long,
        recipientName: String,
        notes: String?,
        latitude: Double?,
        longitude: Double?,
        photoBytes: ByteArray?,
        photoFileName: String?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(podSubmitting = true) }
            try {
                repository.submitPod(
                    tripId = tripId,
                    recipientName = recipientName,
                    notes = notes,
                    latitude = latitude,
                    longitude = longitude,
                    photoBytes = photoBytes,
                    photoFileName = photoFileName
                ).onSuccess { pod ->
                    _uiState.update { state ->
                        state.copy(tripPods = state.tripPods + (tripId to pod))
                    }
                    emitMessage("Proof of Delivery submitted.")
                    _events.emit(FlowUiEvent.PodSubmitted(tripId))
                }.onFailure { error ->
                    emitMessage(
                        error.message ?: "Failed to submit Proof of Delivery.",
                        isError = true
                    )
                }
            } finally {
                _uiState.update { it.copy(podSubmitting = false) }
            }
        }
    }

    fun reportIssue(
        tripId: Long,
        category: TripIssueCategory,
        severity: TripIssueSeverity,
        description: String,
        latitude: Double?,
        longitude: Double?
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(issueSubmitting = true) }
            try {
                repository.reportIssue(
                    tripId = tripId,
                    category = category,
                    severity = severity,
                    description = description,
                    latitude = latitude,
                    longitude = longitude
                ).onSuccess { issue ->
                    _uiState.update { state ->
                        val updated = listOf(issue) + state.tripIssues[tripId].orEmpty()
                        state.copy(tripIssues = state.tripIssues + (tripId to updated))
                    }
                    emitMessage("Trip issue reported.")
                    _events.emit(FlowUiEvent.IssueReported(tripId))
                }.onFailure { error ->
                    emitMessage(
                        error.message ?: "Failed to report trip issue.",
                        isError = true
                    )
                }
            } finally {
                _uiState.update { it.copy(issueSubmitting = false) }
            }
        }
    }

    fun createTrip(request: CreateTripRequest, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        _uiState.update { it.copy(actionLoading = true) }
        try {
            repository.createTrip(request)
                .onSuccess {
                    emitMessage("Trip ${it.code} created.")
                    onDone?.invoke()
                    refreshAll()
                }
                .onFailure {
                    emitMessage(it.message ?: "Failed to create trip.", isError = true)
                }
        } finally {
            _uiState.update { it.copy(actionLoading = false) }
        }
    }

    fun assignTrip(trip: Trip, driverUsername: String) = viewModelScope.launch {
        _uiState.update { it.copy(actionLoading = true) }
        try {
            repository.assignTrip(trip.id, driverUsername)
                .onSuccess { updated ->
                    replaceTrip(updated)
                    emitMessage("${trip.code} assigned to $driverUsername.")
                }
                .onFailure {
                    emitMessage(it.message ?: "Failed to assign trip.", isError = true)
                }
        } finally {
            _uiState.update { it.copy(actionLoading = false) }
        }
    }

    fun createVehicle(request: VehicleRequest, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        _uiState.update { it.copy(actionLoading = true) }
        try {
            repository.createVehicle(request)
                .onSuccess { vehicle ->
                    _uiState.update { it.copy(vehicles = it.vehicles + vehicle) }
                    emitMessage("Vehicle ${vehicle.plateNumber} added.")
                    onDone?.invoke()
                }
                .onFailure {
                    emitMessage(it.message ?: "Failed to create vehicle.", isError = true)
                }
        } finally {
            _uiState.update { it.copy(actionLoading = false) }
        }
    }

    fun createUser(request: CreateUserRequest, onDone: (() -> Unit)? = null) = viewModelScope.launch {
        _uiState.update { it.copy(actionLoading = true) }
        try {
            repository.createUser(request)
                .onSuccess { created ->
                    _uiState.update { it.copy(users = it.users + created) }
                    if (created.role == "DRIVER") {
                        repository.drivers().onSuccess { driversList ->
                            _uiState.update { it.copy(drivers = driversList) }
                        }
                    }
                    emitMessage("User ${created.username} created.")
                    onDone?.invoke()
                }
                .onFailure {
                    emitMessage(it.message ?: "Failed to create user.", isError = true)
                }
        } finally {
            _uiState.update { it.copy(actionLoading = false) }
        }
    }

    fun setUserEnabled(user: UserSummary) = viewModelScope.launch {
        repository.setUserEnabled(user.id, !user.enabled)
            .onSuccess { updated ->
                _uiState.update { state ->
                    state.copy(users = state.users.map { if (it.id == updated.id) updated else it })
                }
            }
            .onFailure {
                emitMessage(it.message ?: "Failed to update user status.", isError = true)
            }
    }

    fun logout() = viewModelScope.launch {
        _events.emit(FlowUiEvent.StopLocationTracking)
        repository.logout()
        _uiState.value = FlowUiState(sessionLoaded = true)
    }

    private fun mergeLocations(
        existing: List<TripLocation>,
        incoming: List<TripLocation>
    ): List<TripLocation> = (existing + incoming)
        .distinctBy { "${it.latitude}|${it.longitude}|${it.recordedAt}" }
        .sortedBy { it.recordedAt }
        .takeLast(MAX_LIVE_POINTS)

    private fun showActionFailure(result: ActionResult.Failed) {
        val message = result.message?.takeIf { it.isNotBlank() }
            ?: "Couldn’t update this trip. Refresh and try again."
        emitMessage(message, isError = true)
    }

    private fun replaceTrip(updated: Trip) {
        _uiState.update { state ->
            state.copy(trips = state.trips.map { if (it.id == updated.id) updated else it })
        }
    }

    private fun emitMessage(text: String, isError: Boolean = false) {
        _events.tryEmit(FlowUiEvent.ShowMessage(text, isError))
    }

    companion object {
        private const val MAX_LIVE_POINTS = 300
    }
}
