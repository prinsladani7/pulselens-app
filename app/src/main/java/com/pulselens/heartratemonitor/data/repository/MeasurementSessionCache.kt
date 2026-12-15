package com.pulselens.heartratemonitor.data.repository

import com.pulselens.heartratemonitor.domain.model.MeasurementSessionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory handoff store for the most recent completed or rejected measurement session.
 * Raw PPG frame buffers are never stored here or persisted to disk.
 */
@Singleton
class MeasurementSessionCache @Inject constructor() {
    private val _latestSession = MutableStateFlow<MeasurementSessionResult?>(null)
    val latestSession: StateFlow<MeasurementSessionResult?> = _latestSession.asStateFlow()

    fun put(result: MeasurementSessionResult) {
        _latestSession.value = result
    }

    fun getById(id: String): MeasurementSessionResult? =
        _latestSession.value?.takeIf { it.id == id }
}
