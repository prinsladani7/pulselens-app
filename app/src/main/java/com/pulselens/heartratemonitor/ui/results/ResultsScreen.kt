package com.pulselens.heartratemonitor.ui.results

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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulselens.heartratemonitor.ui.components.PulseCard
import com.pulselens.heartratemonitor.ui.components.PulsePrimaryButton
import com.pulselens.heartratemonitor.ui.components.PulseSecondaryButton
import com.pulselens.heartratemonitor.ui.components.SignalQualityBadge
import com.pulselens.heartratemonitor.ui.components.WellnessNoticeBanner
import com.pulselens.heartratemonitor.ui.theme.PulseSpacing
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    onRetryMeasurement: () -> Unit,
    onReturnToDashboard: () -> Unit,
    viewModel: ResultsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Measurement Result") })
        }
    ) { innerPadding ->
        if (session == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(PulseSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.lg)
            ) {
                WellnessNoticeBanner("No measurement session data is currently loaded.")
                PulsePrimaryButton(text = "Start New Measurement", onClick = onRetryMeasurement)
                PulseSecondaryButton(text = "Return to Dashboard", onClick = onReturnToDashboard)
            }
            return@Scaffold
        }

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
                if (session.isValid && session.estimatedBpm != null) {
                    Text(
                        text = "Estimated Heart Rate",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm)
                    ) {
                        Text(
                            text = "${session.estimatedBpm}",
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "BPM",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.sm))
                        Text(
                            text = "Measurement Unavailable",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(PulseSpacing.sm))
                    Text(
                        text = session.failureGuidance ?: "Optical signal quality was insufficient to estimate heart rate.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                Spacer(modifier = Modifier.height(PulseSpacing.md))
                SignalQualityBadge(quality = session.quality)
            }

            PulseCard {
                Text(
                    text = "Session Details",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                val formattedDate = remember(session.measuredAtMillis) {
                    DateFormat.getDateTimeInstance(
                        DateFormat.MEDIUM,
                        DateFormat.SHORT
                    ).format(Date(session.measuredAtMillis))
                }

                DetailLine("Captured at", formattedDate)
                DetailLine("Window duration", "${session.durationSeconds} seconds")
                DetailLine("Status", session.status.displayLabel)
                DetailLine("Signal quality", session.quality.displayName)
                if (session.selectedChannel != null) {
                    DetailLine("Optical channel used", session.selectedChannel)
                }
                if (session.effectiveFps != null && session.effectiveFps > 0.0) {
                    DetailLine("Measured frame rate", "${"%.1f".format(session.effectiveFps)} FPS")
                }
                if (session.fftBpm != null && session.timeDomainBpm != null) {
                    DetailLine(
                        "Dual-method cross-check",
                        "FFT ${"%.1f".format(session.fftBpm)} / IBI ${"%.1f".format(session.timeDomainBpm)} BPM"
                    )
                }
                DetailLine("Engine version", session.algorithmVersion)
            }

            if (state.saveError != null) {
                WellnessNoticeBanner(text = state.saveError!!)
            }

            if (session.isValid) {
                if (state.isSaved) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.sm))
                        Text(
                            text = "Saved to local measurement history.",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    PulsePrimaryButton(
                        text = if (state.isSaving) "Saving..." else "Save Measurement",
                        onClick = viewModel::saveCurrentMeasurement,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag("save_measurement_button")
                    )
                }
            }

            PulseSecondaryButton(
                text = "Retry Measurement",
                onClick = onRetryMeasurement,
                modifier = Modifier.testTag("retry_measurement_result_button")
            )

            PulseSecondaryButton(
                text = "Return to Dashboard",
                onClick = onReturnToDashboard,
                modifier = Modifier.testTag("return_dashboard_result_button")
            )

            WellnessNoticeBanner(
                text = "This is an educational wellness estimate only. It does not indicate whether a heart rate is medically normal or abnormal and cannot diagnose cardiac conditions."
            )
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
