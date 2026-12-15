package com.pulselens.heartratemonitor.ui

import androidx.camera.view.PreviewView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.pulselens.heartratemonitor.data.repository.MeasurementSessionCache
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.model.MeasurementSessionResult
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.CameraStreamEvent
import com.pulselens.heartratemonitor.domain.repository.MeasurementRepository
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import com.pulselens.heartratemonitor.domain.usecase.DeleteMeasurementUseCase
import com.pulselens.heartratemonitor.domain.usecase.ObserveMeasurementsUseCase
import com.pulselens.heartratemonitor.domain.usecase.SaveMeasurementUseCase
import com.pulselens.heartratemonitor.ui.dashboard.DashboardScreen
import com.pulselens.heartratemonitor.ui.dashboard.DashboardViewModel
import com.pulselens.heartratemonitor.ui.history.HistoryScreen
import com.pulselens.heartratemonitor.ui.history.HistoryViewModel
import com.pulselens.heartratemonitor.ui.onboarding.OnboardingDisclaimerScreen
import com.pulselens.heartratemonitor.ui.preparation.PreparationScreen
import com.pulselens.heartratemonitor.ui.preparation.PreparationViewModel
import com.pulselens.heartratemonitor.ui.results.ResultsScreen
import com.pulselens.heartratemonitor.ui.results.ResultsViewModel
import com.pulselens.heartratemonitor.ui.settings.SettingsScreen
import com.pulselens.heartratemonitor.ui.settings.SettingsViewModel
import com.pulselens.heartratemonitor.ui.theme.PulseLensTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScreensComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `onboarding disclaimer shows non-medical warning and invokes callback`() {
        var accepted = false
        composeRule.setContent {
            PulseLensTheme(themeMode = ThemeMode.LIGHT) {
                OnboardingDisclaimerScreen(onAcceptDisclaimer = { accepted = true })
            }
        }

        composeRule.onNodeWithText("Welcome to PulseLens").assertIsDisplayed()
        composeRule.onNodeWithText("Important Safety & Limitations").assertIsDisplayed()
        composeRule.onNodeWithText("I Understand — Continue").performScrollTo().performClick()
        assertThat(accepted).isTrue()
    }

    @Test
    fun `dashboard shows empty state with no fabricated BPM when history is empty`() {
        val repo = InMemoryMeasurementRepo()
        val prefs = InMemoryPrefsRepo()
        val vm = DashboardViewModel(ObserveMeasurementsUseCase(repo), prefs)

        composeRule.setContent {
            PulseLensTheme(themeMode = ThemeMode.LIGHT) {
                DashboardScreen(
                    onStartMeasurement = {},
                    onOpenHistory = {},
                    onOpenSettings = {},
                    viewModel = vm
                )
            }
        }

        composeRule.onNodeWithText("— BPM").assertIsDisplayed()
        composeRule.onNodeWithText("No saved measurements yet. Start a measurement when ready.").assertIsDisplayed()
        composeRule.onNodeWithText("Start Measurement (25s)").assertIsDisplayed()
    }

    @Test
    fun `results screen displays honest estimated heart rate and saves on tap`() {
        val repo = InMemoryMeasurementRepo()
        val cache = MeasurementSessionCache().apply {
            put(
                MeasurementSessionResult(
                    id = "s-valid",
                    estimatedBpm = 71,
                    measuredAtMillis = 1_765_000_000_000L,
                    durationSeconds = 25,
                    quality = SignalQualityCategory.GOOD,
                    status = MeasurementStatus.VALID,
                    algorithmVersion = "ppg-dual-v1.0.0",
                    selectedChannel = "Red",
                    effectiveFps = 29.8,
                    fftBpm = 71.2,
                    timeDomainBpm = 70.9
                )
            )
        }
        val vm = ResultsViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to "s-valid")),
            sessionCache = cache,
            saveMeasurementUseCase = SaveMeasurementUseCase(repo)
        )

        composeRule.setContent {
            PulseLensTheme(themeMode = ThemeMode.DARK) {
                ResultsScreen(
                    onRetryMeasurement = {},
                    onReturnToDashboard = {},
                    viewModel = vm
                )
            }
        }

        composeRule.onNodeWithText("Estimated Heart Rate").assertIsDisplayed()
        composeRule.onNodeWithText("71").assertIsDisplayed()
        composeRule.onNodeWithText("Signal Quality: Good").assertIsDisplayed()
        composeRule.onNodeWithText("Save Measurement").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Saved to local measurement history.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `results screen shows failure explanation without BPM number when rejected`() {
        val repo = InMemoryMeasurementRepo()
        val cache = MeasurementSessionCache().apply {
            put(
                MeasurementSessionResult(
                    id = "s-fail",
                    estimatedBpm = null,
                    measuredAtMillis = 1_765_000_000_000L,
                    durationSeconds = 25,
                    quality = SignalQualityCategory.POOR,
                    status = MeasurementStatus.REJECTED_MOTION_ARTIFACT,
                    algorithmVersion = "ppg-dual-v1.0.0",
                    failureGuidance = "Keep your hand still."
                )
            )
        }
        val vm = ResultsViewModel(
            savedStateHandle = SavedStateHandle(mapOf("sessionId" to "s-fail")),
            sessionCache = cache,
            saveMeasurementUseCase = SaveMeasurementUseCase(repo)
        )

        composeRule.setContent {
            PulseLensTheme {
                ResultsScreen(
                    onRetryMeasurement = {},
                    onReturnToDashboard = {},
                    viewModel = vm
                )
            }
        }

        composeRule.onNodeWithText("Measurement Unavailable").assertIsDisplayed()
        composeRule.onNodeWithText("Keep your hand still.").assertIsDisplayed()
        composeRule.onNodeWithText("Save Measurement").assertDoesNotExist()
    }

    @Test
    fun `history screen opens confirmation dialog before deleting record`() {
        val m1 = HeartRateMeasurement(
            id = "h1",
            bpm = 68,
            measuredAtMillis = 1_765_000_000_000L,
            durationSeconds = 25,
            quality = SignalQualityCategory.GOOD,
            status = MeasurementStatus.VALID,
            algorithmVersion = "ppg-dual-v1.0.0"
        )
        val repo = InMemoryMeasurementRepo(listOf(m1))
        val vm = HistoryViewModel(
            observeMeasurementsUseCase = ObserveMeasurementsUseCase(repo),
            deleteMeasurementUseCase = DeleteMeasurementUseCase(repo)
        )

        composeRule.setContent {
            PulseLensTheme {
                HistoryScreen(
                    onBack = {},
                    onStartMeasurement = {},
                    viewModel = vm
                )
            }
        }

        composeRule.onNodeWithText("68 BPM").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete measurement").performClick()
        composeRule.onNodeWithText("Delete Measurement?").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No Saved Measurements Yet").assertIsDisplayed()
    }

    @Test
    fun `preparation screen blocks measurement gracefully when rear flash is missing`() {
        val fakeCam = StubCameraController(
            CameraCapabilities(
                hasRearCamera = true,
                hasFlashUnit = false,
                supportedFpsRangesLabel = "[15-30]",
                supportsThirtyFps = true,
                deviceModel = "NoFlashTablet",
                androidApiLevel = 35
            )
        )
        val vm = PreparationViewModel(fakeCam, InMemoryPrefsRepo())

        composeRule.setContent {
            PulseLensTheme {
                PreparationScreen(onBack = {}, onBeginMeasurement = {}, viewModel = vm)
            }
        }

        composeRule.onNodeWithText("Finger Placement Guide").assertIsDisplayed()
        composeRule.onNodeWithText("Required flash hardware missing").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Return to Dashboard").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings screen updates duration and displays privacy and safety disclosures`() {
        val prefs = InMemoryPrefsRepo()
        val fakeCam = StubCameraController(
            CameraCapabilities(true, true, "[30-30]", true, "TestPhone", 36)
        )
        val vm = SettingsViewModel(prefs, fakeCam)

        composeRule.setContent {
            PulseLensTheme {
                SettingsScreen(onBack = {}, viewModel = vm)
            }
        }

        composeRule.onNodeWithText("30s").performClick()
        composeRule.waitForIdle()
        assertThat(prefs.current.measurementDurationSeconds).isEqualTo(30)

        composeRule.onNodeWithText("Haptic Capture Cues").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Privacy & Data Storage").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Safety, Intended Use & Limitations").performScrollTo().assertIsDisplayed()
    }

    private class StubCameraController(private val caps: CameraCapabilities) : CameraSessionController {
        override suspend fun probeCapabilities(): CameraCapabilities = caps
        override fun startSession(lifecycleOwner: LifecycleOwner, previewView: PreviewView?): Flow<CameraStreamEvent> = emptyFlow()
        override fun stopSession() = Unit
    }

    private class InMemoryMeasurementRepo(initial: List<HeartRateMeasurement> = emptyList()) : MeasurementRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeAllMeasurements(): Flow<Result<List<HeartRateMeasurement>>> = flow.map { Result.success(it) }
        override fun observeLatestMeasurement(): Flow<Result<HeartRateMeasurement?>> = flow.map { Result.success(it.firstOrNull()) }
        override suspend fun getMeasurementById(id: String): Result<HeartRateMeasurement?> = Result.success(flow.value.firstOrNull { it.id == id })
        override suspend fun saveMeasurement(measurement: HeartRateMeasurement): Result<Unit> {
            flow.value = listOf(measurement) + flow.value
            return Result.success(Unit)
        }
        override suspend fun deleteMeasurementById(id: String): Result<Unit> {
            flow.value = flow.value.filterNot { it.id == id }
            return Result.success(Unit)
        }
        override suspend fun clearAllMeasurements(): Result<Unit> {
            flow.value = emptyList()
            return Result.success(Unit)
        }
    }

    private class InMemoryPrefsRepo : UserPreferencesRepository {
        private val flow = MutableStateFlow(UserPreferences())
        val current: UserPreferences get() = flow.value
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
}
