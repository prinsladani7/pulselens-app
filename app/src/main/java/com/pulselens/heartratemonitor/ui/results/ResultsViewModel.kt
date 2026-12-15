package com.pulselens.heartratemonitor.ui.results

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.data.repository.MeasurementSessionCache
import com.pulselens.heartratemonitor.domain.model.MeasurementSessionResult
import com.pulselens.heartratemonitor.domain.usecase.SaveMeasurementUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ResultsUiState(
    val session: MeasurementSessionResult? = null,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val saveError: String? = null
)

@HiltViewModel
class ResultsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    sessionCache: MeasurementSessionCache,
    private val saveMeasurementUseCase: SaveMeasurementUseCase
) : ViewModel() {

    private val sessionId: String = savedStateHandle.get<String>("sessionId").orEmpty()

    private val _uiState = MutableStateFlow(
        ResultsUiState(
            session = sessionCache.getById(sessionId) ?: sessionCache.latestSession.value
        )
    )
    val uiState: StateFlow<ResultsUiState> = _uiState.asStateFlow()

    fun saveCurrentMeasurement() {
        val current = _uiState.value
        val session = current.session ?: return
        if (!session.isValid || current.isSaving || current.isSaved) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveError = null) }
            val result = saveMeasurementUseCase(session.toMeasurement())
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, isSaved = true, saveError = null) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            saveError = error.localizedMessage ?: "Failed to save measurement to local database."
                        )
                    }
                }
            )
        }
    }
}
