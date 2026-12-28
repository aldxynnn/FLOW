package com.aldxynnn.flow.core.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.aldxynnn.flow.core.network.LoginResponse
import com.aldxynnn.flow.core.network.Trip
import com.aldxynnn.flow.core.session.SessionStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class SessionAndRoomQueueTest {

    @Test
    fun `RoomOfflineQueueStore preserves earliest START row ahead of queued LOCATION rows`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, FlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val store = RoomOfflineQueueStore(db, db.offlineActionDao())

        try {
            assertFalse(store.hasPendingForTrip(10L))

            store.enqueueStart(10L)
            store.enqueueLocation(10L, -6.2, 106.8, recordedAtIso = "2026-12-01T10:00:00Z")
            // Duplicate START tap while offline must NOT delete+reinsert START behind LOCATION
            store.enqueueStart(10L)
            store.enqueueComplete(10L)

            assertTrue(store.hasPendingForTrip(10L))
            val ordered = store.getAllOrdered()
            assertEquals(
                listOf(OfflineActionType.START, OfflineActionType.LOCATION, OfflineActionType.COMPLETE),
                ordered.map { it.type }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun `FlowDatabase MIGRATION_1_2 upgrades version 1 schema and preserves existing rows`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-test-${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create a genuine v1 SQLite database matching FlowDatabase v1
        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS offline_actions (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                type TEXT NOT NULL,
                                trip_id INTEGER NOT NULL,
                                latitude REAL,
                                longitude REAL,
                                recorded_at_iso TEXT,
                                created_at_epoch_ms INTEGER NOT NULL,
                                attempts INTEGER NOT NULL,
                                last_error TEXT
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_actions_trip_id_id ON offline_actions (trip_id, id)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_actions_type_id ON offline_actions (type, id)")
                        db.execSQL(
                            """
                            INSERT INTO offline_actions (type, trip_id, latitude, longitude, recorded_at_iso, created_at_epoch_ms, attempts, last_error)
                            VALUES ('LOCATION', 77, -6.21, 106.81, '2026-12-01T08:00:00Z', 1700000000000, 1, 'timeout')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        v1Helper.writableDatabase.close()
        v1Helper.close()

        val migratedDb = Room.databaseBuilder(context, FlowDatabase::class.java, dbName)
            .addMigrations(FlowDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val rows = migratedDb.offlineActionDao().getAllOrdered()
            assertEquals(1, rows.size)
            assertEquals(77L, rows.first().tripId)
            assertEquals(OfflineActionType.LOCATION, rows.first().type)
            assertEquals(0, rows.first().harshBrakingCount)
            assertEquals(0, rows.first().rapidAccelerationCount)
            assertEquals(0, rows.first().overspeedCount)
            assertNull(rows.first().idempotencyKey)
        } finally {
            migratedDb.close()
            SQLiteDatabase.deleteDatabase(dbFile)
        }
    }

    @Test
    fun `SessionStore isolates cached trips and clears them on clearAuthentication and clear`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SessionStore(context)
        store.clear()

        val sampleTrip = Trip(
            id = 5L,
            code = "TRP-5",
            origin = "Jakarta",
            destination = "Surabaya",
            vehiclePlate = "B5000FL",
            driverUsername = "driver_one",
            status = "IN_PROGRESS",
            etaMinutes = 180,
            startedAt = null,
            completedAt = null,
            latitude = -6.2,
            longitude = 106.8,
            lastLocationAt = null
        )

        store.saveLogin(
            LoginResponse(
                accessToken = "secret-access-token",
                refreshToken = "secret-refresh-token",
                expiresIn = 900,
                role = "DRIVER",
                username = "driver_one"
            )
        )
        store.saveTrips(listOf(sampleTrip))

        val loaded = store.session.first()
        assertEquals("secret-access-token", loaded?.accessToken)
        assertEquals("secret-refresh-token", loaded?.refreshToken)
        assertEquals(1, store.cachedTrips().size)
        assertEquals("driver_one", store.lastAuthenticatedUsername())

        store.clearAuthentication()
        assertNull(store.session.first())
        assertTrue(store.cachedTrips().isEmpty())
        assertEquals("driver_one", store.lastAuthenticatedUsername())

        store.clear()
        assertNull(store.lastAuthenticatedUsername())
    }
}
