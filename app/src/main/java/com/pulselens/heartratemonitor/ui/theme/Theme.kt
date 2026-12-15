package com.pulselens.heartratemonitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.pulselens.heartratemonitor.domain.model.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = TealOnPrimaryLight,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealOnContainerLight,
    secondary = PulseCoralLight,
    onSecondary = PulseCoralOnLight,
    secondaryContainer = PulseCoralContainerLight,
    onSecondaryContainer = PulseCoralOnContainerLight,
    background = BackgroundLight,
    onBackground = TextPrimaryLight,
    surface = SurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = OutlineLight,
    error = PulseCoralLight,
    onError = PulseCoralOnLight,
    errorContainer = PulseCoralContainerLight,
    onErrorContainer = PulseCoralOnContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = TealPrimaryDark,
    onPrimary = TealOnPrimaryDark,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealOnContainerDark,
    secondary = PulseCoralDark,
    onSecondary = PulseCoralOnDark,
    secondaryContainer = PulseCoralContainerDark,
    onSecondaryContainer = PulseCoralOnContainerDark,
    background = BackgroundDark,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = OutlineDark,
    error = PulseCoralDark,
    onError = PulseCoralOnDark,
    errorContainer = PulseCoralContainerDark,
    onErrorContainer = PulseCoralOnContainerDark
)

val LocalSemanticStatusColors = staticCompositionLocalOf { LightStatusColors }

@Composable
fun PulseLensTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val statusColors = if (useDark) DarkStatusColors else LightStatusColors

    CompositionLocalProvider(LocalSemanticStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PulseLensTypography,
            content = content
        )
    }
}
