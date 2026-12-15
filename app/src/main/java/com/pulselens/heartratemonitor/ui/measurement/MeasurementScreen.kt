package com.pulselens.heartratemonitor.ui.measurement

import android.animation.ValueAnimator
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulselens.heartratemonitor.ui.components.PpgWaveformCanvas
import com.pulselens.heartratemonitor.ui.components.PulseCard
import com.pulselens.heartratemonitor.ui.components.PulsePrimaryButton
import com.pulselens.heartratemonitor.ui.components.PulseSecondaryButton
import com.pulselens.heartratemonitor.ui.components.SignalQualityBadge
import com.pulselens.heartratemonitor.ui.components.WellnessNoticeBanner
import com.pulselens.heartratemonitor.ui.theme.LocalSemanticStatusColors
import com.pulselens.heartratemonitor.ui.theme.PulseSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementScreen(
    onMeasurementCompleted: (String) -> Unit,
    onCancelled: () -> Unit,
    viewModel: MeasurementViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusColors = LocalSemanticStatusColors.current

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val isCapturing = state.phase == MeasurementPhase.INITIALIZING ||
        state.phase == MeasurementPhase.WAITING_FOR_FINGER ||
        state.phase == MeasurementPhase.STABILIZING ||
        state.phase == MeasurementPhase.VALIDATING

    DisposableEffect(view, isCapturing) {
        view.keepScreenOn = isCapturing
        onDispose {
            view.keepScreenOn = false
        }
    }

    LaunchedEffect(lifecycleOwner) {
        viewModel.startCapture(lifecycleOwner, previewView)
    }

    LaunchedEffect(state.phase, state.hapticFeedbackEnabled) {
        if (state.hapticFeedbackEnabled &&
            (state.phase == MeasurementPhase.STABILIZING || state.phase == MeasurementPhase.COMPLETED)
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(state.phase, state.completedSessionId) {
        if (state.phase == MeasurementPhase.COMPLETED && state.completedSessionId != null) {
            onMeasurementCompleted(state.completedSessionId!!)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.cancelMeasurement()
        }
    }

    val animationsEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val pulseTransition = rememberInfiniteTransition(label = "pulseIcon")
    val animatedScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val pulseScale = if (animationsEnabled) animatedScale else 1f

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Measuring Heart Rate") },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.cancelMeasurement()
                            onCancelled()
                        },
                        modifier = Modifier
                            .size(PulseSpacing.minTouchTarget)
                            .testTag("close_measurement_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cancel Measurement"
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (isCapturing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = PulseSpacing.lg, vertical = PulseSpacing.md),
                    contentAlignment = Alignment.Center
                ) {
                    PulseSecondaryButton(
                        text = "Cancel Measurement",
                        onClick = {
                            viewModel.cancelMeasurement()
                            onCancelled()
                        },
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .testTag("cancel_measurement_button")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PulseSpacing.lg, vertical = PulseSpacing.md),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.md)
            ) {
                if (state.phase == MeasurementPhase.FAILED) {
                    PulseCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(PulseSpacing.sm))
                            Text(
                                text = "Measurement Could Not Be Completed",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        if (state.failureStatusLabel != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Status: ${state.failureStatusLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(modifier = Modifier.height(PulseSpacing.md))
                        Text(
                            text = state.failureMessage ?: "Optical signal quality was insufficient to produce a valid estimate.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(PulseSpacing.sm))
                        SignalQualityBadge(quality = state.quality)
                    }

                    PulsePrimaryButton(
                        text = "Retry Measurement",
                        onClick = { viewModel.retryCapture(lifecycleOwner, previewView) },
                        modifier = Modifier.testTag("retry_measurement_button")
                    )
                    PulseSecondaryButton(
                        text = "Return to Dashboard",
                        onClick = onCancelled,
                        modifier = Modifier.testTag("return_dashboard_button")
                    )
                    return@Column
                }

                if (state.phase == MeasurementPhase.CANCELLED) {
                    PulseCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.PauseCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(PulseSpacing.sm))
                            Text(
                                text = "Measurement Paused",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Spacer(modifier = Modifier.height(PulseSpacing.sm))
                        Text(
                            text = "The camera and flashlight were turned off automatically when the session stopped or moved to the background.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    PulsePrimaryButton(
                        text = "Retry Measurement",
                        onClick = { viewModel.retryCapture(lifecycleOwner, previewView) },
                        modifier = Modifier.testTag("retry_cancelled_measurement_button")
                    )
                    PulseSecondaryButton(
                        text = "Return to Dashboard",
                        onClick = onCancelled,
                        modifier = Modifier.testTag("return_dashboard_cancelled_button")
                    )
                    return@Column
                }

                // Camera coverage preview + status header
                PulseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.md)
                    ) {
                        Surface(
                            modifier = Modifier.size(72.dp),
                            shape = CircleShape,
                            border = BorderStroke(2.dp, statusColors.borderHairline)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AndroidView(
                                    factory = { previewView },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .size(24.dp)
                                        .scale(if (state.phase == MeasurementPhase.STABILIZING) pulseScale else 1f)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.cameraStatusText,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${state.elapsedSeconds}s / ${state.targetDurationSeconds}s",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SignalQualityBadge(quality = state.quality)
                        }
                    }

                    Spacer(modifier = Modifier.height(PulseSpacing.md))
                    LinearProgressIndicator(
                        progress = { state.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                }

                // Guidance banner (never show unvalidated live BPM as a reliable final result)
                PulseCard {
                    Text(
                        text = when (state.phase) {
                            MeasurementPhase.INITIALIZING -> "Preparing Optical Sensor"
                            MeasurementPhase.VALIDATING -> "Finalizing & Cross-Checking Estimate"
                            else -> "Calculating steady pulse estimate..."
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = state.guidanceMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )

                    if (state.phase == MeasurementPhase.VALIDATING || state.phase == MeasurementPhase.INITIALIZING) {
                        Spacer(modifier = Modifier.height(PulseSpacing.sm))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(PulseSpacing.sm))
                            Text(
                                text = if (state.phase == MeasurementPhase.INITIALIZING) {
                                    "Starting rear camera and flashlight..."
                                } else {
                                    "Running FFT & time-domain cross-check..."
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                PpgWaveformCanvas(points = state.waveformPoints)

                if (state.showDiagnosticOverlay) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(PulseSpacing.md)) {
                            Text(
                                text = "Developer Optical Diagnostics (In-Memory Only)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Channel: ${state.selectedChannel?.label ?: "Evaluating"} • FPS: ${"%.1f".format(state.effectiveFps)} • Rolling est (unvalidated): ${state.preliminaryBpm?.toString() ?: "--"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                WellnessNoticeBanner(
                    text = "Keep your finger relaxed. Stop immediately if the flashlight feels warm or uncomfortable."
                )
            }
        }
    }
}
