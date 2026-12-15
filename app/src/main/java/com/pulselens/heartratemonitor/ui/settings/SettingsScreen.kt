package com.pulselens.heartratemonitor.ui.settings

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulselens.heartratemonitor.BuildConfig
import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import com.pulselens.heartratemonitor.ui.components.PulseCard
import com.pulselens.heartratemonitor.ui.components.WellnessNoticeBanner
import com.pulselens.heartratemonitor.ui.theme.PulseSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings, Privacy & Safety") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(PulseSpacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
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
                Text("Measurement Window", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Longer windows help stabilize estimates; shorter windows reduce flashlight warmth.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm)) {
                    UserPreferences.SUPPORTED_DURATIONS.forEach { seconds ->
                        FilterChip(
                            selected = prefs.measurementDurationSeconds == seconds,
                            onClick = { viewModel.setDurationSeconds(seconds) },
                            label = { Text("${seconds}s") }
                        )
                    }
                }
            }

            PulseCard {
                Text("Appearance Theme", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            PulseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Haptic Capture Cues", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Gentle vibration cue when finger lock-on starts and when capture completes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.hapticPulseFeedback,
                        onCheckedChange = viewModel::setHapticFeedback,
                        modifier = Modifier.testTag("haptic_feedback_switch")
                    )
                }
            }

            PulseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live Optical Diagnostics", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Displays selected RGB channel and effective FPS on-screen during capture. Does not save raw camera images.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.diagnosticOverlayEnabled,
                        onCheckedChange = viewModel::setDiagnosticOverlay,
                        modifier = Modifier.testTag("diagnostic_overlay_switch")
                    )
                }
            }

            PulseCard {
                Text("Privacy & Data Storage", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                Text(
                    text = "• Stored locally: Only BPM estimates you choose to save, timestamps, duration, quality category, and engine version in an on-device Room database.\n• Never stored or uploaded: Raw camera images, video frames, and personal identity information are never uploaded and raw frames are discarded immediately after measurement.\n• Network access: This MVP does not declare android.permission.INTERNET and includes zero analytics SDKs.\n• Deletion control: Delete individual items or clear all history anytime in Measurement History.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PulseCard {
                Text("Safety, Intended Use & Limitations", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                Text(
                    text = "• Educational and general wellness estimation only; not a medical device.\n• Does not measure ECG, diagnose cardiac conditions, detect heart attacks, detect arrhythmias, measure blood pressure, or measure SpO₂.\n• May produce unavailable or inaccurate readings across hardware, lighting, temperature, motion, or perfusion differences.\n• Stop immediately if the flashlight feels warm or uncomfortable. Seek qualified medical care for concerning symptoms.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            state.capabilities?.let { caps ->
                PulseCard {
                    Text("Device Hardware & Build Info", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    Text(
                        text = "App version: ${BuildConfig.VERSION_NAME}\nDevice: ${caps.deviceModel} (API ${caps.androidApiLevel})\nRear camera: ${if (caps.hasRearCamera) "Detected" else "Unavailable"}\nFlash unit: ${if (caps.hasFlashUnit) "Detected" else "Unavailable"}\nSupported FPS ranges: ${caps.supportedFpsRangesLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            WellnessNoticeBanner(
                text = "No clinical accuracy claim is made without independent controlled validation against a medical reference instrument."
            )
            }
        }
    }
}
