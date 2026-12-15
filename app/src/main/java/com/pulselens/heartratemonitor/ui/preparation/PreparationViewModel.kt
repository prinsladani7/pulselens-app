package com.pulselens.heartratemonitor.ui.preparation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.domain.model.CameraCapabilities
import com.pulselens.heartratemonitor.domain.repository.CameraSessionController
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PreparationUiState(
    val isCheckingHardware: Boolean = true,
    val capabilities: CameraCapabilities? = null,
    val hasCameraPermission: Boolean = false,
    val permissionPermanentlyDenied: Boolean = false,
    val configuredDurationSeconds: Int = 25
) {
    val canStartMeasurement: Boolean
        get() = !isCheckingHardware && (capabilities?.isSupportedForPpg == true) && hasCameraPermission
}

@HiltViewModel
class PreparationViewModel @Inject constructor(
    private val cameraSessionController: CameraSessionController,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PreparationUiState())
    val uiState: StateFlow<PreparationUiState> = _uiState.asStateFlow()

    init {
        refreshCapabilities()
    }

    fun refreshCapabilities() {
        viewModelScope.launch {
            val caps = cameraSessionController.probeCapabilities()
            val prefs = preferencesRepository.preferencesFlow.first()
            _uiState.update {
                it.copy(
                    isCheckingHardware = false,
                    capabilities = caps,
                    configuredDurationSeconds = prefs.measurementDurationSeconds
                )
            }
        }
    }

    fun updatePermissionState(granted: Boolean, permanentlyDenied: Boolean) {
        _uiState.update {
            it.copy(
                hasCameraPermission = granted,
                permissionPermanentlyDenied = if (granted) false else permanentlyDenied
            )
        }
    }
}
