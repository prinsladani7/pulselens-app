package com.pulselens.heartratemonitor.ui.measurement

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.core.DispatcherProvider
import com.pulselens.heartratemonitor.core.TimeProvider
import com.pulselens.heartratemonitor.data.repository.MeasurementSessionCache
import com.pulselens.heartratemonitor.domain.model.MeasurementSessionResult
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.CameraStreamEvent
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import com.pulselens.heartratemonitor.signal.BpmStabilizer
import com.pulselens.heartratemonitor.signal.MotionSample
import com.pulselens.heartratemonitor.signal.PpgChannel
import com.pulselens.heartratemonitor.signal.PpgConfig
import com.pulselens.heartratemonitor.signal.PpgEngine
import com.pulselens.heartratemonitor.signal.PpgSample
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

enum class MeasurementPhase {
    INITIALIZING,
    WAITING_FOR_FINGER,
    STABILIZING,
    VALIDATING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class MeasurementUiState(
    val phase: MeasurementPhase = MeasurementPhase.INITIALIZING,
    val cameraStatusText: String = "Initializing rear camera and flashlight...",
    val guidanceMessage: String = "Place your fingertip gently over the rear camera lens and flash.",
    val quality: SignalQualityCategory = SignalQualityCategory.POOR,
    val progressFraction: Float = 0f,
    val elapsedSeconds: Int = 0,
    val targetDurationSeconds: Int = 25,
    val waveformPoints: List<Float> = emptyList(),
    val effectiveFps: Double = 0.0,
    val selectedChannel: PpgChannel? = null,
    val preliminaryBpm: Int? = null,
    val showDiagnosticOverlay: Boolean = false,
    val hapticFeedbackEnabled: Boolean = false,
    val completedSessionId: String? = null,
    val failureMessage: String? = null,
    val failureStatusLabel: String? = null
)

@HiltViewModel
class MeasurementViewModel @Inject constructor(
    private val cameraSessionController: CameraSessionController,
    private val ppgEngine: PpgEngine,
    private val ppgConfig: PpgConfig,
    private val preferencesRepository: UserPreferencesRepository,
    private val sessionCache: MeasurementSessionCache,
    private val timeProvider: TimeProvider,
    private val dispatchers: DispatcherProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(MeasurementUiState())
    val uiState: StateFlow<MeasurementUiState> = _uiState.asStateFlow()

    private val samplesBuffer = mutableListOf<PpgSample>()
    private val motionBuffer = mutableListOf<MotionSample>()
    private val stabilizer = BpmStabilizer()

    private var captureJob: Job? = null
    private var validWindowStartNanos: Long? = null
    private var lastLiveEvaluationNanos: Long = 0L
    private var lastUsableFrameNanos: Long = 0L
    private var sessionStarted = false
    private var isFinalizing = false

    fun startCapture(lifecycleOwner: LifecycleOwner, previewView: PreviewView?) {
        if (sessionStarted) return
        sessionStarted = true

        captureJob?.cancel()
        captureJob = viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val targetDurationSec = prefs.measurementDurationSeconds
            val targetDurationNanos = targetDurationSec * 1_000_000_000L

            resetBuffers()
            _uiState.value = MeasurementUiState(
                phase = MeasurementPhase.INITIALIZING,
                cameraStatusText = "Opening rear camera & enabling flashlight...",
                targetDurationSeconds = targetDurationSec,
                showDiagnosticOverlay = prefs.diagnosticOverlayEnabled,
                hapticFeedbackEnabled = prefs.hapticPulseFeedback
            )

            cameraSessionController.startSession(lifecycleOwner, previewView)
                .collect { event ->
                    when (event) {
                        is CameraStreamEvent.Initializing -> {
                            _uiState.update {
                                it.copy(
                                    phase = MeasurementPhase.INITIALIZING,
                                    cameraStatusText = "Initializing camera pipeline..."
                                )
                            }
                        }

                        is CameraStreamEvent.ReadyAndTorchActive -> {
                            _uiState.update {
                                it.copy(
                                    phase = MeasurementPhase.WAITING_FOR_FINGER,
                                    cameraStatusText = "Camera & flashlight active",
                                    guidanceMessage = "Cover the rear camera lens and flash gently with your fingertip."
                                )
                            }
                        }

                        is CameraStreamEvent.MotionObserved -> {
                            synchronized(motionBuffer) {
                                motionBuffer.add(event.motion)
                                if (motionBuffer.size > 1500) {
                                    motionBuffer.removeAt(0)
                                }
                            }
                        }

                        is CameraStreamEvent.SampleCaptured -> {
                            handleSample(
                                sample = event.sample,
                                frameGuidance = event.evaluation.guidanceMessage,
                                isUsable = event.evaluation.isUsable,
                                targetDurationSec = targetDurationSec,
                                targetDurationNanos = targetDurationNanos
                            )
                        }

                        is CameraStreamEvent.Error -> {
                            if (event.status == MeasurementStatus.CANCELLED) {
                                cancelMeasurement()
                            } else {
                                finishWithFailure(
                                    status = event.status,
                                    message = event.message,
                                    durationSeconds = _uiState.value.elapsedSeconds
                                )
                            }
                        }
                    }
                }
        }
    }

