package com.pulselens.heartratemonitor.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.usecase.DeleteMeasurementUseCase
import com.pulselens.heartratemonitor.domain.usecase.ObserveMeasurementsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HistoryUiState(
    val isLoading: Boolean = true,
    val measurements: List<HeartRateMeasurement> = emptyList(),
    val selectedMeasurement: HeartRateMeasurement? = null,
    val pendingDeleteRecord: HeartRateMeasurement? = null,
    val showClearAllConfirmation: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    observeMeasurementsUseCase: ObserveMeasurementsUseCase,
    private val deleteMeasurementUseCase: DeleteMeasurementUseCase
) : ViewModel() {

    private val transientState = MutableStateFlow(TransientHistoryDialogs())

    val uiState: StateFlow<HistoryUiState> = combine(
        observeMeasurementsUseCase.observeAll(),
        transientState
    ) { result, dialogs ->
        result.fold(
            onSuccess = { items ->
                HistoryUiState(
                    isLoading = false,
                    measurements = items,
                    selectedMeasurement = dialogs.selectedMeasurement,
                    pendingDeleteRecord = dialogs.pendingDeleteRecord,
                    showClearAllConfirmation = dialogs.showClearAllConfirmation,
                    errorMessage = dialogs.actionError
                )
            },
            onFailure = { error ->
                HistoryUiState(
                    isLoading = false,
                    errorMessage = error.localizedMessage ?: "Failed loading measurement history."
                )
            }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState()
    )

    fun selectMeasurement(measurement: HeartRateMeasurement) {
        transientState.update { it.copy(selectedMeasurement = measurement) }
    }

    fun dismissDetails() {
        transientState.update { it.copy(selectedMeasurement = null) }
    }

    fun requestDelete(measurement: HeartRateMeasurement) {
        transientState.update { it.copy(pendingDeleteRecord = measurement) }
    }

    fun cancelDelete() {
        transientState.update { it.copy(pendingDeleteRecord = null) }
    }

    fun confirmDeleteSelected() {
        val target = transientState.value.pendingDeleteRecord ?: return
        viewModelScope.launch {
            deleteMeasurementUseCase.deleteOne(target.id).fold(
                onSuccess = {
                    transientState.update {
                        it.copy(
                            pendingDeleteRecord = null,
                            selectedMeasurement = if (it.selectedMeasurement?.id == target.id) null else it.selectedMeasurement,
                            actionError = null
                        )
                    }
                },
                onFailure = { err ->
                    transientState.update {
                        it.copy(
                            pendingDeleteRecord = null,
                            actionError = err.localizedMessage ?: "Failed to delete measurement."
                        )
                    }
                }
            )
        }
    }

    fun requestClearAll() {
        transientState.update { it.copy(showClearAllConfirmation = true) }
    }

    fun cancelClearAll() {
        transientState.update { it.copy(showClearAllConfirmation = false) }
    }

    fun confirmClearAll() {
        viewModelScope.launch {
            deleteMeasurementUseCase.clearAll().fold(
                onSuccess = {
                    transientState.update {
                        it.copy(
                            showClearAllConfirmation = false,
                            selectedMeasurement = null,
                            pendingDeleteRecord = null,
                            actionError = null
                        )
                    }
                },
                onFailure = { err ->
                    transientState.update {
                        it.copy(
                            showClearAllConfirmation = false,
                            actionError = err.localizedMessage ?: "Failed to clear measurement history."
                        )
                    }
                }
            )
        }
    }

    private data class TransientHistoryDialogs(
        val selectedMeasurement: HeartRateMeasurement? = null,
        val pendingDeleteRecord: HeartRateMeasurement? = null,
        val showClearAllConfirmation: Boolean = false,
        val actionError: String? = null
    )
}
