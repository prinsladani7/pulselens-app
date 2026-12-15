package com.pulselens.heartratemonitor.signal

import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

object SyntheticSignalGenerator {

    fun generateCleanPpg(
        bpm: Double,
        durationSeconds: Double = 25.0,
        fps: Double = 30.0,
        dominantChannel: PpgChannel = PpgChannel.RED,
        acAmplitude: Double = 2.4,
        baselineDriftAmp: Double = 0.0,
        noiseStdDev: Double = 0.0,
        jitterFraction: Double = 0.0,
        dropFrameIndices: Set<Int> = emptySet(),
        saturateRed: Boolean = false,
        stepJumpAtFraction: Double? = null,
        motionBurstRange: IntRange? = null,
        seed: Long = 42L
    ): List<PpgSample> {
        val rng = Random(seed)
        val totalFrames = (durationSeconds * fps).toInt()
        val freqHz = bpm / 60.0
        val baseNanos = 10_000_000_000L
        val samples = mutableListOf<PpgSample>()

        var cumulativeNanos = baseNanos
        for (i in 0 until totalFrames) {
            val baseDtNanos = (1_000_000_000.0 / fps).toLong()
            val jitter = if (jitterFraction > 0.0) {
                ((rng.nextDouble() * 2.0 - 1.0) * jitterFraction * baseDtNanos).toLong()
            } else {
                0L
            }
            if (i > 0) {
                cumulativeNanos += (baseDtNanos + jitter).coerceAtLeast(1_000_000L)
            }
            if (i in dropFrameIndices) continue

            val t = (cumulativeNanos - baseNanos) / 1_000_000_000.0
            // Fundamental systolic + weak 2nd harmonic dicrotic shape
            val pulseWave = sin(2.0 * PI * freqHz * t) + 0.25 * sin(4.0 * PI * freqHz * t - 0.6)
            val drift = baselineDriftAmp * sin(2.0 * PI * 0.16 * t)
            val step = if (stepJumpAtFraction != null && i >= (totalFrames * stepJumpAtFraction).toInt()) {
                35.0
            } else {
                0.0
            }
            val burst = if (motionBurstRange != null && i in motionBurstRange) {
                (rng.nextGaussian() * 14.0)
            } else {
                0.0
            }
            val noise = if (noiseStdDev > 0.0) rng.nextGaussian() * noiseStdDev else 0.0

            val globalDisturbance = drift + step + burst + noise
            val signalMod = acAmplitude * pulseWave + globalDisturbance

            val red = when {
                saturateRed -> 253.5
                dominantChannel == PpgChannel.RED -> (185.0 + signalMod).coerceIn(0.0, 255.0)
                else -> (175.0 + 0.2 * acAmplitude * pulseWave + globalDisturbance).coerceIn(0.0, 255.0)
            }
            val green = when {
                dominantChannel == PpgChannel.GREEN -> (135.0 + signalMod).coerceIn(0.0, 255.0)
                else -> (95.0 + 0.35 * acAmplitude * pulseWave + 0.7 * globalDisturbance).coerceIn(0.0, 255.0)
            }
            val blue = when {
                dominantChannel == PpgChannel.BLUE -> (110.0 + signalMod).coerceIn(0.0, 255.0)
                else -> (62.0 + 0.15 * acAmplitude * pulseWave + 0.5 * globalDisturbance).coerceIn(0.0, 255.0)
            }

            samples.add(
                PpgSample(
                    timestampNanos = cumulativeNanos,
                    redMean = red,
                    greenMean = green,
                    blueMean = blue,
                    quality = if (saturateRed) 0.1 else 0.9,
                    redStdDev = 4.0,
                    greenStdDev = 3.5,
                    blueStdDev = 3.0,
                    saturationRatio = if (saturateRed) 0.95 else 0.0,
                    clippedDarkRatio = 0.0
                )
            )
        }
        return samples
    }

    fun generateFlatSignal(
        durationSeconds: Double = 22.0,
        fps: Double = 30.0,
        level: Double = 140.0
    ): List<PpgSample> {
        val total = (durationSeconds * fps).toInt()
        val dt = (1_000_000_000.0 / fps).toLong()
        return List(total) { i ->
            PpgSample(
                timestampNanos = 10_000_000_000L + i * dt,
                redMean = level,
                greenMean = level * 0.6,
                blueMean = level * 0.4,
                quality = 0.85,
                redStdDev = 2.0
            )
        }
    }
}
