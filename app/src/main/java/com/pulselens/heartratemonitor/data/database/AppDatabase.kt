package com.pulselens.heartratemonitor.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.pulselens.heartratemonitor.data.dao.MeasurementDao
import com.pulselens.heartratemonitor.data.entity.MeasurementEntity

@Database(
    entities = [MeasurementEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun measurementDao(): MeasurementDao

    companion object {
        const val DATABASE_NAME = "pulselens_measurements.db"
    }
}
