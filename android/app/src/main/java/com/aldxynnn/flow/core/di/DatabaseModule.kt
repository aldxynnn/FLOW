package com.aldxynnn.flow.core.di

import android.content.Context
import androidx.room.Room
import com.aldxynnn.flow.core.local.FlowDatabase
import com.aldxynnn.flow.core.local.OfflineActionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideFlowDatabase(
        @ApplicationContext context: Context
    ): FlowDatabase = Room.databaseBuilder(
        context,
        FlowDatabase::class.java,
        "flow_offline.db"
    )
        .addMigrations(FlowDatabase.MIGRATION_1_2)
        .build()

    @Provides
    @Singleton
    fun provideOfflineActionDao(
        database: FlowDatabase
    ): OfflineActionDao = database.offlineActionDao()
}
