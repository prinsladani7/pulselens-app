package com.pulselens.heartratemonitor.domain.repository

import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    val preferencesFlow: Flow<UserPreferences>
    suspend fun setMeasurementDurationSeconds(seconds: Int)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDisclaimerAccepted(accepted: Boolean)
    suspend fun setHapticPulseFeedback(enabled: Boolean)
    suspend fun setDiagnosticOverlayEnabled(enabled: Boolean)
}
