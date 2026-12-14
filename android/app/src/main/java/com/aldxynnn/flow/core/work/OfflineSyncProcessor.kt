package com.aldxynnn.flow.core.work

import com.aldxynnn.flow.core.local.OfflineActionType
import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.aldxynnn.flow.core.network.ApiService
import com.aldxynnn.flow.core.network.LocationRequest
import com.aldxynnn.flow.core.session.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncOutcome {
    SUCCESS,
    RETRY,
    SESSION_EXPIRED
}

@Singleton
class OfflineSyncProcessor @Inject constructor(
    private val api: ApiService,
    private val sessionStore: SessionStore,
    private val offlineQueue: OfflineQueueStore
) {
    private val syncMutex = Mutex()

    suspend fun processQueue(): SyncOutcome = syncMutex.withLock {
        val actions = offlineQueue.getAllOrdered()
        if (actions.isEmpty()) return@withLock SyncOutcome.SUCCESS

        val blockedTripIds = mutableSetOf<Long>()
        var hasRetryableFailure = false

        for (action in actions) {
            if (action.tripId in blockedTripIds) {
                hasRetryableFailure = true
                continue
            }

            if (action.attempts >= MAX_RETRY_ATTEMPTS) {
                offlineQueue.deleteById(action.id)
                continue
            }

            try {
                when (action.type) {
                    OfflineActionType.START -> {
                        val updated = api.startTrip(action.tripId)
                        sessionStore.updateCachedTrip(updated)
                        offlineQueue.deleteById(action.id)
                    }

                    OfflineActionType.COMPLETE -> {
                        val updated = api.completeTrip(action.tripId)
                        sessionStore.updateCachedTrip(updated)
                        offlineQueue.deleteById(action.id)
                    }

                    OfflineActionType.LOCATION -> {
                        val lat = action.latitude
                        val lon = action.longitude
                        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) {
                            offlineQueue.deleteById(action.id)
                            continue
                        }
                        val payload = LocationRequest(
                            latitude = lat,
                            longitude = lon,
                            recordedAt = action.recordedAtIso,
                            speedKmh = action.speedKmh,
                            harshBrakingCount = action.harshBrakingCount.takeIf { it > 0 },
                            rapidAccelerationCount = action.rapidAccelerationCount.takeIf { it > 0 },
                            overspeedCount = action.overspeedCount.takeIf { it > 0 }
                        )
                        val updated = if (action.idempotencyKey != null) {
                            api.updateLocation(action.tripId, payload, action.idempotencyKey)
                        } else {
                            api.updateLocation(action.tripId, payload)
                        }
                        sessionStore.updateCachedTrip(updated)
                        offlineQueue.deleteById(action.id)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                blockedTripIds += action.tripId
                offlineQueue.markFailedAttempt(action.id, error.message)
                hasRetryableFailure = true
            } catch (error: HttpException) {
                when (SyncPolicy.forHttpStatus(error.code())) {
                    SyncPolicy.Decision.CLEAR_SESSION_AND_RETAIN -> {
                        sessionStore.clearAuthentication()
                        return@withLock SyncOutcome.SESSION_EXPIRED
                    }

                    SyncPolicy.Decision.RETRY -> {
                        blockedTripIds += action.tripId
                        offlineQueue.markFailedAttempt(action.id, "HTTP ${error.code()}")
                        hasRetryableFailure = true
                    }

                    SyncPolicy.Decision.DROP -> {
                        offlineQueue.deleteById(action.id)
                    }
                }
            } catch (error: Exception) {
                // Unexpected parse/client runtime errors: count attempt and block trip rather than crashing worker.
                blockedTripIds += action.tripId
                offlineQueue.markFailedAttempt(action.id, error.message ?: error::class.java.simpleName)
                hasRetryableFailure = true
            }
        }

        if (hasRetryableFailure) SyncOutcome.RETRY else SyncOutcome.SUCCESS
    }

    companion object {
        const val MAX_RETRY_ATTEMPTS = 10
    }
}
