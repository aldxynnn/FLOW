package com.aldxynnn.flow.core.location

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class TrackingState(
    val isTracking: Boolean = false,
    val activeTripId: Long? = null,
    val activeTripCode: String? = null,
    val lastFixEpochMs: Long? = null,
    val lastError: String? = null
)

@Singleton
class LocationTrackingStateHolder @Inject constructor() {
    private val _state = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    fun setTrackingStarted(tripId: Long, tripCode: String?) {
        _state.value = TrackingState(
            isTracking = true,
            activeTripId = tripId,
            activeTripCode = tripCode,
            lastFixEpochMs = _state.value.lastFixEpochMs,
            lastError = null
        )
    }

    fun recordFix(tripId: Long) {
        val current = _state.value
        _state.value = current.copy(
            isTracking = true,
            activeTripId = tripId,
            lastFixEpochMs = System.currentTimeMillis(),
            lastError = null
        )
    }

    fun setStopped(error: String? = null) {
        _state.value = TrackingState(
            isTracking = false,
            activeTripId = null,
            activeTripCode = null,
            lastFixEpochMs = _state.value.lastFixEpochMs,
            lastError = error
        )
    }
}
