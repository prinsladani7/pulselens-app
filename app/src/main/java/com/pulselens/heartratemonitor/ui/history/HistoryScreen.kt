package com.pulselens.heartratemonitor.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.ui.components.PulseCard
import com.pulselens.heartratemonitor.ui.components.PulsePrimaryButton
import com.pulselens.heartratemonitor.ui.components.SignalQualityBadge
import com.pulselens.heartratemonitor.ui.components.WellnessNoticeBanner
import com.pulselens.heartratemonitor.ui.theme.LocalSemanticStatusColors
import com.pulselens.heartratemonitor.ui.theme.PulseSpacing
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onStartMeasurement: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Measurement History") },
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
                },
                actions = {
                    if (state.measurements.isNotEmpty()) {
                        IconButton(
                            onClick = viewModel::requestClearAll,
                            modifier = Modifier.size(PulseSpacing.minTouchTarget)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear all records"
                            )
                        }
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
                    modifier = Modifier.semantics { contentDescription = "Loading history" }
                )
            }
            return@Scaffold
        }

        if (state.measurements.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(PulseSpacing.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.errorMessage != null) {
                    WellnessNoticeBanner(text = state.errorMessage!!)
                    Spacer(modifier = Modifier.height(PulseSpacing.lg))
                }
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(PulseSpacing.md))
                Text(
                    text = "No Saved Measurements Yet",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(PulseSpacing.sm))
                Text(
                    text = "Completed and saved pulse checks will appear here with trend history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(PulseSpacing.xl))
                PulsePrimaryButton(
                    text = "Take First Measurement",
                    onClick = onStartMeasurement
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = PulseSpacing.lg, vertical = PulseSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.md)
            ) {
                if (state.errorMessage != null) {
                    item {
                        WellnessNoticeBanner(text = state.errorMessage!!)
                    }
                }

                item {
                    HistoryTrendChartCard(measurements = state.measurements)
                }

                items(state.measurements, key = { it.id }) { item ->
                    HistoryMeasurementRow(
                        measurement = item,
                        onClick = { viewModel.selectMeasurement(item) },
                        onDeleteClick = { viewModel.requestDelete(item) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(PulseSpacing.md))
                }
            }
        }
    }

    // Detail Modal (hidden while delete confirmation dialog is active to avoid stacked dialogs)
    if (state.pendingDeleteRecord == null) {
        state.selectedMeasurement?.let { detail ->
            val dateText = remember(detail.measuredAtMillis) {
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(Date(detail.measuredAtMillis))
            }
            AlertDialog(
                onDismissRequest = viewModel::dismissDetails,
            title = {
                Text(
                    text = detail.bpm?.let { "Estimated $it BPM" } ?: "Measurement Details"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Captured: $dateText")
                    Text("Duration: ${detail.durationSeconds} seconds")
                    Text("Quality: ${detail.quality.displayName}")
                    Text("Status: ${detail.status.displayLabel}")
                    if (detail.selectedChannel != null) {
                        Text("Channel: ${detail.selectedChannel}")
                    }
                    if (detail.effectiveFps != null && detail.effectiveFps > 0.0) {
                        Text("Frame rate: ${"%.1f".format(detail.effectiveFps)} FPS")
                    }
                    Text("Engine: ${detail.algorithmVersion}")
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDetails) {
                    Text("Close")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.requestDelete(detail) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        )
        }
    }

    // Single Record Confirmation
    state.pendingDeleteRecord?.let { target ->
        AlertDialog(
            onDismissRequest = viewModel::cancelDelete,
            title = { Text("Delete Measurement?") },
            text = {
                Text(
                    "Remove this ${target.bpm?.let { "$it BPM " } ?: ""}record permanently from your local history?"
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteSelected) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDelete) {
                    Text("Cancel")
                }
            }
        )
    }

    // Clear All Confirmation
    if (state.showClearAllConfirmation) {
        AlertDialog(
            onDismissRequest = viewModel::cancelClearAll,
            title = { Text("Clear All History?") },
            text = {
                Text("This permanently deletes all ${state.measurements.size} saved measurements stored on this device. This action cannot be undone.")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmClearAll) {
                    Text("Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelClearAll) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HistoryTrendChartCard(measurements: List<HeartRateMeasurement>) {
    val validOrdered = measurements.filter { it.bpm != null }.reversed()
    val statusColors = LocalSemanticStatusColors.current
    val primaryColor = MaterialTheme.colorScheme.primary

    PulseCard {
        Text(
            text = "Recent Trend (${validOrdered.size} saved)",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(PulseSpacing.sm))

        if (validOrdered.size < 2) {
            Text(
                text = "Save at least 2 measurements to plot a trend chart.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@PulseCard
        }

        val minBpm = validOrdered.minOf { it.bpm!! }
        val maxBpm = validOrdered.maxOf { it.bpm!! }
        val avgBpm = validOrdered.map { it.bpm!! }.average().roundToInt()
        val lowBound = (minBpm - 10).coerceAtLeast(30)
        val highBound = (maxBpm + 10).coerceAtLeast(lowBound + 20)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .semantics {
                    contentDescription = "Heart rate trend chart across ${validOrdered.size} measurements, ranging from $minBpm to $maxBpm BPM, average $avgBpm BPM"
                }
        ) {
            val w = size.width
            val h = size.height
            val pad = 12.dp.toPx()
            val usableW = (w - 2 * pad).coerceAtLeast(1f)
            val usableH = (h - 2 * pad).coerceAtLeast(1f)

            drawLine(
                color = statusColors.waveformGrid,
                start = Offset(pad, h * 0.5f),
                end = Offset(w - pad, h * 0.5f),
                strokeWidth = 1.dp.toPx()
            )

            val path = Path()
            val coords = validOrdered.mapIndexed { idx, m ->
                val x = pad + (idx.toFloat() / (validOrdered.size - 1)) * usableW
                val norm = ((m.bpm!! - lowBound).toFloat() / (highBound - lowBound).toFloat()).coerceIn(0f, 1f)
                val y = pad + (1f - norm) * usableH
                Offset(x, y)
            }

            coords.forEachIndexed { idx, pt ->
                if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }

            drawPath(
                path = path,
                color = primaryColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = primaryColor, radius = 4.dp.toPx(), center = pt)
            }
        }

        Spacer(modifier = Modifier.height(PulseSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Min: $minBpm BPM", style = MaterialTheme.typography.labelMedium)
            Text("Avg: $avgBpm BPM", style = MaterialTheme.typography.labelMedium)
            Text("Max: $maxBpm BPM", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun HistoryMeasurementRow(
    measurement: HeartRateMeasurement,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val dateText = remember(measurement.measuredAtMillis) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(measurement.measuredAtMillis))
    }

    PulseCard(
        modifier = Modifier
            .testTag("history_item_${measurement.id}")
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = measurement.bpm?.let { "$it BPM" } ?: "Unavailable",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$dateText • ${measurement.durationSeconds}s",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                SignalQualityBadge(quality = measurement.quality)
            }
            Spacer(modifier = Modifier.width(PulseSpacing.sm))
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(PulseSpacing.minTouchTarget)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete measurement",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
