package com.pulselens.heartratemonitor.signal

import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import kotlin.math.roundToInt

data class LiveSignalSnapshot(
    val fingerDetected: Boolean,
    val currentQuality: SignalQualityCategory,
    val guidanceMessage: String,
    val waveformPoints: List<Float>,
    val preliminaryBpm: Int?,
    val effectiveFps: Double,
    val validDurationSeconds: Double,
    val selectedChannel: PpgChannel?
)

data class PpgAnalysisResult(
    val status: MeasurementStatus,
    val estimatedBpm: Int?,
    val quality: SignalQualityCategory,
    val failureMessage: String?,
    val selectedChannel: PpgChannel?,
    val effectiveFps: Double,
    val fftBpm: Double?,
    val timeDomainBpm: Double?,
    val diagnosticSummary: String,
    val algorithmVersion: String
)

/**
 * Pure-Kotlin PPG Engine coordinating timestamp validation, channel selection,
 * preprocessing, artifact rejection, dual BPM estimation, SQI evaluation, and stabilization.
 */
class PpgEngine(
    private val config: PpgConfig = PpgConfig()
) {
    private val timestampValidator = TimestampValidator(config)
    private val preprocessor = SignalPreprocessor(config)
    private val freqEstimator = FrequencyDomainEstimator(config)
    private val timeEstimator = TimeDomainEstimator(config)
    private val artifactDetector = ArtifactDetector(config)
    private val channelSelector = ChannelSelector(config, preprocessor, freqEstimator)
    private val qualityAssessor = SignalQualityAssessor(config)

    fun evaluateLiveSnapshot(
        samples: List<PpgSample>,
        motionSamples: List<MotionSample>,
        stabilizer: BpmStabilizer
    ): LiveSignalSnapshot {
        if (samples.isEmpty()) {
            return LiveSignalSnapshot(
                fingerDetected = false,
                currentQuality = SignalQualityCategory.POOR,
                guidanceMessage = "Place your fingertip gently over the rear camera lens and flash.",
                waveformPoints = emptyList(),
                preliminaryBpm = null,
                effectiveFps = 0.0,
                validDurationSeconds = 0.0,
                selectedChannel = null
            )
        }

        val recentTail = samples.takeLast(12)
        val recentUsableCount = recentTail.count { it.quality >= 0.35 && it.saturationRatio <= 0.45 }
        val overexposedCount = recentTail.count { it.saturationRatio > 0.45 }
        val darkCount = recentTail.count { it.clippedDarkRatio > 0.60 || it.redMean < 25.0 }

        if (overexposedCount >= recentTail.size / 2 + 1) {
            return LiveSignalSnapshot(
                fingerDetected = true,
                currentQuality = SignalQualityCategory.POOR,
                guidanceMessage = "Camera is overexposed. Loosen fingertip pressure slightly.",
                waveformPoints = emptyList(),
                preliminaryBpm = null,
                effectiveFps = 0.0,
                validDurationSeconds = 0.0,
                selectedChannel = null
            )
        }

        if (darkCount >= recentTail.size / 2 + 1 || recentUsableCount < 4) {
            return LiveSignalSnapshot(
                fingerDetected = false,
                currentQuality = SignalQualityCategory.POOR,
                guidanceMessage = "Place your fingertip gently over both the camera lens and flash.",
                waveformPoints = emptyList(),
                preliminaryBpm = null,
                effectiveFps = 0.0,
                validDurationSeconds = 0.0,
                selectedChannel = null
            )
        }

        val windowSamples = samples.takeLast(360)
        val resampled = timestampValidator.validateAndResample(windowSamples)
        if (!resampled.isValid) {
            return LiveSignalSnapshot(
                fingerDetected = true,
                currentQuality = SignalQualityCategory.POOR,
                guidanceMessage = resampled.rejectionReason ?: "Stabilizing optical signal...",
                waveformPoints = emptyList(),
                preliminaryBpm = null,
                effectiveFps = resampled.effectiveFps,
                validDurationSeconds = resampled.durationSeconds,
                selectedChannel = null
            )
        }

        val selection = channelSelector.selectBestChannel(resampled)
        val displayWave = selection.preprocessed.normalizedForDisplay
            .takeLast(150)
            .map { it.toFloat() }

        if (resampled.durationSeconds < 8.0) {
            return LiveSignalSnapshot(
                fingerDetected = true,
                currentQuality = SignalQualityCategory.FAIR,
                guidanceMessage = "Hold steady while optical signal stabilizes...",
                waveformPoints = displayWave,
                preliminaryBpm = null,
                effectiveFps = resampled.effectiveFps,
                validDurationSeconds = resampled.durationSeconds,
                selectedChannel = selection.selectedChannel
            )
        }

        val rawSlice = channelRawArray(resampled, selection.selectedChannel)
        val filtered = selection.preprocessed.zeroPhaseFiltered
        val freqEst = freqEstimator.estimate(filtered, config.targetResampleHz)
        val timeEst = timeEstimator.estimate(filtered, config.targetResampleHz)
        val periodicity = ChannelSelector.computeMaxAutocorrelation(filtered, config.targetResampleHz)
        val artifacts = artifactDetector.analyze(rawSlice, filtered, motionSamples.takeLast(120))
        val satFrac = windowSamples.count { it.saturationRatio > 0.35 }.toDouble() / windowSamples.size

        val sqi = qualityAssessor.assess(
            preprocessed = selection.preprocessed,
            freqEstimate = freqEst,
            timeEstimate = timeEst,
            periodicity = periodicity,
            frameRateStabilityScore = resampled.frameRateStabilityScore,
            saturatedFrameFraction = satFrac,
            artifactAnalysis = artifacts
        )

        var prelimBpm: Int? = null
        if (sqi.category != SignalQualityCategory.POOR && freqEst.bpm != null && timeEst.bpm != null) {
            val consensus = 0.5 * (freqEst.bpm + timeEst.bpm)
            prelimBpm = stabilizer.pushEstimate(consensus).roundToInt()
        }

        val guidance = when {
            artifacts.hasMotionSpike -> "Keep your hand still."
            sqi.category == SignalQualityCategory.POOR -> sqi.rejectionReason ?: "Adjust finger positioning gently."
            prelimBpm == null -> "Calculating steady pulse estimate..."
            sqi.category == SignalQualityCategory.GOOD -> "Good signal — hold still until completion."
            else -> "Fair signal — keep finger steady over lens and flash."
        }

        return LiveSignalSnapshot(
            fingerDetected = true,
            currentQuality = sqi.category,
            guidanceMessage = guidance,
            waveformPoints = displayWave,
            preliminaryBpm = prelimBpm,
            effectiveFps = resampled.effectiveFps,
            validDurationSeconds = resampled.durationSeconds,
            selectedChannel = selection.selectedChannel
        )
    }

    fun analyzeFinalWindow(
        samples: List<PpgSample>,
        motionSamples: List<MotionSample> = emptyList(),
        stabilizer: BpmStabilizer = BpmStabilizer()
    ): PpgAnalysisResult {
        if (samples.size < 60) {
            return rejectedResult(
                status = MeasurementStatus.REJECTED_INSUFFICIENT_DURATION,
                message = "Measurement could not be completed. Not enough optical frames were captured.",
                summary = "Total samples=${samples.size}"
            )
        }

        val overexposedFrac = samples.count { it.saturationRatio > 0.45 }.toDouble() / samples.size
        if (overexposedFrac > config.maxSaturatedFrameFraction) {
            return rejectedResult(
                status = MeasurementStatus.REJECTED_OVEREXPOSED,
                message = "Camera is overexposed. Cover the lens gently without pressing hard.",
                summary = "Overexposed fraction=${"%.2f".format(overexposedFrac)}"
            )
        }

        val darkFrac = samples.count { it.clippedDarkRatio > 0.65 || it.redMean < 25.0 }.toDouble() / samples.size
        if (darkFrac > 0.40) {
            return rejectedResult(
                status = MeasurementStatus.REJECTED_NO_FINGER,
                message = "Place your fingertip gently over the camera lens and flash.",
                summary = "Dark/uncovered fraction=${"%.2f".format(darkFrac)}"
            )
        }

        // Discard initial warm-up frames if sufficient post-warmup window remains
        val startTimestamp = samples.first().timestampNanos
        val warmupCutoff = startTimestamp + (config.warmupSeconds * 1_000_000_000.0).toLong()
        val postWarmup = samples.filter { it.timestampNanos >= warmupCutoff }
        val analysisSamples = if (postWarmup.size >= 150) postWarmup else samples

        val resampled = timestampValidator.validateAndResample(analysisSamples)
        if (!resampled.isValid) {
            return rejectedResult(
                status = MeasurementStatus.REJECTED_IRREGULAR_SAMPLING,
                message = resampled.rejectionReason ?: "Camera frame timing was unstable.",
                effectiveFps = resampled.effectiveFps,
                summary = "FPS=${"%.1f".format(resampled.effectiveFps)}, gaps=${resampled.irregularGapCount}"
            )
        }

        if (resampled.durationSeconds < config.minValidDurationSeconds) {
            return rejectedResult(
                status = MeasurementStatus.REJECTED_INSUFFICIENT_DURATION,
                message = "Measurement window was too short for a reliable estimate.",
                effectiveFps = resampled.effectiveFps,
                summary = "Duration=${"%.1f".format(resampled.durationSeconds)}s (< ${config.minValidDurationSeconds}s)"
            )
        }

        val selection = channelSelector.selectBestChannel(resampled)
        val rawSlice = channelRawArray(resampled, selection.selectedChannel)
        val filtered = selection.preprocessed.zeroPhaseFiltered

        val postWarmupMotion = if (postWarmup.size >= 150) {
            val filteredMotion = motionSamples.filter { it.timestampNanos >= warmupCutoff }
            if (filteredMotion.size >= 10) filteredMotion else motionSamples
        } else {
            motionSamples
        }

        val artifacts = artifactDetector.analyze(rawSlice, filtered, postWarmupMotion)
        if (artifacts.hasExcessiveArtifacts) {
            return rejectedResult(
                status = MeasurementStatus.REJECTED_MOTION_ARTIFACT,
                message = artifacts.rejectionReason ?: "Keep your hand still.",
                selectedChannel = selection.selectedChannel,
                effectiveFps = resampled.effectiveFps,
                summary = "${selection.selectionRationale}; artifacts=${"%.2f".format(artifacts.artifactFraction)}"
            )
        }

        val freqEst = freqEstimator.estimate(filtered, config.targetResampleHz)
        val timeEst = timeEstimator.estimate(filtered, config.targetResampleHz)
        val periodicity = ChannelSelector.computeMaxAutocorrelation(filtered, config.targetResampleHz)

        val sqi = qualityAssessor.assess(
            preprocessed = selection.preprocessed,
            freqEstimate = freqEst,
            timeEstimate = timeEst,
            periodicity = periodicity,
            frameRateStabilityScore = resampled.frameRateStabilityScore,
            saturatedFrameFraction = overexposedFrac,
            artifactAnalysis = artifacts
        )

        if (sqi.category == SignalQualityCategory.POOR || freqEst.bpm == null || timeEst.bpm == null) {
            val status = when {
                !sqi.estimatorsAgree && freqEst.bpm != null && timeEst.bpm != null ->
                    MeasurementStatus.REJECTED_ESTIMATOR_MISMATCH
                selection.preprocessed.acStdDev < 0.01 ->
                    MeasurementStatus.REJECTED_TOO_DARK
                else ->
                    MeasurementStatus.REJECTED_LOW_QUALITY
            }
            return PpgAnalysisResult(
                status = status,
                estimatedBpm = null,
                quality = SignalQualityCategory.POOR,
                failureMessage = sqi.rejectionReason ?: "Measurement could not be completed reliably.",
                selectedChannel = selection.selectedChannel,
                effectiveFps = resampled.effectiveFps,
                fftBpm = freqEst.bpm,
                timeDomainBpm = timeEst.bpm,
                diagnosticSummary = "${selection.selectionRationale}; sqi=${"%.2f".format(sqi.compositeIndex)}; fft=${freqEst.bpm}; ibi=${timeEst.bpm}",
                algorithmVersion = config.algorithmVersion
            )
        }

        val consensusBpm = 0.5 * (freqEst.bpm + timeEst.bpm)
        val stabilized = stabilizer.finalizeResult(consensusBpm)
        if (!stabilized.isStabilized || stabilized.stabilizedBpm == null) {
            return PpgAnalysisResult(
                status = MeasurementStatus.REJECTED_LOW_QUALITY,
                estimatedBpm = null,
                quality = SignalQualityCategory.POOR,
                failureMessage = stabilized.rejectionReason ?: "Pulse estimate did not stabilize.",
                selectedChannel = selection.selectedChannel,
                effectiveFps = resampled.effectiveFps,
                fftBpm = freqEst.bpm,
                timeDomainBpm = timeEst.bpm,
                diagnosticSummary = "${selection.selectionRationale}; spreadBpm=${"%.2f".format(stabilized.spreadBpm)}",
                algorithmVersion = config.algorithmVersion
            )
        }

        return PpgAnalysisResult(
            status = MeasurementStatus.VALID,
            estimatedBpm = stabilized.stabilizedBpm,
            quality = sqi.category,
            failureMessage = null,
            selectedChannel = selection.selectedChannel,
            effectiveFps = resampled.effectiveFps,
            fftBpm = freqEst.bpm,
            timeDomainBpm = timeEst.bpm,
            diagnosticSummary = "${selection.selectionRationale}; sqi=${"%.2f".format(sqi.compositeIndex)}; fft=${"%.1f".format(freqEst.bpm)}; ibi=${"%.1f".format(timeEst.bpm)}",
            algorithmVersion = config.algorithmVersion
        )
    }

    private fun channelRawArray(resampled: ResampledSignalSeries, channel: PpgChannel): DoubleArray =
        when (channel) {
            PpgChannel.RED -> resampled.red
            PpgChannel.GREEN -> resampled.green
            PpgChannel.BLUE -> resampled.blue
        }

    private fun rejectedResult(
        status: MeasurementStatus,
        message: String,
        selectedChannel: PpgChannel? = null,
        effectiveFps: Double = 0.0,
        summary: String = ""
    ) = PpgAnalysisResult(
        status = status,
        estimatedBpm = null,
        quality = SignalQualityCategory.POOR,
        failureMessage = message,
        selectedChannel = selectedChannel,
        effectiveFps = effectiveFps,
        fftBpm = null,
        timeDomainBpm = null,
        diagnosticSummary = summary,
        algorithmVersion = config.algorithmVersion
    )
}
