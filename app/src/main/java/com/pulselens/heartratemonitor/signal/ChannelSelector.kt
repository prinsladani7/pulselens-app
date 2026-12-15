package com.pulselens.heartratemonitor.signal

data class ChannelCandidateScore(
    val channel: PpgChannel,
    val compositeScore: Double,
    val snrDb: Double,
    val periodicityScore: Double,
    val modulationIndex: Double,
    val isSaturated: Boolean,
    val isUsable: Boolean
)

data class ChannelSelectionResult(
    val selectedChannel: PpgChannel,
    val preprocessed: PreprocessedSignal,
    val scores: List<ChannelCandidateScore>,
    val selectionRationale: String
)

/**
 * Evaluates Red, Green, and Blue channels independently rather than blindly hardcoding Green.
 * Under LED flashlight transmission, hardware exposure and skin/LED spectra determine which
 * channel retains unsaturated, high-SNR pulsatile AC modulation.
 */
class ChannelSelector(
    private val config: PpgConfig = PpgConfig(),
    private val preprocessor: SignalPreprocessor = SignalPreprocessor(config),
    private val frequencyEstimator: FrequencyDomainEstimator = FrequencyDomainEstimator(config)
) {
    fun selectBestChannel(resampled: ResampledSignalSeries): ChannelSelectionResult {
        val candidates = listOf(
            PpgChannel.RED to resampled.red,
            PpgChannel.GREEN to resampled.green,
            PpgChannel.BLUE to resampled.blue
        )

        val fs = config.targetResampleHz
        val results = candidates.map { (channel, raw) ->
            val pre = preprocessor.preprocess(raw, fs)
            val freq = frequencyEstimator.estimate(pre.zeroPhaseFiltered, fs)
            val periodicity = computeMaxAutocorrelation(pre.zeroPhaseFiltered, fs)
            val isSaturated = pre.dcMean >= 249.5
            val isFlat = pre.acStdDev < 0.008

            val snrNorm = ((freq.snrDb + 2.0) / 14.0).coerceIn(0.0, 1.0)
            val modNorm = (pre.modulationIndex / 0.015).coerceIn(0.0, 1.0)
            val satPenalty = if (isSaturated) 0.1 else 1.0
            val score = if (isFlat || isSaturated) {
                0.0
            } else {
                (0.45 * snrNorm + 0.35 * periodicity + 0.20 * modNorm) * satPenalty
            }

            Triple(
                ChannelCandidateScore(
                    channel = channel,
                    compositeScore = score,
                    snrDb = freq.snrDb,
                    periodicityScore = periodicity,
                    modulationIndex = pre.modulationIndex,
                    isSaturated = isSaturated,
                    isUsable = !isSaturated && !isFlat
                ),
                pre,
                score
            )
        }

        val best = results.maxBy { it.third }
        val sortedScores = results.map { it.first }.sortedByDescending { it.compositeScore }
        val winner = best.first
        val runnerUp = sortedScores.getOrNull(1)

        val rationale = buildString {
            append("Selected ${winner.channel.label} (score=${"%.2f".format(winner.compositeScore)}, SNR=${"%.1f".format(winner.snrDb)} dB, periodicity=${"%.2f".format(winner.periodicityScore)})")
            if (runnerUp != null) {
                append(" over ${runnerUp.channel.label} (${"%.2f".format(runnerUp.compositeScore)})")
            }
            if (sortedScores.any { it.isSaturated }) {
                append("; skipped saturated channel(s)")
            }
        }

        return ChannelSelectionResult(
            selectedChannel = winner.channel,
            preprocessed = best.second,
            scores = sortedScores,
            selectionRationale = rationale
        )
    }

    companion object {
        fun computeMaxAutocorrelation(signal: DoubleArray, fs: Double): Double {
            if (signal.size < (fs * 3.0).toInt()) return 0.0
            val minLag = (0.33 * fs).toInt().coerceAtLeast(1)
            val maxLag = (1.50 * fs).toInt().coerceAtMost(signal.size / 2)
            if (maxLag <= minLag) return 0.0

            var zeroLag = 0.0
            for (x in signal) zeroLag += x * x
            if (zeroLag <= 1e-9) return 0.0

            var bestNormCorr = 0.0
            for (lag in minLag..maxLag) {
                var num = 0.0
                var normA = 0.0
                var normB = 0.0
                val count = signal.size - lag
                for (i in 0 until count) {
                    val a = signal[i]
                    val b = signal[i + lag]
                    num += a * b
                    normA += a * a
                    normB += b * b
                }
                val denom = kotlin.math.sqrt(normA * normB)
                if (denom > 1e-9) {
                    val corr = num / denom
                    if (corr > bestNormCorr) bestNormCorr = corr
                }
            }
            return bestNormCorr.coerceIn(0.0, 1.0)
        }
    }
}
