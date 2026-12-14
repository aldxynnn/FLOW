package com.aldxynnn.flow.core.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineActionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: OfflineActionEntity): Long

    @Query("SELECT * FROM offline_actions ORDER BY id ASC")
    suspend fun getAllOrdered(): List<OfflineActionEntity>

    @Query("SELECT COUNT(*) FROM offline_actions")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM offline_actions WHERE trip_id = :tripId")
    fun observeCountForTrip(tripId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM offline_actions WHERE trip_id = :tripId")
    suspend fun countForTrip(tripId: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM offline_actions WHERE type = :type AND trip_id = :tripId)")
    suspend fun existsByTypeAndTrip(type: OfflineActionType, tripId: Long): Boolean

    @Query("DELETE FROM offline_actions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE offline_actions SET attempts = attempts + 1, last_error = :error WHERE id = :id")
    suspend fun incrementAttempts(id: Long, error: String?)

    @Query("SELECT COUNT(*) FROM offline_actions WHERE type = 'LOCATION'")
    suspend fun countLocations(): Int

    @Query(
        "DELETE FROM offline_actions WHERE id IN " +
            "(SELECT id FROM offline_actions WHERE type = 'LOCATION' ORDER BY id ASC LIMIT :excess)"
    )
    suspend fun pruneOldestLocations(excess: Int)

    @Query("DELETE FROM offline_actions")
    suspend fun clearAll()
}
