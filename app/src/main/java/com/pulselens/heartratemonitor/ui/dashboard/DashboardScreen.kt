package com.pulselens.heartratemonitor.ui.dashboard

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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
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
fun DashboardScreen(
    onStartMeasurement: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.sm))
                        Column {
                            Text(
                                text = "PulseLens",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Optical Wellness Monitor",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.size(PulseSpacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = "Measurement History"
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(PulseSpacing.minTouchTarget)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings and About"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.semantics { contentDescription = "Loading dashboard" }
                )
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
                if (state.databaseError != null) {
                    WellnessNoticeBanner(text = state.databaseError!!)
                }

                LatestMeasurementCard(latest = state.latestMeasurement)

                if (state.previousMeasurement != null) {
                    PreviousMeasurementCard(previous = state.previousMeasurement!!)
                }

                PulsePrimaryButton(
                    text = "Start Measurement (${state.configuredDurationSeconds}s)",
                    onClick = onStartMeasurement,
                    modifier = Modifier.testTag("start_measurement_button")
                )

                PulseSecondaryButton(
                    text = if (state.totalSavedCount > 0) {
                        "View Measurement History (${state.totalSavedCount})"
                    } else {
                        "View Measurement History"
                    },
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("view_history_button")
                )

            PulseCard {
                Text(
                    text = "Quick Guide",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                Text(
                    text = "1. Sit comfortably with a relaxed hand.\n2. Gently cover both the rear camera lens and flashlight with your fingertip.\n3. Avoid pressing hard or moving during the ${state.configuredDurationSeconds}-second optical capture.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PulseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(PulseSpacing.sm))
                    Text(
                        text = "On-Device Privacy",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(modifier = Modifier.height(PulseSpacing.xs))
                Text(
                    text = "Zero internet permission, zero account required, and raw camera frames are discarded immediately after processing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            WellnessNoticeBanner(
                text = "Educational and general wellness estimation only. Not a medical device or clinical diagnostic tool."
            )

                Spacer(modifier = Modifier.height(PulseSpacing.sm))
            }
        }
    }
}

@Composable
private fun LatestMeasurementCard(latest: HeartRateMeasurement?) {
    PulseCard {
        Text(
            text = "Latest Estimated Heart Rate",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        if (latest == null || latest.bpm == null) {
            Text(
                text = "— BPM",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(PulseSpacing.xs))
            Text(
                text = "No saved measurements yet. Start a measurement when ready.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(PulseSpacing.sm)
            ) {
                Text(
                    text = "${latest.bpm}",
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
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            SignalQualityBadge(quality = latest.quality)
            Spacer(modifier = Modifier.height(PulseSpacing.sm))
            val formattedTime = remember(latest.measuredAtMillis) {
                DateFormat.getDateTimeInstance(
                    DateFormat.MEDIUM,
                    DateFormat.SHORT
                ).format(Date(latest.measuredAtMillis))
            }
            Text(
                text = "Captured $formattedTime • ${latest.durationSeconds}s window",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PreviousMeasurementCard(previous: HeartRateMeasurement) {
    PulseCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Previous Reading",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val formattedTime = remember(previous.measuredAtMillis) {
                    DateFormat.getDateTimeInstance(
                        DateFormat.SHORT,
                        DateFormat.SHORT
                    ).format(Date(previous.measuredAtMillis))
                }
                Text(
                    text = "$formattedTime • ${previous.quality.displayName} quality",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = previous.bpm?.let { "$it BPM" } ?: "Unavailable",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
