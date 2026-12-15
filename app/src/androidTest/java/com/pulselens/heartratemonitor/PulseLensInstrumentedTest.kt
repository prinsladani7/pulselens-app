package com.pulselens.heartratemonitor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pulselens.heartratemonitor.domain.model.MeasurementStatus
import com.pulselens.heartratemonitor.signal.PpgEngine
import com.pulselens.heartratemonitor.signal.PpgSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class PulseLensInstrumentedTest {

    @Test
    fun appContextHasExpectedPackageName() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.pulselens.heartratemonitor.debug", appContext.packageName)
    }

    @Test
    fun signalEngineProducesHonestResultInAndroidRuntime() {
        val engine = PpgEngine()
        val dt = 33_333_333L
        val samples = List(750) { i ->
            val t = i / 30.0
            PpgSample(
                timestampNanos = 1_000_000_000L + i * dt,
                redMean = 180.0 + 2.5 * sin(2.0 * PI * 1.2 * t),
                greenMean = 95.0 + 0.8 * sin(2.0 * PI * 1.2 * t),
                blueMean = 55.0,
                quality = 0.9
            )
        }
        val res = engine.analyzeFinalWindow(samples)
        assertEquals(MeasurementStatus.VALID, res.status)

        val flat = List(700) { i ->
            PpgSample(1_000_000_000L + i * dt, 120.0, 80.0, 50.0, 0.8)
        }
        assertNull(engine.analyzeFinalWindow(flat).estimatedBpm)
    }
}
