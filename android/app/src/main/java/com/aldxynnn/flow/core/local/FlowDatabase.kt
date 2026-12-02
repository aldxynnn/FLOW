package com.aldxynnn.flow.core.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class FlowTypeConverters {
    @TypeConverter
    fun fromActionType(value: OfflineActionType): String = value.name

    @TypeConverter
    fun toActionType(raw: String): OfflineActionType = OfflineActionType.valueOf(raw)
}

@Database(
    entities = [OfflineActionEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(FlowTypeConverters::class)
abstract class FlowDatabase : RoomDatabase() {
    abstract fun offlineActionDao(): OfflineActionDao
}
