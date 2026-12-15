package com.pulselens.heartratemonitor.camera

import android.graphics.ImageFormat
import androidx.camera.core.ImageProxy
import com.pulselens.heartratemonitor.signal.FrameEvaluation
import com.pulselens.heartratemonitor.signal.FrameQualityEvaluator
import com.pulselens.heartratemonitor.signal.PpgSample
import com.pulselens.heartratemonitor.signal.RoiConfig
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.sqrt

data class ExtractedFrameResult(
    val sample: PpgSample,
    val evaluation: FrameEvaluation
)

/**
 * Extracts regional RGB statistics from CameraX YUV_420_888 frames inside a configurable central ROI.
 * Designed with zero per-pixel object allocations to keep per-frame CPU latency under a few milliseconds.
 */
class Yuv420RoiExtractor(
    private val roiConfig: RoiConfig = RoiConfig(),
    private val qualityEvaluator: FrameQualityEvaluator = FrameQualityEvaluator()
) {
    fun extract(imageProxy: ImageProxy): ExtractedFrameResult? {
        if (imageProxy.format != ImageFormat.YUV_420_888 || imageProxy.planes.size < 3) {
            return null
        }

        val yPlane = imageProxy.planes[0]
        val uPlane = imageProxy.planes[1]
        val vPlane = imageProxy.planes[2]

        return extractFromPlanes(
            width = imageProxy.width,
            height = imageProxy.height,
            timestampNanos = imageProxy.imageInfo.timestamp,
            yBuffer = yPlane.buffer,
            uBuffer = uPlane.buffer,
            vBuffer = vPlane.buffer,
            yRowStride = yPlane.rowStride,
            yPixelStride = yPlane.pixelStride,
            uvRowStride = uPlane.rowStride,
            uvPixelStride = uPlane.pixelStride,
            vRowStride = vPlane.rowStride,
            vPixelStride = vPlane.pixelStride
        )
    }

    fun extractFromPlanes(
        width: Int,
        height: Int,
        timestampNanos: Long,
        yBuffer: ByteBuffer,
        uBuffer: ByteBuffer,
        vBuffer: ByteBuffer,
        yRowStride: Int,
        yPixelStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        vRowStride: Int = uvRowStride,
        vPixelStride: Int = uvPixelStride
    ): ExtractedFrameResult? {
        if (width < 8 || height < 8 || timestampNanos <= 0L) return null

        val roiW = (width * roiConfig.widthFraction).toInt().coerceIn(4, width)
        val roiH = (height * roiConfig.heightFraction).toInt().coerceIn(4, height)
        val startX = (width - roiW) / 2
        val endX = startX + roiW
        val startY = (height - roiH) / 2
        val endY = startY + roiH
        val stride = roiConfig.sampleStride

        var count = 0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumSqR = 0.0
        var sumSqG = 0.0
        var sumSqB = 0.0
        var saturatedCount = 0
        var darkCount = 0

        val yCap = yBuffer.capacity()
        val uCap = uBuffer.capacity()
        val vCap = vBuffer.capacity()

        var y = startY
        while (y < endY) {
            val yRowOffset = y * yRowStride
            val uRowOffset = (y shr 1) * uvRowStride
            val vRowOffset = (y shr 1) * vRowStride
            var x = startX
            while (x < endX) {
                val yIndex = yRowOffset + x * yPixelStride
                val uIndex = uRowOffset + (x shr 1) * uvPixelStride
                val vIndex = vRowOffset + (x shr 1) * vPixelStride

                if (yIndex in 0 until yCap && uIndex in 0 until uCap && vIndex in 0 until vCap) {
                    val yVal = (yBuffer.get(yIndex).toInt() and 0xFF).toDouble()
                    val uVal = (uBuffer.get(uIndex).toInt() and 0xFF) - 128.0
                    val vVal = (vBuffer.get(vIndex).toInt() and 0xFF) - 128.0

                    // BT.601 YUV -> RGB conversion clamped to [0, 255]
                    val r = (yVal + 1.402 * vVal).coerceIn(0.0, 255.0)
                    val g = (yVal - 0.344136 * uVal - 0.714136 * vVal).coerceIn(0.0, 255.0)
                    val b = (yVal + 1.772 * uVal).coerceIn(0.0, 255.0)

                    sumR += r
                    sumG += g
                    sumB += b
                    sumSqR += r * r
                    sumSqG += g * g
                    sumSqB += b * b

                    if (r >= 252.0 && g >= 245.0) saturatedCount++
                    if (r <= 14.0 && g <= 14.0 && b <= 14.0) darkCount++
                    count++
                }
                x += stride
            }
            y += stride
        }

        if (count == 0) return null

        val meanR = sumR / count
        val meanG = sumG / count
        val meanB = sumB / count

        val stdR = sqrt(max(0.0, (sumSqR / count) - meanR * meanR))
        val stdG = sqrt(max(0.0, (sumSqG / count) - meanG * meanG))
        val stdB = sqrt(max(0.0, (sumSqB / count) - meanB * meanB))

        val saturationRatio = saturatedCount.toDouble() / count.toDouble()
        val clippedDarkRatio = darkCount.toDouble() / count.toDouble()

        val evaluation = qualityEvaluator.evaluate(
            redMean = meanR,
            greenMean = meanG,
            blueMean = meanB,
            redStdDev = stdR,
            saturationRatio = saturationRatio,
            clippedDarkRatio = clippedDarkRatio
        )

        val sample = PpgSample(
            timestampNanos = timestampNanos,
            redMean = meanR,
            greenMean = meanG,
            blueMean = meanB,
            quality = evaluation.qualityScore,
            redStdDev = stdR,
            greenStdDev = stdG,
            blueStdDev = stdB,
            saturationRatio = saturationRatio,
            clippedDarkRatio = clippedDarkRatio
        )

        return ExtractedFrameResult(sample = sample, evaluation = evaluation)
    }
}
