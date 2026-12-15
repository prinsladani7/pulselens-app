package com.pulselens.heartratemonitor.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import com.pulselens.heartratemonitor.signal.MotionSample
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Monitors device thermal status (for safe torch shutoff) and optional linear acceleration
 * (as an auxiliary motion-artifact signal).
 */
class ThermalAndMotionMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private var listener: SensorEventListener? = null
    private var lastMag: Double? = null

    fun isThermalCutoffRequired(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val status = powerManager?.currentThermalStatus ?: return false
        return status >= PowerManager.THERMAL_STATUS_SEVERE
    }

    fun startMotionListening(onSample: (MotionSample) -> Unit) {
        stopMotionListening()
        val manager = sensorManager ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return

        val isLinear = sensor.type == Sensor.TYPE_LINEAR_ACCELERATION
        lastMag = null

        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values.getOrElse(0) { 0f }.toDouble()
                val y = event.values.getOrElse(1) { 0f }.toDouble()
                val z = event.values.getOrElse(2) { 0f }.toDouble()
                val mag = sqrt(x * x + y * y + z * z)
                val delta = if (isLinear) {
                    mag
                } else {
                    val prev = lastMag
                    lastMag = mag
                    if (prev == null) 0.0 else abs(mag - prev)
                }
                onSample(MotionSample(timestampNanos = event.timestamp, accelerationDelta = delta))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        listener = sensorListener
        manager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stopMotionListening() {
        listener?.let { l ->
            sensorManager?.unregisterListener(l)
        }
        listener = null
        lastMag = null
    }
}
