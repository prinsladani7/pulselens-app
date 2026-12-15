package com.pulselens.heartratemonitor.signal

import com.pulselens.heartratemonitor.domain.model.SignalQualityCategory
import kotlin.math.abs
import kotlin.math.max

data class SignalQualityBreakdown(
    val category: SignalQualityCategory,
    val compositeIndex: Double, // Internal heuristic ranking [0..1]; NEVER displayed as clinical accuracy %
    val amplitudeScore: Double,
    val snrScore: Double,
    val periodicityScore: Double,
    val prominenceScore: Double,
    val peakConsistencyScore: Double,
    val frameRateStabilityScore: Double,
    val nonSaturationScore: Double,
    val motionCleanlinessScore: Double,
    val estimatorAgreementScore: Double,
    val estimatorsAgree: Boolean,
    val rejectionReason: String? = null
)

/**
 * Separate Signal Quality Index module evaluating all 9 signal-quality dimensions.
 * Any hard failure on amplitude, saturation, sampling stability, artifacts, periodicity,
 * or dual-estimator agreement forces POOR quality so no fabricated BPM is ever shown.
 */
class SignalQualityAssessor(
    private val config: PpgConfig = PpgConfig()
) {
    fun assess(
        preprocessed: PreprocessedSignal,
        freqEstimate: FrequencyEstimate,
        timeEstimate: TimeDomainEstimate,
        periodicity: Double,
        frameRateStabilityScore: Double,
        saturatedFrameFraction: Double,
        artifactAnalysis: ArtifactAnalysis
    ): SignalQualityBreakdown {
        val amplitudeScore = (preprocessed.modulationIndex / 0.012).coerceIn(0.0, 1.0)
        val snrScore = ((freqEstimate.snrDb + 1.0) / 14.0).coerceIn(0.0, 1.0)
        val periodicityScore = periodicity.coerceIn(0.0, 1.0)
        val prominenceScore = ((freqEstimate.prominenceRatio - 1.5) / 10.0).coerceIn(0.0, 1.0)
        val peakConsistencyScore = timeEstimate.peakConsistencyScore.coerceIn(0.0, 1.0)
        val nonSaturationScore = (1.0 - saturatedFrameFraction * 2.5).coerceIn(0.0, 1.0)
        val motionCleanlinessScore = artifactAnalysis.cleanlinessScore.coerceIn(0.0, 1.0)

        val freqBpm = freqEstimate.bpm
        val timeBpm = timeEstimate.bpm
        val (agreementScore, estimatorsAgree) = if (freqBpm != null && timeBpm != null) {
            val diff = abs(freqBpm - timeBpm)
            val allowedTolerance = max(
                config.estimatorAgreementToleranceBpm,
                minOf(freqBpm, timeBpm) * config.estimatorAgreementToleranceRatio
            )
            val agrees = diff <= allowedTolerance
            val score = (1.0 - (diff / (allowedTolerance * 1.5))).coerceIn(0.0, 1.0)
            score to agrees
        } else {
            0.0 to false
        }

        val composite = (
            0.10 * amplitudeScore +
                0.15 * snrScore +
                0.15 * periodicityScore +
                0.10 * prominenceScore +
                0.12 * peakConsistencyScore +
                0.10 * frameRateStabilityScore +
                0.08 * nonSaturationScore +
                0.10 * motionCleanlinessScore +
                0.10 * agreementScore
            ).coerceIn(0.0, 1.0)

        val rejectionReason = when {
            saturatedFrameFraction > config.maxSaturatedFrameFraction ->
                "Camera was overexposed. Relax fingertip pressure slightly."
            preprocessed.acStdDev < 0.01 ->
                "Optical pulse signal too weak. Cover lens and flash gently."
            artifactAnalysis.hasExcessiveArtifacts ->
                artifactAnalysis.rejectionReason ?: "Excessive motion or brightness change detected."
            !freqEstimate.isValid ->
                freqEstimate.rejectionReason ?: "No clear periodic pulse frequency found."
            !timeEstimate.isValid ->
                timeEstimate.rejectionReason ?: "Pulse peaks were inconsistent."
            !estimatorsAgree ->
                "Frequency and peak estimators disagreed beyond tolerance. Please retry steadily."
            periodicityScore < 0.30 || composite < 0.42 ->
                "Signal quality too low to report a reliable BPM estimate."
            else -> null
        }

        val category = when {
            rejectionReason != null -> SignalQualityCategory.POOR
            composite >= 0.72 && periodicityScore >= 0.55 && agreementScore >= 0.55 -> SignalQualityCategory.GOOD
            else -> SignalQualityCategory.FAIR
        }

        return SignalQualityBreakdown(
            category = category,
            compositeIndex = composite,
            amplitudeScore = amplitudeScore,
            snrScore = snrScore,
            periodicityScore = periodicityScore,
            prominenceScore = prominenceScore,
            peakConsistencyScore = peakConsistencyScore,
            frameRateStabilityScore = frameRateStabilityScore,
            nonSaturationScore = nonSaturationScore,
            motionCleanlinessScore = motionCleanlinessScore,
            estimatorAgreementScore = agreementScore,
            estimatorsAgree = estimatorsAgree,
            rejectionReason = rejectionReason
        )
    }
}
