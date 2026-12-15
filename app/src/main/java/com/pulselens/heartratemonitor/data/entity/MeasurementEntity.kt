package com.pulselens.heartratemonitor.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.pulselens.heartratemonitor.domain.model.HeartRateMeasurement
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory

@Entity(tableName = "measurements")
data class MeasurementEntity(
    @PrimaryKey
    val id: String,
    val bpm: Int?,
    val measuredAt: Long,
    val durationSeconds: Int,
    val quality: String,
    val status: String,
    val algorithmVersion: String,
    val selectedChannel: String? = null,
    val effectiveFps: Double? = null
) {
    fun toDomain(): HeartRateMeasurement = HeartRateMeasurement(
        id = id,
        bpm = bpm,
        measuredAtMillis = measuredAt,
        durationSeconds = durationSeconds,
        quality = SignalQualityCategory.fromStored(quality),
        status = MeasurementStatus.fromStored(status),
        algorithmVersion = algorithmVersion,
        selectedChannel = selectedChannel,
        effectiveFps = effectiveFps
    )

    companion object {
        fun fromDomain(model: HeartRateMeasurement): MeasurementEntity = MeasurementEntity(
            id = model.id,
            bpm = model.bpm,
            measuredAt = model.measuredAtMillis,
            durationSeconds = model.durationSeconds,
            quality = model.quality.name,
            status = model.status.name,
            algorithmVersion = model.algorithmVersion,
            selectedChannel = model.selectedChannel,
            effectiveFps = model.effectiveFps
        )
    }
}
