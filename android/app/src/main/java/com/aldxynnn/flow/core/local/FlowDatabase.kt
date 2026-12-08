package com.aldxynnn.flow.core.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class FlowTypeConverters {
    @TypeConverter
    fun fromActionType(value: OfflineActionType): String = value.name

    @TypeConverter
    fun toActionType(raw: String): OfflineActionType = OfflineActionType.valueOf(raw)
}

@Database(
    entities = [OfflineActionEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(FlowTypeConverters::class)
abstract class FlowDatabase : RoomDatabase() {
    abstract fun offlineActionDao(): OfflineActionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE offline_actions ADD COLUMN idempotency_key TEXT")
                db.execSQL("ALTER TABLE offline_actions ADD COLUMN speed_kmh REAL")
                db.execSQL("ALTER TABLE offline_actions ADD COLUMN harsh_braking_count INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE offline_actions ADD COLUMN rapid_acceleration_count INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE offline_actions ADD COLUMN overspeed_count INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