    private suspend fun handleSample(
        sample: PpgSample,
        frameGuidance: String?,
        isUsable: Boolean,
        targetDurationSec: Int,
        targetDurationNanos: Long
    ) {
        if (isFinalizing) return
        val nowNanos = sample.timestampNanos

        if (isUsable) {
            if (validWindowStartNanos == null) {
                // First usable frame with fingertip covering lens: discard pre-finger dark/ambient frames
                validWindowStartNanos = nowNanos
                synchronized(samplesBuffer) {
                    samplesBuffer.clear()
                    samplesBuffer.add(sample)
                }
                synchronized(motionBuffer) { motionBuffer.clear() }
                stabilizer.reset()
            } else {
                synchronized(samplesBuffer) {
                    samplesBuffer.add(sample)
                    if (samplesBuffer.size > 2400) {
                        samplesBuffer.removeAt(0)
                    }
                }
            }
            lastUsableFrameNanos = nowNanos
        } else {
            val startNanos = validWindowStartNanos
            if (startNanos == null) {
                // Keep only a brief rolling tail before finger placement for dark/overexposed guidance
                synchronized(samplesBuffer) {
                    samplesBuffer.add(sample)
                    while (samplesBuffer.size > 12) {
                        samplesBuffer.removeAt(0)
                    }
                }
            } else {
                synchronized(samplesBuffer) {
                    samplesBuffer.add(sample)
                    if (samplesBuffer.size > 2400) {
                        samplesBuffer.removeAt(0)
                    }
                }
                // If finger removed for > 2.5s continuously during early wait, reset window clock
                if (nowNanos - lastUsableFrameNanos > 2_500_000_000L &&
                    nowNanos - startNanos < 8_000_000_000L
                ) {
                    validWindowStartNanos = null
                    synchronized(samplesBuffer) { samplesBuffer.clear() }
                    synchronized(motionBuffer) { motionBuffer.clear() }
                    stabilizer.reset()
                }
            }
        }

        val elapsedNanos = validWindowStartNanos?.let { (nowNanos - it).coerceAtLeast(0L) } ?: 0L
        val elapsedSec = (elapsedNanos / 1_000_000_000L).toInt().coerceIn(0, targetDurationSec)
        val progress = (elapsedNanos.toDouble() / targetDurationNanos.toDouble()).toFloat().coerceIn(0f, 1f)

        if (!isUsable && frameGuidance != null) {
            _uiState.update {
                it.copy(
                    phase = MeasurementPhase.WAITING_FOR_FINGER,
                    guidanceMessage = frameGuidance,
                    quality = SignalQualityCategory.POOR,
                    progressFraction = progress,
                    elapsedSeconds = elapsedSec
                )
            }
        }

        // Evaluate live snapshot roughly every 350 ms on Default dispatcher
        if (nowNanos - lastLiveEvaluationNanos >= 350_000_000L) {
            lastLiveEvaluationNanos = nowNanos
            val snapshotSamples = synchronized(samplesBuffer) { samplesBuffer.toList() }
            val snapshotMotion = synchronized(motionBuffer) { motionBuffer.toList() }

            val live = withContext(dispatchers.default) {
                ppgEngine.evaluateLiveSnapshot(snapshotSamples, snapshotMotion, stabilizer)
            }

            _uiState.update { current ->
                if (current.phase == MeasurementPhase.COMPLETED || current.phase == MeasurementPhase.FAILED) {
                    current
                } else {
                    current.copy(
                        phase = if (live.fingerDetected) MeasurementPhase.STABILIZING else MeasurementPhase.WAITING_FOR_FINGER,
                        guidanceMessage = live.guidanceMessage,
                        quality = live.currentQuality,
                        waveformPoints = live.waveformPoints,
                        effectiveFps = live.effectiveFps,
                        selectedChannel = live.selectedChannel,
                        preliminaryBpm = live.preliminaryBpm,
                        progressFraction = progress,
                        elapsedSeconds = elapsedSec
                    )
                }
            }
        }

        if (validWindowStartNanos != null && elapsedNanos >= targetDurationNanos) {
            finalizeCapture(targetDurationSec)
        }
    }

