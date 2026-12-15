package com.pulselens.heartratemonitor.domain.model

data class HeartRateMeasurement(
    val id: String,
    val bpm: Int?,
    val measuredAtMillis: Long,
    val durationSeconds: Int,
    val quality: SignalQualityCategory,
    val status: MeasurementStatus,
    val algorithmVersion: String,
    val selectedChannel: String? = null,
    val effectiveFps: Double? = null
)
