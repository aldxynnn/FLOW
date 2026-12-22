package com.aldxynnn.flow.core.data

import com.aldxynnn.flow.core.di.IoDispatcher
import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.aldxynnn.flow.core.network.ApiError
import com.aldxynnn.flow.core.network.ApiService
import com.aldxynnn.flow.core.network.AssignTripRequest
import com.aldxynnn.flow.core.network.CreateTripRequest
import com.aldxynnn.flow.core.network.CreateUserRequest
import com.aldxynnn.flow.core.network.LocationRequest
import com.aldxynnn.flow.core.network.LoginRequest
import com.aldxynnn.flow.core.network.LoginResponse
import com.aldxynnn.flow.core.network.LogoutRequest
import com.aldxynnn.flow.core.network.ReportTripIssueRequest
import com.aldxynnn.flow.core.network.SetUserEnabledRequest
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.network.TripIssue
import com.aldxynnn.flow.core.network.TripIssueCategory
import com.aldxynnn.flow.core.network.TripIssueSeverity
import com.aldxynnn.flow.core.network.TripLocation
import com.aldxynnn.flow.core.network.TripPod
import com.aldxynnn.flow.core.network.TripRoute
import com.aldxynnn.flow.core.network.VehicleRequest
import com.aldxynnn.flow.core.session.SessionStore
import com.aldxynnn.flow.core.work.OfflineSyncScheduler
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TripRepository @Inject constructor(
    private val api: ApiService,
    private val session: SessionStore,
    private val offlineQueue: OfflineQueueStore,
    private val syncScheduler: OfflineSyncScheduler,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    private val _locationUpdates = MutableSharedFlow<LocalLocationUpdate>(extraBufferCapacity = 64)
    val locationUpdates: SharedFlow<LocalLocationUpdate> = _locationUpdates.asSharedFlow()

    val pendingOfflineCount: Flow<Int> = offlineQueue.pendingCount

    suspend fun login(username: String, password: String): LoginResponse =
        withContext(ioDispatcher) {
            try {
                val previousUsername = session.lastAuthenticatedUsername()
                val response = api.login(LoginRequest(username.trim(), password))
                if (previousUsername != null && !previousUsername.equals(response.username, ignoreCase = true)) {
                    // Prevent User B from replaying User A's offline queue or reading User A's cached trips.
                    syncScheduler.cancel()
                    offlineQueue.clear()
                    session.clearCachedTrips()
                }
                response
            } catch (error: HttpException) {
                throw httpMessage(error)
            } catch (error: java.net.UnknownHostException) {
                throw IllegalStateException("No internet connection. Check your mobile data or Wi-Fi and try again.", error)
            } catch (error: java.net.SocketTimeoutException) {
                throw IllegalStateException("Server took too long to respond. Please try again in a moment.", error)
            } catch (error: IOException) {
                throw IllegalStateException("Unable to reach the server right now. Check your connection and try again.", error)
            }
        }

    suspend fun logout() = withContext(ioDispatcher) {
        val refreshToken = session.currentRefreshToken()
        runCatching {
            api.logout(LogoutRequest(refreshToken = refreshToken))
        }
        syncScheduler.cancel()
        offlineQueue.clear()
        session.clear()
    }

    fun enqueuePendingSync() {
        syncScheduler.enqueue()
    }

    suspend fun trips(): Result<List<Trip>> = withContext(ioDispatcher) {
        runCatching {
            api.trips().also { session.saveTrips(it) }
        }.recoverCatching { error ->
            when {
                error is IOException -> session.cachedTrips()
                error is HttpException && error.code() == 401 -> {
                    session.clearAuthentication()
                    throw error
                }
                else -> throw error
            }
        }
    }

    suspend fun startTrip(trip: Trip): ActionResult =
        performStatusAction(
            tripId = trip.id,
            apiCall = { api.startTrip(trip.id) },
            enqueueOffline = { offlineQueue.enqueueStart(trip.id) },
            localStatus = "IN_PROGRESS"
        )

    suspend fun completeTrip(trip: Trip): ActionResult =
        performStatusAction(
            tripId = trip.id,
            apiCall = { api.completeTrip(trip.id) },
            enqueueOffline = { offlineQueue.enqueueComplete(trip.id) },
            localStatus = "COMPLETED"
        )

    suspend fun createTrip(request: CreateTripRequest) = withContext(ioDispatcher) {
        runCatching { api.createTrip(request) }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun assignTrip(id: Long, driverUsername: String) = withContext(ioDispatcher) {
        runCatching {
            api.assignTrip(id, AssignTripRequest(driverUsername))
        }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun dashboardSummary() = withContext(ioDispatcher) {
        runCatching { api.dashboardSummary() }
    }

    suspend fun drivers() = withContext(ioDispatcher) {
        runCatching { api.drivers() }
    }

    suspend fun vehicles() = withContext(ioDispatcher) {
        runCatching { api.vehicles() }
    }

    suspend fun createVehicle(request: VehicleRequest) = withContext(ioDispatcher) {
        runCatching { api.createVehicle(request) }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun users() = withContext(ioDispatcher) {
        runCatching { api.users() }
    }

    suspend fun createUser(request: CreateUserRequest) = withContext(ioDispatcher) {
        runCatching { api.createUser(request) }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun setUserEnabled(id: Long, enabled: Boolean) = withContext(ioDispatcher) {
        runCatching {
            api.setUserEnabled(id, SetUserEnabledRequest(enabled))
        }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun tripLocations(id: Long): Result<List<TripLocation>> = withContext(ioDispatcher) {
        runCatching { api.tripLocations(id) }
    }

    suspend fun tripRoute(id: Long): Result<TripRoute> = withContext(ioDispatcher) {
        runCatching { api.tripRoute(id) }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun getPod(id: Long): Result<TripPod?> = withContext(ioDispatcher) {
        runCatching<TripPod?> {
            api.getPod(id)
        }.recoverCatching { error ->
            if (error is HttpException && error.code() == 404) {
                null
            } else if (error is HttpException) {
                throw httpMessage(error)
            } else {
                throw error
            }
        }
    }

    suspend fun submitPod(
        tripId: Long,
        recipientName: String,
        notes: String?,
        latitude: Double?,
        longitude: Double?,
        photoBytes: ByteArray?,
        photoFileName: String?
    ): Result<TripPod> = withContext(ioDispatcher) {
        runCatching {
            val cleanRecipient = recipientName.trim()
            require(cleanRecipient.isNotEmpty() && cleanRecipient.length <= 120) {
                "Recipient name is required (max 120 characters)."
            }

            val recipientPart = MultipartBody.Part.createFormData("recipientName", cleanRecipient)
            val notesPart = notes?.trim()?.takeIf { it.isNotEmpty() }?.let {
                MultipartBody.Part.createFormData("notes", it)
            }

            val hasCoords = latitude != null && longitude != null &&
                latitude.isFinite() && longitude.isFinite()
            val latPart = if (hasCoords) {
                MultipartBody.Part.createFormData("latitude", latitude.toString())
            } else {
                null
            }
            val lonPart = if (hasCoords) {
                MultipartBody.Part.createFormData("longitude", longitude.toString())
            } else {
                null
            }

            val photoPart = if (photoBytes != null && photoBytes.isNotEmpty()) {
                val fileName = photoFileName ?: "pod-$tripId.jpg"
                MultipartBody.Part.createFormData(
                    "photo",
                    fileName,
                    photoBytes.toRequestBody("image/jpeg".toMediaType())
                )
            } else {
                null
            }

            api.submitPod(
                id = tripId,
                recipientName = recipientPart,
                notes = notesPart,
                latitude = latPart,
                longitude = lonPart,
                photo = photoPart
            )
        }.recoverCatching { error ->
            if (error is HttpException) throw httpMessage(error) else throw error
        }
    }

    suspend fun tripIssues(id: Long): Result<List<TripIssue>> = withContext(ioDispatcher) {
        runCatching { api.tripIssues(id) }.recoverCatching {
            if (it is HttpException) throw httpMessage(it) else throw it
        }
    }

    suspend fun reportIssue(
        tripId: Long,
        category: TripIssueCategory,
        severity: TripIssueSeverity,
        description: String,
        latitude: Double?,
        longitude: Double?
    ): Result<TripIssue> = withContext(ioDispatcher) {
        runCatching {
            val cleanDesc = description.trim()
            require(cleanDesc.isNotEmpty() && cleanDesc.length <= 1000) {
                "Issue description is required (max 1000 characters)."
            }
            val hasCoords = latitude != null && longitude != null &&
                latitude.isFinite() && longitude.isFinite()
            api.reportIssue(
                id = tripId,
                request = ReportTripIssueRequest(
                    category = category,
                    severity = severity,
                    description = cleanDesc,
                    latitude = if (hasCoords) latitude else null,
                    longitude = if (hasCoords) longitude else null
                )
            )
        }.recoverCatching { error ->
            if (error is HttpException) throw httpMessage(error) else throw error
        }
    }

    suspend fun updateLocation(
        id: Long,
        latitude: Double,
        longitude: Double,
        speedKmh: Double? = null,
        harshBrakingCount: Int = 0,
        rapidAccelerationCount: Int = 0,
        overspeedCount: Int = 0
    ): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            require(latitude.isFinite() && latitude in -90.0..90.0) {
                "Latitude out of valid range."
            }
            require(longitude.isFinite() && longitude in -180.0..180.0) {
                "Longitude out of valid range."
            }

            val recordedAtIso = Instant.now().toString()
            val idempotencyKey = "loc-$id-${UUID.randomUUID()}"

            // Preserve strict per-trip FIFO: if earlier actions (e.g., START or LOCATION) are queued,
            // append to Room rather than letting a live call jump ahead of pending queue items.
            if (offlineQueue.hasPendingForTrip(id)) {
                enqueueAndApplyLocalLocation(
                    id = id,
                    latitude = latitude,
                    longitude = longitude,
                    recordedAtIso = recordedAtIso,
                    idempotencyKey = idempotencyKey,
                    speedKmh = speedKmh,
                    harshBrakingCount = harshBrakingCount,
                    rapidAccelerationCount = rapidAccelerationCount,
                    overspeedCount = overspeedCount
                )
                return@runCatching
            }

            val request = LocationRequest(
                latitude = latitude,
                longitude = longitude,
                recordedAt = recordedAtIso,
                speedKmh = speedKmh,
                harshBrakingCount = harshBrakingCount.takeIf { it > 0 },
                rapidAccelerationCount = rapidAccelerationCount.takeIf { it > 0 },
                overspeedCount = overspeedCount.takeIf { it > 0 }
            )

            try {
                val updated = api.updateLocation(id, request, idempotencyKey)
                session.updateCachedTrip(updated)
                _locationUpdates.tryEmit(LocalLocationUpdate(id, latitude, longitude, recordedAtIso))
            } catch (_: IOException) {
                enqueueAndApplyLocalLocation(
                    id = id,
                    latitude = latitude,
                    longitude = longitude,
                    recordedAtIso = recordedAtIso,
                    idempotencyKey = idempotencyKey,
                    speedKmh = speedKmh,
                    harshBrakingCount = harshBrakingCount,
                    rapidAccelerationCount = rapidAccelerationCount,
                    overspeedCount = overspeedCount
                )
            } catch (error: HttpException) {
                when {
                    error.code() in 500..599 || error.code() == 429 -> {
                        enqueueAndApplyLocalLocation(
                            id = id,
                            latitude = latitude,
                            longitude = longitude,
                            recordedAtIso = recordedAtIso,
                            idempotencyKey = idempotencyKey,
                            speedKmh = speedKmh,
                            harshBrakingCount = harshBrakingCount,
                            rapidAccelerationCount = rapidAccelerationCount,
                            overspeedCount = overspeedCount
                        )
                    }

                    error.code() == 401 -> {
                        session.clearAuthentication()
                        throw httpMessage(error)
                    }

                    else -> throw httpMessage(error)
                }
            }
        }
    }

    private suspend fun enqueueAndApplyLocalLocation(
        id: Long,
        latitude: Double,
        longitude: Double,
        recordedAtIso: String,
        idempotencyKey: String,
        speedKmh: Double?,
        harshBrakingCount: Int,
        rapidAccelerationCount: Int,
        overspeedCount: Int
    ) {
        offlineQueue.enqueueLocation(
            tripId = id,
            latitude = latitude,
            longitude = longitude,
            recordedAtIso = recordedAtIso,
            idempotencyKey = idempotencyKey,
            speedKmh = speedKmh,
            harshBrakingCount = harshBrakingCount,
            rapidAccelerationCount = rapidAccelerationCount,
            overspeedCount = overspeedCount
        )
        syncScheduler.enqueue()
        applyLocalLocation(id, latitude, longitude, recordedAtIso)
    }

    private suspend fun applyLocalLocation(
        id: Long,
        latitude: Double,
        longitude: Double,
        recordedAtIso: String
    ) {
        session.cachedTrips()
            .firstOrNull { it.id == id }
            ?.let { cached ->
                session.updateCachedTrip(
                    cached.copy(
                        latitude = latitude,
                        longitude = longitude,
                        lastLocationAt = recordedAtIso
                    )
                )
            }
        _locationUpdates.tryEmit(LocalLocationUpdate(id, latitude, longitude, recordedAtIso))
    }

    private fun httpMessage(error: HttpException): Exception {
        val raw = error.response()?.errorBody()?.string()?.trim().orEmpty()
        val parsedMessage = runCatching {
            Gson().fromJson(raw, ApiError::class.java)?.message
        }.getOrNull()?.takeIf { it.isNotBlank() }

        val message = parsedMessage
            ?: raw.takeIf { it.isNotBlank() }
            ?: "Server rejected request (${error.code()})"

        return IllegalStateException(message)
    }

    private suspend fun performStatusAction(
        tripId: Long,
        apiCall: suspend () -> Trip,
        enqueueOffline: suspend () -> Unit,
        localStatus: String
    ): ActionResult = withContext(ioDispatcher) {
        if (offlineQueue.hasPendingForTrip(tripId)) {
            return@withContext enqueueLocalStatus(tripId, enqueueOffline, localStatus)
        }

        try {
            val updated = apiCall()
            session.updateCachedTrip(updated)
            ActionResult.Applied(updated)
        } catch (_: IOException) {
            enqueueLocalStatus(tripId, enqueueOffline, localStatus)
        } catch (error: HttpException) {
            when {
                error.code() in 500..599 || error.code() == 429 -> {
                    enqueueLocalStatus(tripId, enqueueOffline, localStatus)
                }

                error.code() == 401 -> {
                    session.clearAuthentication()
                    ActionResult.Failed(
                        code = error.code(),
                        message = httpMessage(error).message
                    )
                }

                else -> ActionResult.Failed(
                    code = error.code(),
                    message = httpMessage(error).message
                )
            }
        } catch (error: Exception) {
            ActionResult.Failed(
                code = null,
                message = error.message
            )
        }
    }

    private suspend fun enqueueLocalStatus(
        tripId: Long,
        enqueueOffline: suspend () -> Unit,
        localStatus: String
    ): ActionResult.Queued {
        enqueueOffline()
        syncScheduler.enqueue()
        val cached = session.cachedTrips().firstOrNull { it.id == tripId }
        return if (cached != null) {
            val local = cached.copy(status = localStatus)
            session.updateCachedTrip(local)
            ActionResult.Queued(local)
        } else {
            ActionResult.Queued(null)
        }
    }
}

data class LocalLocationUpdate(
    val tripId: Long,
    val latitude: Double,
    val longitude: Double,
    val recordedAtIso: String = Instant.now().toString()
)

sealed interface ActionResult {
    data class Applied(val trip: Trip) : ActionResult
    data class Queued(val trip: Trip?) : ActionResult
    data class Failed(val code: Int?, val message: String?) : ActionResult
}
