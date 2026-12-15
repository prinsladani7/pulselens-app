package com.pulselens.heartratemonitor.ui

import androidx.camera.view.PreviewView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.pulselens.heartratemonitor.core.DispatcherProvider
import com.pulselens.heartratemonitor.core.TimeProvider
import com.pulselens.heartratemonitor.data.repository.MeasurementSessionCache
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.CameraStreamEvent
import com.pulselens.heartratemonitor.domain.repository.MeasurementRepository
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import com.pulselens.heartratemonitor.domain.usecase.DeleteMeasurementUseCase
import com.pulselens.heartratemonitor.domain.usecase.ObserveMeasurementsUseCase
import com.pulselens.heartratemonitor.domain.usecase.SaveMeasurementUseCase
import com.pulselens.heartratemonitor.signal.FrameEvaluation
import com.pulselens.heartratemonitor.signal.FrameIssue
import com.pulselens.heartratemonitor.signal.PpgConfig
import com.pulselens.heartratemonitor.signal.PpgEngine
import com.pulselens.heartratemonitor.signal.PpgSample
import com.pulselens.heartratemonitor.signal.SyntheticSignalGenerator
import com.pulselens.heartratemonitor.ui.history.HistoryViewModel
import com.pulselens.heartratemonitor.ui.measurement.MeasurementPhase
import com.pulselens.heartratemonitor.ui.measurement.MeasurementViewModel
import com.pulselens.heartratemonitor.ui.results.ResultsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class MeasurementAndHistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    private val timeProvider = object : TimeProvider {
        override fun nowEpochMillis(): Long = 1_765_000_000_000L
        override fun elapsedRealtimeNanos(): Long = 10_000_000_000L
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `measurement workflow processes valid optical stream into honest BPM result and saves once`() = runTest {
        val samples = SyntheticSignalGenerator.generateCleanPpg(bpm = 72.0, durationSeconds = 26.0, fps = 30.0)
        val fakeCamera = FakeCameraController(samples)
        val prefsRepo = FakePreferencesRepository(UserPreferences(measurementDurationSeconds = 25))
        val sessionCache = MeasurementSessionCache()
        val measurementRepo = FakeMeasurementRepository()

        val vm = MeasurementViewModel(
            cameraSessionController = fakeCamera,
            ppgEngine = PpgEngine(),
            ppgConfig = PpgConfig(),
            preferencesRepository = prefsRepo,
            sessionCache = sessionCache,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )

        val owner = TestLifecycleOwner()
        vm.startCapture(owner, null)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertThat(state.phase).isEqualTo(MeasurementPhase.COMPLETED)
        assertThat(state.completedSessionId).isNotNull()
        assertThat(fakeCamera.stopCalled).isTrue()

        val cached = sessionCache.getById(state.completedSessionId!!)
        assertThat(cached).isNotNull()
        assertThat(cached!!.isValid).isTrue()
        assertThat(abs(cached.estimatedBpm!! - 72)).isAtMost(2)

        val resultsVm = ResultsViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to cached.id)),
            sessionCache = sessionCache,
            saveMeasurementUseCase = SaveMeasurementUseCase(measurementRepo)
        )
        resultsVm.saveCurrentMeasurement()
        advanceUntilIdle()
        assertThat(resultsVm.uiState.value.isSaved).isTrue()

        // Second click must not duplicate save
        resultsVm.saveCurrentMeasurement()
        advanceUntilIdle()
        assertThat(measurementRepo.items.value).hasSize(1)
    }

    @Test
    fun `measurement workflow enters FAILED state with null BPM when optical signal is flat`() = runTest {
        val flat = SyntheticSignalGenerator.generateFlatSignal(durationSeconds = 26.0, fps = 30.0)
        val fakeCamera = FakeCameraController(flat)
        val prefsRepo = FakePreferencesRepository(UserPreferences(measurementDurationSeconds = 25))
        val sessionCache = MeasurementSessionCache()

        val vm = MeasurementViewModel(
            cameraSessionController = fakeCamera,
            ppgEngine = PpgEngine(),
            ppgConfig = PpgConfig(),
            preferencesRepository = prefsRepo,
            sessionCache = sessionCache,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )

        vm.startCapture(TestLifecycleOwner(), null)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertThat(state.phase).isEqualTo(MeasurementPhase.FAILED)
        assertThat(state.failureMessage).isNotNull()
        val cached = sessionCache.latestSession.value
        assertThat(cached?.estimatedBpm).isNull()
        assertThat(cached?.isValid).isFalse()
    }

    @Test
    fun `history viewmodel supports delete confirmation and clear all confirmation`() = runTest {
        val repo = FakeMeasurementRepository()
        val m1 = HeartRateMeasurement("a", 70, 1000L, 25, com.pulselens.heartratemonitor.domain.model.SignalQualityCategory.GOOD, MeasurementStatus.VALID, "v1")
        val m2 = m1.copy(id = "b", bpm = 75, measuredAtMillis = 2000L)
        repo.saveMeasurement(m1)
        repo.saveMeasurement(m2)

        val vm = HistoryViewModel(
            observeMeasurementsUseCase = ObserveMeasurementsUseCase(repo),
            deleteMeasurementUseCase = DeleteMeasurementUseCase(repo)
        )

        vm.requestDelete(m1)
        vm.confirmDeleteSelected()
        advanceUntilIdle()
        assertThat(repo.items.value.map { it.id }).containsExactly("b")

        vm.requestClearAll()
        vm.confirmClearAll()
        advanceUntilIdle()
        assertThat(repo.items.value).isEmpty()
    }

    @Test
    fun `measurement workflow ignores pre-finger dark frames before finger lock-on`() = runTest {
        val dtNanos = 33_333_333L
        val darkPrefix = List(360) { i ->
            PpgSample(
                timestampNanos = 1_000_000_000L + i * dtNanos,
                redMean = 8.0,
                greenMean = 6.0,
                blueMean = 5.0,
                quality = 0.05,
                clippedDarkRatio = 0.95
            )
        }
        val cleanStartNanos = darkPrefix.last().timestampNanos + dtNanos
        val rawClean = SyntheticSignalGenerator.generateCleanPpg(bpm = 72.0, durationSeconds = 26.0, fps = 30.0)
        val offset = cleanStartNanos - rawClean.first().timestampNanos
        val shiftedClean = rawClean.map { it.copy(timestampNanos = it.timestampNanos + offset) }

        val fakeCamera = FakeCameraController(
            samples = darkPrefix + shiftedClean,
            usablePredicate = { it.redMean >= 50.0 }
        )
        val prefsRepo = FakePreferencesRepository(UserPreferences(measurementDurationSeconds = 25))
        val sessionCache = MeasurementSessionCache()

        val vm = MeasurementViewModel(
            cameraSessionController = fakeCamera,
            ppgEngine = PpgEngine(),
            ppgConfig = PpgConfig(),
            preferencesRepository = prefsRepo,
            sessionCache = sessionCache,
            timeProvider = timeProvider,
            dispatchers = dispatchers
        )

        vm.startCapture(TestLifecycleOwner(), null)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertThat(state.phase).isEqualTo(MeasurementPhase.COMPLETED)
        val cached = sessionCache.getById(state.completedSessionId!!)
        assertThat(cached).isNotNull()
        assertThat(cached!!.isValid).isTrue()
        assertThat(abs(cached.estimatedBpm!! - 72)).isAtMost(2)
    }

    private class FakeCameraController(
        private val samples: List<PpgSample>,
        private val usablePredicate: (PpgSample) -> Boolean = { true }
    ) : CameraSessionController {
        var stopCalled = false

        override suspend fun probeCapabilities(): CameraCapabilities = CameraCapabilities(
            hasRearCamera = true,
            hasFlashUnit = true,
            supportedFpsRangesLabel = "[30-30]",
            supportsThirtyFps = true,
            deviceModel = "TestDevice",
            androidApiLevel = 35
        )

        override fun startSession(lifecycleOwner: LifecycleOwner, previewView: PreviewView?): Flow<CameraStreamEvent> = flow {
            emit(CameraStreamEvent.Initializing)
            emit(CameraStreamEvent.ReadyAndTorchActive)
            for (sample in samples) {
                val usable = usablePredicate(sample)
                emit(
                    CameraStreamEvent.SampleCaptured(
                        sample = sample,
                        evaluation = FrameEvaluation(
                            isUsable = usable,
                            qualityScore = sample.quality,
                            issue = if (usable) FrameIssue.NONE else FrameIssue.TOO_DARK_OR_NO_FINGER,
                            guidanceMessage = if (usable) null else "Place your fingertip gently over both the camera lens and flash."
                        )
                    )
                )
            }
        }

        override fun stopSession() {
            stopCalled = true
        }
    }

    private class FakePreferencesRepository(initial: UserPreferences) : UserPreferencesRepository {
        private val flow = MutableStateFlow(initial)
        override val preferencesFlow: Flow<UserPreferences> = flow
        override suspend fun setMeasurementDurationSeconds(seconds: Int) {
            flow.value = flow.value.copy(measurementDurationSeconds = seconds)
        }
        override suspend fun setThemeMode(mode: ThemeMode) {
            flow.value = flow.value.copy(themeMode = mode)
        }
        override suspend fun setDisclaimerAccepted(accepted: Boolean) {
            flow.value = flow.value.copy(disclaimerAccepted = accepted)
        }
        override suspend fun setHapticPulseFeedback(enabled: Boolean) {
            flow.value = flow.value.copy(hapticPulseFeedback = enabled)
        }
        override suspend fun setDiagnosticOverlayEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(diagnosticOverlayEnabled = enabled)
        }
    }

    private class FakeMeasurementRepository : MeasurementRepository {
        val items = MutableStateFlow<List<HeartRateMeasurement>>(emptyList())
        override fun observeAllMeasurements(): Flow<Result<List<HeartRateMeasurement>>> =
            items.map { Result.success(it) }

        override fun observeLatestMeasurement(): Flow<Result<HeartRateMeasurement?>> =
            items.map { Result.success(it.firstOrNull()) }

        override suspend fun getMeasurementById(id: String): Result<HeartRateMeasurement?> =
            Result.success(items.value.firstOrNull { it.id == id })

        override suspend fun saveMeasurement(measurement: HeartRateMeasurement): Result<Unit> {
            items.value = (listOf(measurement) + items.value.filterNot { it.id == measurement.id })
                .sortedByDescending { it.measuredAtMillis }
            return Result.success(Unit)
        }

        override suspend fun deleteMeasurementById(id: String): Result<Unit> {
            items.value = items.value.filterNot { it.id == id }
            return Result.success(Unit)
        }

        override suspend fun clearAllMeasurements(): Result<Unit> {
            items.value = emptyList()
            return Result.success(Unit)
        }
    }

    private class TestLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
        override val lifecycle: Lifecycle get() = registry
    }
}
