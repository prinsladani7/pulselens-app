package com.pulselens.heartratemonitor.ui.preparation

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulselens.heartratemonitor.ui.components.PulseCard
import com.pulselens.heartratemonitor.ui.components.PulsePrimaryButton
import com.pulselens.heartratemonitor.ui.components.PulseSecondaryButton
import com.pulselens.heartratemonitor.ui.components.WellnessNoticeBanner
import com.pulselens.heartratemonitor.ui.theme.LocalSemanticStatusColors
import com.pulselens.heartratemonitor.ui.theme.PulseSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreparationScreen(
    onBack: () -> Unit,
    onBeginMeasurement: () -> Unit,
    viewModel: PreparationViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var askedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        askedOnce = true
        val permanentlyDenied = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        viewModel.updatePermissionState(granted, permanentlyDenied)
    }

    fun syncPermissionStatus() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val permanentlyDenied = !granted && askedOnce && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        viewModel.updatePermissionState(granted, permanentlyDenied)
    }

    LaunchedEffect(Unit) {
        syncPermissionStatus()
    }

    LifecycleResumeEffect(Unit) {
        syncPermissionStatus()
        viewModel.refreshCapabilities()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Prepare Measurement") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(PulseSpacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Dashboard"
                        )
                    }
                }
            )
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
                    .padding(horizontal = PulseSpacing.lg, vertical = PulseSpacing.md)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.lg)
            ) {
            PulseCard {
                Text(
                    text = "Finger Placement Guide",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                FingerPlacementDiagram()
                Spacer(modifier = Modifier.height(PulseSpacing.md))
                val instructions = listOf(
                    "Sit comfortably and keep your hand relaxed.",
                    "Use the rear camera on the back of your phone.",
                    "Gently cover both the camera lens and flashlight with a fingertip.",
                    "Do not press excessively — hard pressure restricts blood flow.",
                    "Keep the phone and finger stationary for ${state.configuredDurationSeconds} seconds.",
                    "Stop immediately if your fingertip feels uncomfortable or excessively warm."
                )
                instructions.forEach { step ->
                    Text(
                        text = "• $step",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }

            PulseCard {
                Text(
                    text = "Device & Permission Readiness",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(PulseSpacing.sm))

                if (state.isCheckingHardware) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(PulseSpacing.sm))
                        Text("Checking rear camera and flashlight...")
                    }
                } else {
                    val caps = state.capabilities
                    ReadinessRow(
                        label = "Rear camera",
                        ok = caps?.hasRearCamera == true,
                        detail = if (caps?.hasRearCamera == true) "Available (${caps.deviceModel})" else "Not detected"
                    )
                    ReadinessRow(
                        label = "Rear flashlight / torch",
                        ok = caps?.hasFlashUnit == true,
                        detail = if (caps?.hasFlashUnit == true) "Available" else "Required flash hardware missing"
                    )
                    ReadinessRow(
                        label = "Camera permission",
                        ok = state.hasCameraPermission,
                        detail = if (state.hasCameraPermission) {
                            "Granted (used solely for local optical capture)"
                        } else {
                            "Required to read optical brightness changes"
                        }
                    )
                }
            }

            val caps = state.capabilities
            when {
                caps != null && !caps.isSupportedForPpg -> {
                    WellnessNoticeBanner(
                        text = "Measurement is not supported on this device because a rear camera with a flashlight unit could not be found."
                    )
                    PulseSecondaryButton(text = "Return to Dashboard", onClick = onBack)
                }

                !state.hasCameraPermission -> {
                    WellnessNoticeBanner(
                        text = "Camera permission is used strictly in memory to illuminate your fingertip and measure pulse-related color changes. No photos or videos are saved or uploaded."
                    )
                    if (state.permissionPermanentlyDenied) {
                        PulsePrimaryButton(
                            text = "Open App Settings to Grant Camera",
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            }
                        )
                    } else {
                        PulsePrimaryButton(
                            text = "Grant Camera Permission",
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }
                        )
                    }
                }

                else -> {
                    PulsePrimaryButton(
                        text = "Begin ${state.configuredDurationSeconds}s Capture",
                        onClick = onBeginMeasurement,
                        enabled = state.canStartMeasurement,
                        modifier = Modifier.testTag("begin_capture_button")
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun ReadinessRow(
    label: String,
    ok: Boolean,
    detail: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(PulseSpacing.sm))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FingerPlacementDiagram() {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outline
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val statusColors = LocalSemanticStatusColors.current

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .semantics {
                contentDescription = "Diagram showing a fingertip resting gently over both the rear phone camera lens and flash LED"
            }
    ) {
        val w = size.width
        val h = size.height

        // Rear phone body outline
        val phoneW = w * 0.42f
        val phoneH = h * 0.88f
        val phoneLeft = w * 0.14f
        val phoneTop = h * 0.06f

        drawRoundRect(
            color = surfaceVariant,
            topLeft = Offset(phoneLeft, phoneTop),
            size = Size(phoneW, phoneH),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
        )
        drawRoundRect(
            color = outline,
            topLeft = Offset(phoneLeft, phoneTop),
            size = Size(phoneW, phoneH),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Camera lens + Flash LED inside camera island
        val lensCenter = Offset(phoneLeft + phoneW * 0.30f, phoneTop + phoneH * 0.30f)
        val flashCenter = Offset(phoneLeft + phoneW * 0.56f, phoneTop + phoneH * 0.30f)

        drawCircle(color = statusColors.cameraLensSurface, radius = 12.dp.toPx(), center = lensCenter)
        drawCircle(color = statusColors.flashLedAmber, radius = 7.dp.toPx(), center = flashCenter)

        // Fingertip overlay covering both lens & flash gently
        drawRoundRect(
            color = secondary.copy(alpha = 0.28f),
            topLeft = Offset(lensCenter.x - 18.dp.toPx(), lensCenter.y - 16.dp.toPx()),
            size = Size(82.dp.toPx(), 36.dp.toPx()),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
        )
        drawRoundRect(
            color = primary,
            topLeft = Offset(lensCenter.x - 18.dp.toPx(), lensCenter.y - 16.dp.toPx()),
            size = Size(82.dp.toPx(), 36.dp.toPx()),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}
