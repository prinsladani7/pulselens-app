package com.pulselens.heartratemonitor.data.repository

import com.pulselens.heartratemonitor.core.AppLogger
import com.pulselens.heartratemonitor.core.DispatcherProvider
import com.pulselens.heartratemonitor.data.dao.MeasurementDao
import com.pulselens.heartratemonitor.data.entity.MeasurementEntity
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.repository.MeasurementRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomMeasurementRepository @Inject constructor(
    private val dao: MeasurementDao,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) : MeasurementRepository {

    override fun observeAllMeasurements(): Flow<Result<List<HeartRateMeasurement>>> =
        dao.observeAll()
            .map { entities -> Result.success(entities.map { it.toDomain() }) }
            .catch { error ->
                logger.e("RoomMeasurementRepo", "Failed observing measurements", error)
                emit(Result.failure(error))
            }
            .flowOn(dispatchers.io)

    override fun observeLatestMeasurement(): Flow<Result<HeartRateMeasurement?>> =
        dao.observeLatest()
            .map { entity -> Result.success(entity?.toDomain()) }
            .catch { error ->
                logger.e("RoomMeasurementRepo", "Failed observing latest measurement", error)
                emit(Result.failure(error))
            }
            .flowOn(dispatchers.io)

    override suspend fun getMeasurementById(id: String): Result<HeartRateMeasurement?> =
        withContext(dispatchers.io) {
            runCatching { dao.getById(id)?.toDomain() }
                .onFailure { logger.e("RoomMeasurementRepo", "Failed reading record $id", it) }
        }

    override suspend fun saveMeasurement(measurement: HeartRateMeasurement): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching {
                require(measurement.status.isSuccess && measurement.bpm != null) {
                    "Refusing to persist invalid or fabricated BPM measurement."
                }
                dao.insert(MeasurementEntity.fromDomain(measurement))
            }.onFailure { logger.e("RoomMeasurementRepo", "Failed saving measurement", it) }
        }

    override suspend fun deleteMeasurementById(id: String): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching { dao.deleteById(id) }
                .onFailure { logger.e("RoomMeasurementRepo", "Failed deleting measurement $id", it) }
        }

    override suspend fun clearAllMeasurements(): Result<Unit> =
        withContext(dispatchers.io) {
            runCatching { dao.deleteAll() }
                .onFailure { logger.e("RoomMeasurementRepo", "Failed clearing measurements", it) }
        }
}
