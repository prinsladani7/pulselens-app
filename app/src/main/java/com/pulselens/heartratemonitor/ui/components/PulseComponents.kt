package com.pulselens.heartratemonitor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import com.pulselens.heartratemonitor.ui.theme.LocalSemanticStatusColors
import com.pulselens.heartratemonitor.ui.theme.PulseSpacing

@Composable
fun PulseCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val statusColors = LocalSemanticStatusColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PulseSpacing.cardCorner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColors.borderHairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(PulseSpacing.lg),
            content = content
        )
    }
}

@Composable
fun PulsePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = PulseSpacing.minTouchTarget),
        shape = RoundedCornerShape(PulseSpacing.buttonCorner),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun PulseSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = PulseSpacing.minTouchTarget),
        shape = RoundedCornerShape(PulseSpacing.buttonCorner)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun SignalQualityBadge(
    quality: SignalQualityCategory,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalSemanticStatusColors.current
    val (bg, fg, label) = when (quality) {
        SignalQualityCategory.GOOD -> Triple(statusColors.goodContainer, statusColors.goodContent, "Signal Quality: Good")
        SignalQualityCategory.FAIR -> Triple(statusColors.fairContainer, statusColors.fairContent, "Signal Quality: Fair")
        SignalQualityCategory.POOR -> Triple(statusColors.poorContainer, statusColors.poorContent, "Signal Quality: Poor")
    }
    Surface(
        modifier = modifier.semantics { contentDescription = label },
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun WellnessNoticeBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(PulseSpacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(PulseSpacing.sm))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PpgWaveformCanvas(
    points: List<Float>,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalSemanticStatusColors.current
    val description = if (points.isEmpty()) {
        "Live optical waveform waiting for steady fingertip signal"
    } else {
        "Live optical pulse waveform showing ${points.size} recent samples"
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, statusColors.borderHairline)
    ) {
        Canvas(modifier = Modifier.padding(PulseSpacing.md)) {
            val w = size.width
            val h = size.height
            val midY = h / 2f

            // Subtle reference gridlines
            drawLine(
                color = statusColors.waveformGrid,
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 1.dp.toPx()
            )
            drawLine(
                color = statusColors.waveformGrid.copy(alpha = 0.6f),
                start = Offset(0f, h * 0.25f),
                end = Offset(w, h * 0.25f),
                strokeWidth = 0.8.dp.toPx()
            )
            drawLine(
                color = statusColors.waveformGrid.copy(alpha = 0.6f),
                start = Offset(0f, h * 0.75f),
                end = Offset(w, h * 0.75f),
                strokeWidth = 0.8.dp.toPx()
            )

            if (points.size >= 2) {
                val path = Path()
                val fillPath = Path()
                val stepX = w / (points.size - 1).coerceAtLeast(1)
                var lastX = 0f
                points.forEachIndexed { index, raw ->
                    val clamped = raw.coerceIn(-1f, 1f)
                    val x = index * stepX
                    val y = midY - clamped * (h * 0.42f)
                    if (index == 0) {
                        path.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        path.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    lastX = x
                }
                fillPath.lineTo(lastX, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            statusColors.waveformLine.copy(alpha = 0.22f),
                            Color.Transparent
                        )
                    )
                )
                drawPath(
                    path = path,
                    color = statusColors.waveformLine,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}
