package com.pulselens.heartratemonitor.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulselens_preferences"
)

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) : UserPreferencesRepository {

    private object Keys {
        val DURATION_SECONDS = intPreferencesKey("measurement_duration_seconds")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DISCLAIMER_ACCEPTED = booleanPreferencesKey("disclaimer_accepted")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_pulse_feedback")
        val DIAGNOSTIC_OVERLAY = booleanPreferencesKey("diagnostic_overlay_enabled")
    }

    override val preferencesFlow: Flow<UserPreferences> = context.userPreferencesDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val rawDuration = prefs[Keys.DURATION_SECONDS] ?: UserPreferences.DEFAULT_DURATION_SECONDS
            val boundedDuration = rawDuration.coerceIn(
                UserPreferences.MIN_DURATION_SECONDS,
                UserPreferences.MAX_DURATION_SECONDS
            )
            UserPreferences(
                measurementDurationSeconds = boundedDuration,
                themeMode = ThemeMode.fromStored(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name),
                disclaimerAccepted = prefs[Keys.DISCLAIMER_ACCEPTED] ?: false,
                hapticPulseFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: false,
                diagnosticOverlayEnabled = prefs[Keys.DIAGNOSTIC_OVERLAY] ?: false
            )
        }

    override suspend fun setMeasurementDurationSeconds(seconds: Int) {
        val bounded = seconds.coerceIn(
            UserPreferences.MIN_DURATION_SECONDS,
            UserPreferences.MAX_DURATION_SECONDS
        )
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.DURATION_SECONDS] = bounded
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    override suspend fun setDisclaimerAccepted(accepted: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.DISCLAIMER_ACCEPTED] = accepted
        }
    }

    override suspend fun setHapticPulseFeedback(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.HAPTIC_FEEDBACK] = enabled
        }
    }

    override suspend fun setDiagnosticOverlayEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.DIAGNOSTIC_OVERLAY] = enabled
        }
    }
}
