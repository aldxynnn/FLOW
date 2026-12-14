package com.aldxynnn.flow.core.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class OfflineActionType {
    START,
    LOCATION,
    COMPLETE
}

@Entity(
    tableName = "offline_actions",
    indices = [
        Index(value = ["trip_id", "id"]),
        Index(value = ["type", "id"])
    ]
)
data class OfflineActionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    @ColumnInfo(name = "type")
    val type: OfflineActionType,

    @ColumnInfo(name = "trip_id")
    val tripId: Long,

    @ColumnInfo(name = "latitude")
    val latitude: Double? = null,

    @ColumnInfo(name = "longitude")
    val longitude: Double? = null,

    @ColumnInfo(name = "recorded_at_iso")
    val recordedAtIso: String? = null,

    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "attempts")
    val attempts: Int = 0,

    @ColumnInfo(name = "last_error")
    val lastError: String? = null,

    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String? = null,

    @ColumnInfo(name = "speed_kmh")
    val speedKmh: Double? = null,

    @ColumnInfo(name = "harsh_braking_count", defaultValue = "0")
    val harshBrakingCount: Int = 0,

    @ColumnInfo(name = "rapid_acceleration_count", defaultValue = "0")
    val rapidAccelerationCount: Int = 0,

    @ColumnInfo(name = "overspeed_count", defaultValue = "0")
    val overspeedCount: Int = 0
)
