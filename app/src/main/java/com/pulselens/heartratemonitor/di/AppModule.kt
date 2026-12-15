package com.pulselens.heartratemonitor.di

import android.content.Context
import androidx.room.Room
import com.pulselens.heartratemonitor.camera.CameraXPpgController
import com.pulselens.heartratemonitor.core.AndroidAppLogger
import com.pulselens.heartratemonitor.core.AppLogger
import com.pulselens.heartratemonitor.core.DefaultDispatcherProvider
import com.pulselens.heartratemonitor.core.DispatcherProvider
import com.pulselens.heartratemonitor.core.SystemTimeProvider
import com.pulselens.heartratemonitor.core.TimeProvider
import com.pulselens.heartratemonitor.data.dao.MeasurementDao
import com.pulselens.heartratemonitor.data.database.AppDatabase
import com.pulselens.heartratemonitor.data.preferences.UserPreferencesDataStore
import com.pulselens.heartratemonitor.data.repository.RoomMeasurementRepository
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.MeasurementRepository
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import com.pulselens.heartratemonitor.signal.PpgConfig
import com.pulselens.heartratemonitor.signal.PpgEngine
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {

    @Binds
    @Singleton
    abstract fun bindDispatcherProvider(impl: DefaultDispatcherProvider): DispatcherProvider

    @Binds
    @Singleton
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider

    @Binds
    @Singleton
    abstract fun bindAppLogger(impl: AndroidAppLogger): AppLogger

    @Binds
    @Singleton
    abstract fun bindMeasurementRepository(impl: RoomMeasurementRepository): MeasurementRepository

    @Binds
    @Singleton
    abstract fun bindPreferencesRepository(impl: UserPreferencesDataStore): UserPreferencesRepository

    @Binds
    abstract fun bindCameraSessionController(impl: CameraXPpgController): CameraSessionController
}

@Module
@InstallIn(SingletonComponent::class)
object ProvidersModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME
        ).build()

    @Provides
    fun provideMeasurementDao(db: AppDatabase): MeasurementDao = db.measurementDao()

    @Provides
    @Singleton
    fun providePpgConfig(): PpgConfig = PpgConfig()

    @Provides
    @Singleton
    fun providePpgEngine(config: PpgConfig): PpgEngine = PpgEngine(config)
}
