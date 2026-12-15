package com.pulselens.heartratemonitor.domain.model

data class MeasurementSessionResult(
    val id: String,
    val estimatedBpm: Int?,
    val measuredAtMillis: Long,
    val durationSeconds: Int,
    val quality: SignalQualityCategory,
    val status: MeasurementStatus,
    val algorithmVersion: String,
    val failureGuidance: String? = null,
    val selectedChannel: String? = null,
    val effectiveFps: Double? = null,
    val fftBpm: Double? = null,
    val timeDomainBpm: Double? = null,
    val diagnosticSummary: String? = null
) {
    val isValid: Boolean
        get() = status.isSuccess && estimatedBpm != null && quality != SignalQualityCategory.POOR

    fun toMeasurement(): HeartRateMeasurement = HeartRateMeasurement(
        id = id,
        bpm = if (isValid) estimatedBpm else null,
        measuredAtMillis = measuredAtMillis,
        durationSeconds = durationSeconds,
        quality = quality,
        status = status,
        algorithmVersion = algorithmVersion,
        selectedChannel = selectedChannel,
        effectiveFps = effectiveFps
    )
}
