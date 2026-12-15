package com.pulselens.heartratemonitor.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Brand & surface palette — calm optical-wellness teal + arterial coral accents
val TealPrimaryLight = Color(0xFF0F766E)
val TealOnPrimaryLight = Color(0xFFFFFFFF)
val TealContainerLight = Color(0xFFCCFBF1)
val TealOnContainerLight = Color(0xFF042F2E)

val PulseCoralLight = Color(0xFFB91C1C)
val PulseCoralOnLight = Color(0xFFFFFFFF)
val PulseCoralContainerLight = Color(0xFFFEE2E2)
val PulseCoralOnContainerLight = Color(0xFF450A0A)

val BackgroundLight = Color(0xFFF6F8FA)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEAF0F4)
val OutlineLight = Color(0xFFCBD5E1)
val TextPrimaryLight = Color(0xFF0F172A)
val TextSecondaryLight = Color(0xFF475569)

val TealPrimaryDark = Color(0xFF2DD4BF)
val TealOnPrimaryDark = Color(0xFF042F2E)
val TealContainerDark = Color(0xFF115E59)
val TealOnContainerDark = Color(0xFFCCFBF1)

val PulseCoralDark = Color(0xFFF87171)
val PulseCoralOnDark = Color(0xFF450A0A)
val PulseCoralContainerDark = Color(0xFF7F1D1D)
val PulseCoralOnContainerDark = Color(0xFFFEE2E2)

val BackgroundDark = Color(0xFF0B1116)
val SurfaceDark = Color(0xFF131C24)
val SurfaceVariantDark = Color(0xFF1C2833)
val OutlineDark = Color(0xFF334155)
val TextPrimaryDark = Color(0xFFF1F5F9)
val TextSecondaryDark = Color(0xFF94A3B8)

@Immutable
data class SemanticStatusColors(
    val goodContent: Color,
    val goodContainer: Color,
    val fairContent: Color,
    val fairContainer: Color,
    val poorContent: Color,
    val poorContainer: Color,
    val waveformLine: Color,
    val waveformGrid: Color,
    val borderHairline: Color,
    val cameraLensSurface: Color,
    val flashLedAmber: Color
)

val LightStatusColors = SemanticStatusColors(
    goodContent = Color(0xFF0F766E),
    goodContainer = Color(0xFFE6FFFA),
    fairContent = Color(0xFFB45309),
    fairContainer = Color(0xFFFEF3C7),
    poorContent = Color(0xFFB91C1C),
    poorContainer = Color(0xFFFEE2E2),
    waveformLine = Color(0xFFDC2626),
    waveformGrid = Color(0xFFE2E8F0),
    borderHairline = Color(0xFFE2E8F0),
    cameraLensSurface = Color(0xFF1E293B),
    flashLedAmber = Color(0xFFF59E0B)
)

val DarkStatusColors = SemanticStatusColors(
    goodContent = Color(0xFF2DD4BF),
    goodContainer = Color(0xFF0D3B38),
    fairContent = Color(0xFFFBBF24),
    fairContainer = Color(0xFF422D09),
    poorContent = Color(0xFFF87171),
    poorContainer = Color(0xFF4C1515),
    waveformLine = Color(0xFFF87171),
    waveformGrid = Color(0xFF243442),
    borderHairline = Color(0xFF263544),
    cameraLensSurface = Color(0xFF0F172A),
    flashLedAmber = Color(0xFFFBBF24)
)
