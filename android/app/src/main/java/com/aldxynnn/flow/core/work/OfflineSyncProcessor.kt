package com.aldxynnn.flow.core.work

import com.aldxynnn.flow.core.local.OfflineActionType
import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.aldxynnn.flow.core.network.ApiService
import com.aldxynnn.flow.core.network.LocationRequest
import com.aldxynnn.flow.core.session.SessionStore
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

    suspend fun processQueue(): SyncOutcome {
        val actions = offlineQueue.getAllOrdered()
        if (actions.isEmpty()) return SyncOutcome.SUCCESS

        val blockedTripIds = mutableSetOf<Long>()
        var hasRetryableFailure = false

        for (action in actions) {
            if (action.tripId in blockedTripIds) {
                hasRetryableFailure = true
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
            } catch (error: IOException) {
                blockedTripIds += action.tripId
                offlineQueue.markFailedAttempt(action.id, error.message)
                hasRetryableFailure = true
            } catch (error: HttpException) {
                when (SyncPolicy.forHttpStatus(error.code())) {
                    SyncPolicy.Decision.CLEAR_SESSION_AND_RETAIN -> {
                        sessionStore.clearAuthentication()
                        return SyncOutcome.SESSION_EXPIRED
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
            }
        }

        return if (hasRetryableFailure) SyncOutcome.RETRY else SyncOutcome.SUCCESS
    }
}
