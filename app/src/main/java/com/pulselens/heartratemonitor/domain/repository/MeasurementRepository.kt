package com.pulselens.heartratemonitor.domain.repository

import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import kotlinx.coroutines.flow.Flow

interface MeasurementRepository {
    fun observeAllMeasurements(): Flow<Result<List<HeartRateMeasurement>>>
    fun observeLatestMeasurement(): Flow<Result<HeartRateMeasurement?>>
    suspend fun getMeasurementById(id: String): Result<HeartRateMeasurement?>
    suspend fun saveMeasurement(measurement: HeartRateMeasurement): Result<Unit>
    suspend fun deleteMeasurementById(id: String): Result<Unit>
    suspend fun clearAllMeasurements(): Result<Unit>
}
