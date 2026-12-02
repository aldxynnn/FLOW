package com.aldxynnn.flow.core.di

import android.content.Context
import androidx.work.WorkManager
import com.aldxynnn.flow.core.local.OfflineQueueStore
import com.aldxynnn.flow.core.local.RoomOfflineQueueStore
import com.aldxynnn.flow.core.work.OfflineSyncScheduler
import com.aldxynnn.flow.core.work.WorkManagerOfflineSyncScheduler
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideFusedLocationClient(
        @ApplicationContext context: Context
    ): FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)

    @Provides
    @Singleton
    fun provideWorkManager(
        @ApplicationContext context: Context
    ): WorkManager = WorkManager.getInstance(context)

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {

    @Binds
    @Singleton
    abstract fun bindOfflineQueueStore(
        impl: RoomOfflineQueueStore
    ): OfflineQueueStore

    @Binds
    @Singleton
    abstract fun bindOfflineSyncScheduler(
        impl: WorkManagerOfflineSyncScheduler
    ): OfflineSyncScheduler
}
