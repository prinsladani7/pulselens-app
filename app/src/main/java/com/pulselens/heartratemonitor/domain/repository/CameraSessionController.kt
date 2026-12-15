package com.pulselens.heartratemonitor.domain.repository

import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.signal.FrameEvaluation
import com.pulselens.heartratemonitor.signal.MotionSample
import com.pulselens.heartratemonitor.signal.PpgSample
import kotlinx.coroutines.flow.Flow

sealed interface CameraStreamEvent {
    data object Initializing : CameraStreamEvent
    data object ReadyAndTorchActive : CameraStreamEvent
    data class SampleCaptured(val sample: PpgSample, val evaluation: FrameEvaluation) : CameraStreamEvent
    data class MotionObserved(val motion: MotionSample) : CameraStreamEvent
    data class Error(val status: MeasurementStatus, val message: String) : CameraStreamEvent
}

interface CameraSessionController {
    suspend fun probeCapabilities(): CameraCapabilities
    fun startSession(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView?
    ): Flow<CameraStreamEvent>

    fun stopSession()
}
