package com.pulselens.heartratemonitor.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.pulselens.heartratemonitor.core.AppLogger
import com.pulselens.heartratemonitor.core.DispatcherProvider
import com.pulselens.heartratemonitor.data.database.AppDatabase
import com.pulselens.heartratemonitor.data.repository.RoomMeasurementRepository
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomMeasurementRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: RoomMeasurementRepository

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private val noopLogger = object : AppLogger {
        override fun d(tag: String, message: String) = Unit
        override fun w(tag: String, message: String, throwable: Throwable?) = Unit
        override fun e(tag: String, message: String, throwable: Throwable?) = Unit
    }

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()

        repository = RoomMeasurementRepository(
            dao = database.measurementDao(),
            dispatchers = testDispatchers,
            logger = noopLogger
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `saves valid measurements, orders newest first, deletes one, and clears all`() = runTest {
        val m1 = HeartRateMeasurement(
            id = "m1",
            bpm = 68,
            measuredAtMillis = 1_000L,
            durationSeconds = 25,
            quality = SignalQualityCategory.GOOD,
            status = MeasurementStatus.VALID,
            algorithmVersion = "ppg-dual-v1.0.0",
            selectedChannel = "Red",
            effectiveFps = 30.0
        )
        val m2 = m1.copy(id = "m2", bpm = 74, measuredAtMillis = 2_000L)

        assertThat(repository.saveMeasurement(m1).isSuccess).isTrue()
        assertThat(repository.saveMeasurement(m2).isSuccess).isTrue()

        repository.observeAllMeasurements().test {
            val list = awaitItem().getOrThrow()
            assertThat(list.map { it.id }).containsExactly("m2", "m1").inOrder()
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(repository.getMeasurementById("m1").getOrThrow()?.bpm).isEqualTo(68)
        assertThat(repository.deleteMeasurementById("m2").isSuccess).isTrue()

        repository.observeLatestMeasurement().test {
            assertThat(awaitItem().getOrThrow()?.id).isEqualTo("m1")
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(repository.clearAllMeasurements().isSuccess).isTrue()
        repository.observeAllMeasurements().test {
            assertThat(awaitItem().getOrThrow()).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refuses to save failed or null-BPM measurement into database`() = runTest {
        val invalid = HeartRateMeasurement(
            id = "bad",
            bpm = null,
            measuredAtMillis = 5_000L,
            durationSeconds = 25,
            quality = SignalQualityCategory.POOR,
            status = MeasurementStatus.REJECTED_LOW_QUALITY,
            algorithmVersion = "ppg-dual-v1.0.0"
        )
        val result = repository.saveMeasurement(invalid)
        assertThat(result.isFailure).isTrue()
        assertThat(repository.getMeasurementById("bad").getOrThrow()).isNull()
    }
}
