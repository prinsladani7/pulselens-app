package com.pulselens.heartratemonitor.camera

import com.google.common.truth.Truth.assertThat
import com.pulselens.heartratemonitor.signal.FrameIssue
import com.pulselens.heartratemonitor.signal.RoiConfig
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.math.roundToInt

class Yuv420RoiExtractorTest {

    @Test
    fun `extractFromPlanes isolates center ROI and converts BT601 YUV to expected RGB`() {
        val width = 64
        val height = 64
        val yBuf = ByteBuffer.allocate(width * height)
        val uBuf = ByteBuffer.allocate((width / 2) * (height / 2))
        val vBuf = ByteBuffer.allocate((width / 2) * (height / 2))

        // Outer border pixels: dark/blueish (should be ignored by 50% central ROI)
        // Center ROI [16..48): warm fingertip color -> target approx R=190, G=90, B=60
        for (y in 0 until height) {
            for (x in 0 until width) {
                val inCenter = x in 16 until 48 && y in 16 until 48
                val yByte = if (inCenter) 116 else 20
                yBuf.put(y * width + x, yByte.toByte())
            }
        }
        for (cy in 0 until height / 2) {
            for (cx in 0 until width / 2) {
                val inCenter = cx in 8 until 24 && cy in 8 until 24
                val idx = cy * (width / 2) + cx
                uBuf.put(idx, (if (inCenter) 96 else 180).toByte())
                vBuf.put(idx, (if (inCenter) 181 else 100).toByte())
            }
        }

        val extractor = Yuv420RoiExtractor(roiConfig = RoiConfig(widthFraction = 0.5, heightFraction = 0.5, sampleStride = 1))
        val result = extractor.extractFromPlanes(
            width = width,
            height = height,
            timestampNanos = 123_456_789L,
            yBuffer = yBuf,
            uBuffer = uBuf,
            vBuffer = vBuf,
            yRowStride = width,
            yPixelStride = 1,
            uvRowStride = width / 2,
            uvPixelStride = 1
        )

        assertThat(result).isNotNull()
        assertThat(result!!.sample.timestampNanos).isEqualTo(123_456_789L)
        assertThat(result.sample.redMean.roundToInt()).isIn(186..194)
        assertThat(result.sample.greenMean.roundToInt()).isIn(86..94)
        assertThat(result.sample.blueMean.roundToInt()).isIn(55..65)
        assertThat(result.evaluation.isUsable).isTrue()
    }

    @Test
    fun `extractFromPlanes handles semi-planar pixelStride 2 and flags overexposure`() {
        val width = 32
        val height = 32
        val yBuf = ByteBuffer.allocate(width * height)
        val uvLen = (height / 2) * width
        val uBuf = ByteBuffer.allocate(uvLen)
        val vBuf = ByteBuffer.allocate(uvLen)

        for (i in 0 until width * height) {
            yBuf.put(i, 255.toByte())
        }
        for (i in 0 until uvLen step 2) {
            uBuf.put(i, 128.toByte())
            vBuf.put(i, 128.toByte())
        }

        val extractor = Yuv420RoiExtractor(roiConfig = RoiConfig(sampleStride = 2))
        val result = extractor.extractFromPlanes(
            width = width,
            height = height,
            timestampNanos = 999_999L,
            yBuffer = yBuf,
            uBuffer = uBuf,
            vBuffer = vBuf,
            yRowStride = width,
            yPixelStride = 1,
            uvRowStride = width,
            uvPixelStride = 2
        )

        assertThat(result).isNotNull()
        assertThat(result!!.sample.saturationRatio).isGreaterThan(0.9)
        assertThat(result.evaluation.isUsable).isFalse()
        assertThat(result.evaluation.issue).isEqualTo(FrameIssue.OVEREXPOSED)
    }
}
