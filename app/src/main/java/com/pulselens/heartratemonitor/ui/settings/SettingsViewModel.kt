package com.pulselens.heartratemonitor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import com.pulselens.heartratemonitor.domain.model.ThemeMode
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val capabilities: CameraCapabilities? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val cameraSessionController: CameraSessionController
) : ViewModel() {

    private val capabilitiesFlow = MutableStateFlow<CameraCapabilities?>(null)

    init {
        viewModelScope.launch {
            capabilitiesFlow.value = cameraSessionController.probeCapabilities()
        }
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        capabilitiesFlow
    ) { prefs, caps ->
        SettingsUiState(preferences = prefs, capabilities = caps)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun setDurationSeconds(seconds: Int) {
        viewModelScope.launch {
            preferencesRepository.setMeasurementDurationSeconds(seconds)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setDiagnosticOverlay(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDiagnosticOverlayEnabled(enabled)
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHapticPulseFeedback(enabled)
        }
    }
}
