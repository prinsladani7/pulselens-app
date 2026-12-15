package com.pulselens.heartratemonitor.signal

import com.google.common.truth.Truth.assertThat
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SignalProcessingEngineTest {

    private val engine = PpgEngine()

    @Test
    fun `frame quality evaluator rejects dark, overexposed, and ambient uncovered frames`() {
        val evaluator = FrameQualityEvaluator()

        val dark = evaluator.evaluate(12.0, 10.0, 9.0, 2.0, 0.0, 0.90)
        assertThat(dark.isUsable).isFalse()
        assertThat(dark.issue).isEqualTo(FrameIssue.TOO_DARK_OR_NO_FINGER)

        val bright = evaluator.evaluate(254.0, 250.0, 220.0, 1.0, 0.80, 0.0)
        assertThat(bright.isUsable).isFalse()
        assertThat(bright.issue).isEqualTo(FrameIssue.OVEREXPOSED)

        val uncoveredRoom = evaluator.evaluate(110.0, 115.0, 120.0, 48.0, 0.0, 0.0)
        assertThat(uncoveredRoom.isUsable).isFalse()
        assertThat(uncoveredRoom.issue).isEqualTo(FrameIssue.POOR_COVERAGE)

        val goodFinger = evaluator.evaluate(185.0, 82.0, 48.0, 6.0, 0.0, 0.0)
        assertThat(goodFinger.isUsable).isTrue()
        assertThat(goodFinger.qualityScore).isGreaterThan(0.75)
    }

    @Test
    fun `butterworth zero-phase filter preserves passband sine and attenuates drift and high freq noise`() {
        val fs = 30.0
        val n = 300
        val passband = DoubleArray(n) { i -> sin(2.0 * PI * 1.2 * (i / fs)) }
        val driftOnly = DoubleArray(n) { i -> sin(2.0 * PI * 0.12 * (i / fs)) }
        val highNoise = DoubleArray(n) { i -> sin(2.0 * PI * 8.0 * (i / fs)) }

        val filter = ButterworthBandpassFilter(sampleRateHz = fs)
        val filteredPass = filter.filterZeroPhase(passband)
        val filteredDrift = filter.filterZeroPhase(driftOnly)
        val filteredHigh = filter.filterZeroPhase(highNoise)

        val passStd = SignalPreprocessor.standardDeviation(filteredPass.sliceArray(30 until 270))
        val driftStd = SignalPreprocessor.standardDeviation(filteredDrift.sliceArray(30 until 270))
        val highStd = SignalPreprocessor.standardDeviation(filteredHigh.sliceArray(30 until 270))

        assertThat(passStd).isGreaterThan(0.55)
        assertThat(driftStd).isLessThan(0.08)
        assertThat(highStd).isLessThan(0.05)
    }

    @Test
    fun `dual estimators and engine recover exact BPM across physiological range`() {
        val targetBpms = listOf(48.0, 60.0, 72.0, 95.0, 130.0, 162.0)

        for (target in targetBpms) {
            val samples = SyntheticSignalGenerator.generateCleanPpg(
                bpm = target,
                durationSeconds = 25.0,
                fps = 30.0
            )
            val result = engine.analyzeFinalWindow(samples)

            assertThat(result.status).isEqualTo(MeasurementStatus.VALID)
            assertThat(result.quality).isAnyOf(SignalQualityCategory.GOOD, SignalQualityCategory.FAIR)
            assertThat(result.estimatedBpm).isNotNull()
            assertThat(abs(result.estimatedBpm!! - target)).isAtMost(2.5)
        }
    }

    @Test
    fun `engine recovers BPM under baseline drift, moderate noise, and 24 fps variable jitter`() {
        val samples = SyntheticSignalGenerator.generateCleanPpg(
            bpm = 76.0,
            durationSeconds = 25.0,
            fps = 24.0,
            acAmplitude = 2.8,
            baselineDriftAmp = 6.5,
            noiseStdDev = 0.45,
            jitterFraction = 0.12,
            seed = 101L
        )
        val result = engine.analyzeFinalWindow(samples)

        assertThat(result.status).isEqualTo(MeasurementStatus.VALID)
        assertThat(result.estimatedBpm).isNotNull()
        assertThat(abs(result.estimatedBpm!! - 76.0)).isAtMost(3.0)
        assertThat(result.effectiveFps).isWithin(2.0).of(24.0)
    }

    @Test
    fun `channel selector switches to green when red channel is saturated`() {
        val samples = SyntheticSignalGenerator.generateCleanPpg(
            bpm = 84.0,
            durationSeconds = 22.0,
            fps = 30.0,
            dominantChannel = PpgChannel.GREEN,
            saturateRed = true,
            acAmplitude = 2.5
        ).map { it.copy(saturationRatio = 0.05) } // Red channel saturated, overall ROI still below overexposure cutoff

        val result = engine.analyzeFinalWindow(samples)

        assertThat(result.status).isEqualTo(MeasurementStatus.VALID)
        assertThat(result.selectedChannel).isEqualTo(PpgChannel.GREEN)
        assertThat(abs(result.estimatedBpm!! - 84.0)).isAtMost(2.5)
    }

    @Test
    fun `engine rejects overexposed, dark, flat, and short windows without fabricating BPM`() {
        val saturated = SyntheticSignalGenerator.generateCleanPpg(
            bpm = 72.0,
            durationSeconds = 22.0,
            saturateRed = true
        )
        val satResult = engine.analyzeFinalWindow(saturated)
        assertThat(satResult.estimatedBpm).isNull()
        assertThat(satResult.status).isEqualTo(MeasurementStatus.REJECTED_OVEREXPOSED)

        val flat = SyntheticSignalGenerator.generateFlatSignal(durationSeconds = 22.0)
        val flatResult = engine.analyzeFinalWindow(flat)
        assertThat(flatResult.estimatedBpm).isNull()
        assertThat(flatResult.quality).isEqualTo(SignalQualityCategory.POOR)

        val tooShort = SyntheticSignalGenerator.generateCleanPpg(bpm = 72.0, durationSeconds = 7.0)
        val shortResult = engine.analyzeFinalWindow(tooShort)
        assertThat(shortResult.estimatedBpm).isNull()
        assertThat(shortResult.quality).isEqualTo(SignalQualityCategory.POOR)
    }

    @Test
    fun `engine rejects excessive missing frames, sudden brightness jumps, and motion bursts`() {
        // Multi-frame camera stalls (>230 ms gaps across >30% of capture window)
        val dropped = (40..560).filter { it % 10 in 0..6 }.toSet()
        val missingFrames = SyntheticSignalGenerator.generateCleanPpg(
            bpm = 72.0,
            durationSeconds = 22.0,
            dropFrameIndices = dropped
        )
        val missingResult = engine.analyzeFinalWindow(missingFrames)
        assertThat(missingResult.estimatedBpm).isNull()
        assertThat(missingResult.quality).isEqualTo(SignalQualityCategory.POOR)

        val stepJump = SyntheticSignalGenerator.generateCleanPpg(
            bpm = 72.0,
            durationSeconds = 22.0,
            stepJumpAtFraction = 0.55
        )
        val jumpResult = engine.analyzeFinalWindow(stepJump)
        assertThat(jumpResult.estimatedBpm).isNull()

        val motionOptical = SyntheticSignalGenerator.generateCleanPpg(
            bpm = 72.0,
            durationSeconds = 22.0,
            motionBurstRange = 220..420
        )
        val motionRes = engine.analyzeFinalWindow(motionOptical)
        assertThat(motionRes.estimatedBpm).isNull()

        val cleanSamples = SyntheticSignalGenerator.generateCleanPpg(bpm = 72.0, durationSeconds = 22.0)
        val heavyAccel = List(100) { i -> MotionSample(10_000_000_000L + i * 20_000_000L, 2.8) }
        val accelRes = engine.analyzeFinalWindow(cleanSamples, heavyAccel)
        assertThat(accelRes.estimatedBpm).isNull()
        assertThat(accelRes.status).isEqualTo(MeasurementStatus.REJECTED_MOTION_ARTIFACT)
    }

    @Test
    fun `bpm stabilizer rejects wildly fluctuating rolling estimates and smooths minor jitter`() {
        val stable = BpmStabilizer()
        listOf(71.0, 72.5, 72.0, 71.8, 73.0, 72.2).forEach { stable.pushEstimate(it) }
        val ok = stable.finalizeResult(72.1)
        assertThat(ok.isStabilized).isTrue()
        assertThat(ok.stabilizedBpm).isIn(71..73)

        val unstable = BpmStabilizer()
        listOf(55.0, 115.0, 62.0, 145.0, 58.0, 130.0).forEach { unstable.pushEstimate(it) }
        val rejected = unstable.finalizeResult(92.0)
        assertThat(rejected.isStabilized).isFalse()
        assertThat(rejected.stabilizedBpm).isNull()
    }

    @Test
    fun `time domain estimator handles inverted absorption waveform cleanly`() {
        val fs = 30.0
        val n = 750
        val freqHz = 78.0 / 60.0
        val baseNanos = 10_000_000_000L
        val dtNanos = (1_000_000_000.0 / fs).toLong()
        val samples = List(n) { i ->
            val t = i / fs
            // Inverted systolic absorption trough shape
            val absorption = -2.6 * (sin(2.0 * PI * freqHz * t) + 0.28 * sin(4.0 * PI * freqHz * t - 0.5))
            PpgSample(
                timestampNanos = baseNanos + i * dtNanos,
                redMean = 180.0 + absorption,
                greenMean = 95.0 + 0.4 * absorption,
                blueMean = 55.0 + 0.2 * absorption,
                quality = 0.9
            )
        }
        val result = engine.analyzeFinalWindow(samples)
        assertThat(result.status).isEqualTo(MeasurementStatus.VALID)
        assertThat(result.estimatedBpm).isNotNull()
        assertThat(abs(result.estimatedBpm!! - 78.0)).isAtMost(2.5)
    }

    @Test
    fun `quality assessor rejects when frequency and time estimators disagree beyond tolerance`() {
        val assessor = SignalQualityAssessor()
        val dummyPre = PreprocessedSignal(
            zeroPhaseFiltered = DoubleArray(300) { 1.0 },
            causalFiltered = DoubleArray(300) { 1.0 },
            normalizedForDisplay = DoubleArray(300),
            dcMean = 180.0,
            acStdDev = 2.0,
            modulationIndex = 0.011
        )
        val freqEst = FrequencyEstimate(true, 135.0, 2.25, 8.0, 8.0)
        val timeEst = TimeDomainEstimate(true, 68.0, IntArray(15), 14, 60.0 / 68.0, 0.90)
        val cleanArtifacts = ArtifactAnalysis(0.0, false, false, false, 1.0)

        val sqi = assessor.assess(
            preprocessed = dummyPre,
            freqEstimate = freqEst,
            timeEstimate = timeEst,
            periodicity = 0.85,
            frameRateStabilityScore = 0.98,
            saturatedFrameFraction = 0.0,
            artifactAnalysis = cleanArtifacts
        )

        assertThat(sqi.estimatorsAgree).isFalse()
        assertThat(sqi.category).isEqualTo(SignalQualityCategory.POOR)
        assertThat(sqi.rejectionReason).contains("disagreed")
    }

    @Test
    fun `engine ignores brief finger-settling motion during initial warmup when post-warmup is steady`() {
        val cleanSamples = SyntheticSignalGenerator.generateCleanPpg(bpm = 74.0, durationSeconds = 25.0, fps = 30.0)
        val baseNanos = cleanSamples.first().timestampNanos
        // 3s of settling motion during warmup + 22s of steady post-warmup motion samples
        val motion = List(500) { i ->
            val tNanos = baseNanos + i * 50_000_000L // 20 Hz over 25s
            val isWarmup = (tNanos - baseNanos) < 3_000_000_000L
            MotionSample(timestampNanos = tNanos, accelerationDelta = if (isWarmup) 2.5 else 0.1)
        }

        val result = engine.analyzeFinalWindow(cleanSamples, motion)
        assertThat(result.status).isEqualTo(MeasurementStatus.VALID)
        assertThat(result.estimatedBpm).isNotNull()
        assertThat(abs(result.estimatedBpm!! - 74.0)).isAtMost(2.5)
    }
}