    private suspend fun finalizeCapture(durationSec: Int) {
        if (isFinalizing) return
        isFinalizing = true
        _uiState.update {
            it.copy(
                phase = MeasurementPhase.VALIDATING,
                cameraStatusText = "Validating optical signal...",
                progressFraction = 1f,
                elapsedSeconds = durationSec
            )
        }

        cameraSessionController.stopSession()

        val finalSamples = synchronized(samplesBuffer) { samplesBuffer.toList() }
        val finalMotion = synchronized(motionBuffer) { motionBuffer.toList() }

        val analysis = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + dispatchers.default) {
            ppgEngine.analyzeFinalWindow(finalSamples, finalMotion, stabilizer)
        }

        // Immediately discard raw optical samples from memory after processing
        resetBuffers()

        val sessionId = UUID.randomUUID().toString()
        val result = MeasurementSessionResult(
            id = sessionId,
            estimatedBpm = analysis.estimatedBpm,
            measuredAtMillis = timeProvider.nowEpochMillis(),
            durationSeconds = durationSec,
            quality = analysis.quality,
            status = analysis.status,
            algorithmVersion = analysis.algorithmVersion,
            failureGuidance = analysis.failureMessage,
            selectedChannel = analysis.selectedChannel?.label,
            effectiveFps = analysis.effectiveFps,
            fftBpm = analysis.fftBpm,
            timeDomainBpm = analysis.timeDomainBpm,
            diagnosticSummary = analysis.diagnosticSummary
        )
        sessionCache.put(result)

        if (result.isValid) {
            _uiState.update {
                it.copy(
                    phase = MeasurementPhase.COMPLETED,
                    completedSessionId = sessionId,
                    quality = result.quality
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    phase = MeasurementPhase.FAILED,
                    completedSessionId = sessionId,
                    quality = SignalQualityCategory.POOR,
                    failureMessage = result.failureGuidance ?: "Measurement could not be completed.",
                    failureStatusLabel = result.status.displayLabel
                )
            }
        }

        captureJob?.cancel()
    }

    private fun finishWithFailure(
        status: MeasurementStatus,
        message: String,
        durationSeconds: Int
    ) {
        cameraSessionController.stopSession()
        resetBuffers()

        val sessionId = UUID.randomUUID().toString()
        sessionCache.put(
            MeasurementSessionResult(
                id = sessionId,
                estimatedBpm = null,
                measuredAtMillis = timeProvider.nowEpochMillis(),
                durationSeconds = durationSeconds,
                quality = SignalQualityCategory.POOR,
                status = status,
                algorithmVersion = ppgConfig.algorithmVersion,
                failureGuidance = message
            )
        )

        _uiState.update {
            it.copy(
                phase = MeasurementPhase.FAILED,
                completedSessionId = sessionId,
                quality = SignalQualityCategory.POOR,
                failureMessage = message,
                failureStatusLabel = status.displayLabel
            )
        }
        captureJob?.cancel()
    }

    fun cancelMeasurement() {
        cameraSessionController.stopSession()
        captureJob?.cancel()
        resetBuffers()
        _uiState.update { current ->
            if (current.phase == MeasurementPhase.COMPLETED || current.phase == MeasurementPhase.FAILED) {
                current
            } else {
                current.copy(
                    phase = MeasurementPhase.CANCELLED,
                    cameraStatusText = "Measurement cancelled"
                )
            }
        }
    }

    fun retryCapture(lifecycleOwner: LifecycleOwner, previewView: PreviewView?) {
        sessionStarted = false
        startCapture(lifecycleOwner, previewView)
    }

    private fun resetBuffers() {
        synchronized(samplesBuffer) { samplesBuffer.clear() }
        synchronized(motionBuffer) { motionBuffer.clear() }
        stabilizer.reset()
        validWindowStartNanos = null
        lastLiveEvaluationNanos = 0L
        lastUsableFrameNanos = 0L
        isFinalizing = false
    }

    override fun onCleared() {
        cameraSessionController.stopSession()
        resetBuffers()
    }
}
