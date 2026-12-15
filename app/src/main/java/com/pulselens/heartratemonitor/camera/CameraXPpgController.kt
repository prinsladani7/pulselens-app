package com.pulselens.heartratemonitor.camera

import android.content.Context
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Size
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SessionConfig
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.pulselens.heartratemonitor.core.AppLogger
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.CameraStreamEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

/**
 * CameraX + Torch controller dedicated to real-time PPG frame acquisition.
 * Uses CameraX 1.7 SessionConfig + camera2Interop, guarantees frame closing,
 * background analysis execution, thermal protection, mid-session interruption detection,
 * and automatic torch/camera release.
 */
class CameraXPpgController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilityDetector: CameraCapabilityDetector,
    private val thermalAndMotionMonitor: ThermalAndMotionMonitor,
    private val logger: AppLogger
) : CameraSessionController {

    private val roiExtractor = Yuv420RoiExtractor()

    private var activeProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var activeImageAnalysis: ImageAnalysis? = null
    private var analysisExecutor: ExecutorService? = null
    private var lifecycleOwnerRef: LifecycleOwner? = null
    private var lifecycleObserver: DefaultLifecycleObserver? = null
    private var cameraStateObserver: Observer<CameraState>? = null

    override suspend fun probeCapabilities(): CameraCapabilities =
        capabilityDetector.probeRearCameraCapabilities()

    override fun startSession(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView?
    ): Flow<CameraStreamEvent> = callbackFlow {
        val stopped = AtomicBoolean(false)
        val torchActiveAtMs = AtomicLong(0L)
        val lastFrameAtMs = AtomicLong(0L)
        trySend(CameraStreamEvent.Initializing)

        val capabilities = capabilityDetector.probeRearCameraCapabilities()
        if (!capabilities.hasRearCamera) {
            trySend(
                CameraStreamEvent.Error(
                    MeasurementStatus.FAILED_CAMERA_UNAVAILABLE,
                    "No rear camera is available (${capabilities.supportedFpsRangesLabel})."
                )
            )
            close()
            return@callbackFlow
        }
        if (!capabilities.hasFlashUnit) {
            trySend(
                CameraStreamEvent.Error(
                    MeasurementStatus.FAILED_TORCH_UNAVAILABLE,
                    "This device does not have a rear flashlight required for PPG measurement."
                )
            )
            close()
            return@callbackFlow
        }
        if (thermalAndMotionMonitor.isThermalCutoffRequired()) {
            trySend(
                CameraStreamEvent.Error(
                    MeasurementStatus.FAILED_THERMAL_LIMIT,
                    "Device temperature is currently too warm to safely run the flashlight."
                )
            )
            close()
            return@callbackFlow
        }

        val executor = Executors.newSingleThreadExecutor()
        analysisExecutor = executor

        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)

        val observer = object : DefaultLifecycleObserver {
            override fun onPause(owner: LifecycleOwner) {
                if (stopped.compareAndSet(false, true)) {
                    releaseHardwareInternal()
                    trySend(
                        CameraStreamEvent.Error(
                            MeasurementStatus.CANCELLED,
                            "Measurement stopped because the app moved to the background."
                        )
                    )
                    close()
                }
            }
        }
        lifecycleOwnerRef = lifecycleOwner
        lifecycleObserver = observer
        lifecycleOwner.lifecycle.addObserver(observer)

        val watchdogJob = launch {
            var activeSeconds = 0
            while (isActive && !stopped.get()) {
                delay(1_000L)
                activeSeconds++
                if (thermalAndMotionMonitor.isThermalCutoffRequired() || activeSeconds >= MAX_CONTINUOUS_TORCH_SECONDS) {
                    if (stopped.compareAndSet(false, true)) {
                        releaseHardwareInternal()
                        trySend(
                            CameraStreamEvent.Error(
                                MeasurementStatus.FAILED_THERMAL_LIMIT,
                                "Flashlight turned off automatically to prevent overheating. Allow the device to cool before retrying."
                            )
                        )
                        close()
                    }
                    break
                }

                // Frame-stall check: if torch has been active > 4s and zero frames arrived in last 3.5s
                val activeStart = torchActiveAtMs.get()
                val lastFrame = lastFrameAtMs.get()
                val now = SystemClock.elapsedRealtime()
                if (activeStart > 0L && now - activeStart > 4_000L &&
                    (lastFrame == 0L || now - lastFrame > 3_500L)
                ) {
                    if (stopped.compareAndSet(false, true)) {
                        releaseHardwareInternal()
                        trySend(
                            CameraStreamEvent.Error(
                                MeasurementStatus.FAILED_CAMERA_UNAVAILABLE,
                                "Camera frame stream was interrupted. Please close other apps and retry."
                            )
                        )
                        close()
                    }
                    break
                }
            }
        }

        thermalAndMotionMonitor.startMotionListening { motion ->
            if (!stopped.get()) {
                trySend(CameraStreamEvent.MotionObserved(motion))
            }
        }

        providerFuture.addListener({
            if (stopped.get()) return@addListener
            try {
                val cameraProvider = providerFuture.get()
                activeProvider = cameraProvider
                cameraProvider.unbindAll()

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()

                val imageAnalysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                activeImageAnalysis = imageAnalysis

                imageAnalysis.setAnalyzer(executor) { imageProxy ->
                    try {
                        if (!stopped.get()) {
                            lastFrameAtMs.set(SystemClock.elapsedRealtime())
                            val extracted = roiExtractor.extract(imageProxy)
                            if (extracted != null) {
                                trySend(
                                    CameraStreamEvent.SampleCaptured(
                                        sample = extracted.sample,
                                        evaluation = extracted.evaluation
                                    )
                                )
                            }
                        }
                    } catch (ex: Exception) {
                        logger.w("CameraXPpgController", "Frame extraction error", ex)
                    } finally {
                        imageProxy.close()
                    }
                }

                val useCases = mutableListOf<UseCase>(imageAnalysis)
                if (previewView != null) {
                    val preview = Preview.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }
                    useCases.add(0, preview)
                }

                val sessionBuilder = SessionConfig.Builder(useCases)
                capabilityDetector.findPreferredFpsRange()?.let { fpsRange ->
                    sessionBuilder.setFrameRateRange(fpsRange)
                }
                if (capabilityDetector.supportsManualFocusOff()) {
                    // Disable continuous autofocus hunting while fingertip touches lens
                    sessionBuilder.camera2Interop {
                        setCaptureRequestOption(
                            CaptureRequest.CONTROL_AF_MODE,
                            CameraMetadata.CONTROL_AF_MODE_OFF
                        )
                    }
                }

                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    sessionBuilder.build()
                )
                activeCamera = camera

                val stateObserver = Observer<CameraState> { camState ->
                    val err = camState.error ?: return@Observer
                    if (stopped.compareAndSet(false, true)) {
                        logger.w("CameraXPpgController", "Mid-session CameraState error code=${err.code}")
                        releaseHardwareInternal()
                        val msg = when (err.code) {
                            CameraState.ERROR_CAMERA_IN_USE,
                            CameraState.ERROR_MAX_CAMERAS_IN_USE ->
                                "Camera was interrupted by another app or incoming call."
                            CameraState.ERROR_CAMERA_DISABLED,
                            CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED ->
                                "Camera access is currently disabled by system policy."
                            else -> "Camera encountered a hardware interruption."
                        }
                        trySend(CameraStreamEvent.Error(MeasurementStatus.FAILED_CAMERA_UNAVAILABLE, msg))
                        close()
                    }
                }
                cameraStateObserver = stateObserver
                camera.cameraInfo.cameraState.observe(lifecycleOwner, stateObserver)

                if (!camera.cameraInfo.hasFlashUnit()) {
                    if (stopped.compareAndSet(false, true)) {
                        releaseHardwareInternal()
                        trySend(
                            CameraStreamEvent.Error(
                                MeasurementStatus.FAILED_TORCH_UNAVAILABLE,
                                "Rear flashlight unit is unavailable."
                            )
                        )
                        close()
                    }
                    return@addListener
                }

                val torchFuture = camera.cameraControl.enableTorch(true)
                torchFuture.addListener({
                    try {
                        torchFuture.get()
                        if (!stopped.get()) {
                            torchActiveAtMs.set(SystemClock.elapsedRealtime())
                            trySend(CameraStreamEvent.ReadyAndTorchActive)
                        }
                    } catch (torchEx: Exception) {
                        logger.e("CameraXPpgController", "Torch activation failed", torchEx)
                        if (stopped.compareAndSet(false, true)) {
                            releaseHardwareInternal()
                            trySend(
                                CameraStreamEvent.Error(
                                    MeasurementStatus.FAILED_TORCH_UNAVAILABLE,
                                    "Could not activate the flashlight. Close any other camera/torch app and retry."
                                )
                            )
                            close()
                        }
                    }
                }, mainExecutor)
            } catch (secEx: SecurityException) {
                logger.e("CameraXPpgController", "Camera permission revoked", secEx)
                if (stopped.compareAndSet(false, true)) {
                    releaseHardwareInternal()
                    trySend(
                        CameraStreamEvent.Error(
                            MeasurementStatus.FAILED_PERMISSION_DENIED,
                            "Camera permission is required to measure pulse."
                        )
                    )
                    close()
                }
            } catch (ex: Exception) {
                logger.e("CameraXPpgController", "Failed binding CameraX use cases", ex)
                if (stopped.compareAndSet(false, true)) {
                    releaseHardwareInternal()
                    trySend(
                        CameraStreamEvent.Error(
                            MeasurementStatus.FAILED_CAMERA_UNAVAILABLE,
                            "Camera could not be initialized (it may be in use by another app)."
                        )
                    )
                    close()
                }
            }
        }, mainExecutor)

        awaitClose {
            stopped.set(true)
            watchdogJob.cancel()
            releaseHardwareInternal()
        }
    }

    override fun stopSession() {
        releaseHardwareInternal()
    }

    private fun releaseHardwareInternal() {
        thermalAndMotionMonitor.stopMotionListening()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val cam = activeCamera
        val provider = activeProvider
        val analysis = activeImageAnalysis
        val owner = lifecycleOwnerRef
        val observer = lifecycleObserver
        val stateObs = cameraStateObserver

        activeCamera = null
        activeProvider = null
        activeImageAnalysis = null
        lifecycleOwnerRef = null
        lifecycleObserver = null
        cameraStateObserver = null

        analysis?.clearAnalyzer()

        mainExecutor.execute {
            try {
                if (cam != null && stateObs != null) {
                    cam.cameraInfo.cameraState.removeObserver(stateObs)
                }
                if (owner != null && observer != null) {
                    owner.lifecycle.removeObserver(observer)
                }
                cam?.cameraControl?.enableTorch(false)
                provider?.unbindAll()
            } catch (ex: Exception) {
                logger.w("CameraXPpgController", "Error releasing camera/torch", ex)
            }
        }

        analysisExecutor?.shutdownNow()
        analysisExecutor = null
    }

    companion object {
        const val MAX_CONTINUOUS_TORCH_SECONDS = 45
    }
}
