package com.pulselens.heartratemonitor.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromStored(value: String): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

data class UserPreferences(
    val measurementDurationSeconds: Int = DEFAULT_DURATION_SECONDS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val disclaimerAccepted: Boolean = false,
    val hapticPulseFeedback: Boolean = false,
    val diagnosticOverlayEnabled: Boolean = false
) {
    companion object {
        const val MIN_DURATION_SECONDS = 20
        const val DEFAULT_DURATION_SECONDS = 25
        const val MAX_DURATION_SECONDS = 30
        val SUPPORTED_DURATIONS = listOf(20, 25, 30)
    }
}
