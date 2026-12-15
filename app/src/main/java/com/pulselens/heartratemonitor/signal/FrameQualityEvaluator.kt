package com.pulselens.heartratemonitor.signal

enum class FrameIssue {
    NONE,
    TOO_DARK_OR_NO_FINGER,
    OVEREXPOSED,
    POOR_COVERAGE,
    INVALID_VALUES
}

data class FrameEvaluation(
    val isUsable: Boolean,
    val qualityScore: Double,
    val issue: FrameIssue,
    val guidanceMessage: String?
)

/**
 * Evaluates single-frame optical statistics from the ROI before appending to the signal buffer.
 */
class FrameQualityEvaluator {

    fun evaluate(
        redMean: Double,
        greenMean: Double,
        blueMean: Double,
        redStdDev: Double,
        saturationRatio: Double,
        clippedDarkRatio: Double
    ): FrameEvaluation {
        if (!redMean.isFinite() || !greenMean.isFinite() || !blueMean.isFinite() ||
            !saturationRatio.isFinite() || !clippedDarkRatio.isFinite()
        ) {
            return FrameEvaluation(
                isUsable = false,
                qualityScore = 0.0,
                issue = FrameIssue.INVALID_VALUES,
                guidanceMessage = "Invalid optical sample values."
            )
        }

        if (saturationRatio > 0.45 || (redMean > 251.5 && greenMean > 245.0)) {
            return FrameEvaluation(
                isUsable = false,
                qualityScore = 0.10,
                issue = FrameIssue.OVEREXPOSED,
                guidanceMessage = "Camera is overexposed. Loosen finger pressure slightly."
            )
        }

        if (clippedDarkRatio > 0.65 || (redMean < 25.0 && greenMean < 20.0 && blueMean < 20.0)) {
            return FrameEvaluation(
                isUsable = false,
                qualityScore = 0.05,
                issue = FrameIssue.TOO_DARK_OR_NO_FINGER,
                guidanceMessage = "Place your fingertip gently over both the camera lens and flash."
            )
        }

        // Uncovered ambient view often shows high blue/green comparable to red or high spatial texture variance.
        val ambientColorRatio = if (redMean > 1.0) (blueMean / redMean) else 1.0
        if (redMean < 50.0 || (ambientColorRatio > 0.92 && redStdDev > 28.0) || redStdDev > 55.0) {
            return FrameEvaluation(
                isUsable = false,
                qualityScore = 0.18,
                issue = FrameIssue.POOR_COVERAGE,
                guidanceMessage = "Adjust finger positioning to cover the lens completely."
            )
        }

        val brightnessScore = when {
            redMean in 85.0..235.0 -> 1.0
            redMean in 50.0..85.0 -> 0.70
            else -> 0.60
        }
        val saturationPenalty = (1.0 - saturationRatio * 2.0).coerceIn(0.0, 1.0)
        val uniformityPenalty = (1.0 - (redStdDev / 60.0)).coerceIn(0.3, 1.0)
        val score = (0.5 * brightnessScore + 0.3 * saturationPenalty + 0.2 * uniformityPenalty)
            .coerceIn(0.0, 1.0)

        return FrameEvaluation(
            isUsable = true,
            qualityScore = score,
            issue = FrameIssue.NONE,
            guidanceMessage = null
        )
    }
}
