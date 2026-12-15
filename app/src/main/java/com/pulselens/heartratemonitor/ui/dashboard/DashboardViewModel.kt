package com.pulselens.heartratemonitor.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.model.UserPreferences
import com.pulselens.heartratemonitor.domain.repository.UserPreferencesRepository
import com.pulselens.heartratemonitor.domain.usecase.ObserveMeasurementsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DashboardUiState(
    val isLoading: Boolean = true,
    val latestMeasurement: HeartRateMeasurement? = null,
    val previousMeasurement: HeartRateMeasurement? = null,
    val totalSavedCount: Int = 0,
    val configuredDurationSeconds: Int = UserPreferences.DEFAULT_DURATION_SECONDS,
    val databaseError: String? = null
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeMeasurementsUseCase: ObserveMeasurementsUseCase,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        observeMeasurementsUseCase.observeAll(),
        preferencesRepository.preferencesFlow
    ) { measurementsResult, prefs ->
        measurementsResult.fold(
            onSuccess = { list ->
                DashboardUiState(
                    isLoading = false,
                    latestMeasurement = list.firstOrNull(),
                    previousMeasurement = list.getOrNull(1),
                    totalSavedCount = list.size,
                    configuredDurationSeconds = prefs.measurementDurationSeconds,
                    databaseError = null
                )
            },
            onFailure = { error ->
                DashboardUiState(
                    isLoading = false,
                    configuredDurationSeconds = prefs.measurementDurationSeconds,
                    databaseError = error.localizedMessage ?: "Unable to read local measurement history."
                )
            }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState()
    )
}
