package com.pulselens.heartratemonitor.domain.usecase

import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.repository.MeasurementRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveMeasurementsUseCase @Inject constructor(
    private val repository: MeasurementRepository
) {
    fun observeAll(): Flow<Result<List<HeartRateMeasurement>>> =
        repository.observeAllMeasurements()

    fun observeLatest(): Flow<Result<HeartRateMeasurement?>> =
        repository.observeLatestMeasurement()
}

class SaveMeasurementUseCase @Inject constructor(
    private val repository: MeasurementRepository
) {
    suspend operator fun invoke(measurement: HeartRateMeasurement): Result<Unit> =
        repository.saveMeasurement(measurement)
}

class DeleteMeasurementUseCase @Inject constructor(
    private val repository: MeasurementRepository
) {
    suspend fun deleteOne(id: String): Result<Unit> =
        repository.deleteMeasurementById(id)

    suspend fun clearAll(): Result<Unit> =
        repository.clearAllMeasurements()
}

class GetMeasurementByIdUseCase @Inject constructor(
    private val repository: MeasurementRepository
) {
    suspend operator fun invoke(id: String): Result<HeartRateMeasurement?> =
        repository.getMeasurementById(id)
}
