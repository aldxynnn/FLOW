package com.aldxynnn.flow.core.local

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

interface OfflineQueueStore {
    val pendingCount: Flow<Int>
    fun observePendingCountForTrip(tripId: Long): Flow<Int>
    suspend fun hasPendingForTrip(tripId: Long): Boolean
    suspend fun enqueueStart(tripId: Long)
    suspend fun enqueueComplete(tripId: Long)
    suspend fun enqueueLocation(
        tripId: Long,
        latitude: Double,
        longitude: Double,
        recordedAtIso: String = Instant.now().toString(),
        idempotencyKey: String = "loc-$tripId-${UUID.randomUUID()}",
        speedKmh: Double? = null,
        harshBrakingCount: Int = 0,
        rapidAccelerationCount: Int = 0,
        overspeedCount: Int = 0
    )
    suspend fun getAllOrdered(): List<OfflineActionEntity>
    suspend fun deleteById(id: Long)
    suspend fun markFailedAttempt(id: Long, error: String?)
    suspend fun clear()
}

@Singleton
class RoomOfflineQueueStore @Inject constructor(
    private val db: FlowDatabase,
    private val dao: OfflineActionDao
) : OfflineQueueStore {

    override val pendingCount: Flow<Int> = dao.observeCount()

    override fun observePendingCountForTrip(tripId: Long): Flow<Int> =
        dao.observeCountForTrip(tripId)

    override suspend fun hasPendingForTrip(tripId: Long): Boolean =
        dao.countForTrip(tripId) > 0

    override suspend fun enqueueStart(tripId: Long) {
        db.withTransaction {
            // Preserve the earliest START row so repeated taps never push START behind queued LOCATION pings.
            if (!dao.existsByTypeAndTrip(OfflineActionType.START, tripId)) {
                dao.insert(
                    OfflineActionEntity(
                        type = OfflineActionType.START,
                        tripId = tripId
                    )
                )
            }
        }
    }

    override suspend fun enqueueComplete(tripId: Long) {
        db.withTransaction {
            if (!dao.existsByTypeAndTrip(OfflineActionType.COMPLETE, tripId)) {
                dao.insert(
                    OfflineActionEntity(
                        type = OfflineActionType.COMPLETE,
                        tripId = tripId
                    )
                )
            }
        }
    }

    override suspend fun enqueueLocation(
        tripId: Long,
        latitude: Double,
        longitude: Double,
        recordedAtIso: String,
        idempotencyKey: String,
        speedKmh: Double?,
        harshBrakingCount: Int,
        rapidAccelerationCount: Int,
        overspeedCount: Int
    ) {
        db.withTransaction {
            dao.insert(
                OfflineActionEntity(
                    type = OfflineActionType.LOCATION,
                    tripId = tripId,
                    latitude = latitude,
                    longitude = longitude,
                    recordedAtIso = recordedAtIso,
                    idempotencyKey = idempotencyKey,
                    speedKmh = speedKmh,
                    harshBrakingCount = harshBrakingCount,
                    rapidAccelerationCount = rapidAccelerationCount,
                    overspeedCount = overspeedCount
                )
            )
            val totalLocations = dao.countLocations()
            if (totalLocations > MAX_LOCATION_POINTS) {
                dao.pruneOldestLocations(totalLocations - MAX_LOCATION_POINTS)
            }
        }
    }

    override suspend fun getAllOrdered(): List<OfflineActionEntity> = dao.getAllOrdered()

    override suspend fun deleteById(id: Long) = dao.deleteById(id)

    override suspend fun markFailedAttempt(id: Long, error: String?) =
        dao.incrementAttempts(id, error?.take(200))

    override suspend fun clear() = dao.clearAll()

    companion object {
        const val MAX_LOCATION_POINTS = 500
    }
}
