package com.luma.camera

import com.luma.camera.flash.AmbientLightEstimator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientLightEstimatorTest {
    @Test
    fun brightSceneIsNotDark() {
        val e = AmbientLightEstimator()
        repeat(20) { e.onSample(iso = 100, exposureNs = 10_000_000L) } // ISO 100, 1/100 s
        assertFalse(e.isDark())
    }

    @Test
    fun dimSceneIsDark() {
        val e = AmbientLightEstimator()
        repeat(20) { e.onSample(iso = 1600, exposureNs = 66_000_000L) } // ISO 1600, 1/15 s
        assertTrue(e.isDark())
    }

    @Test
    fun unknownIsNotDark() {
        assertFalse(AmbientLightEstimator().isDark())
    }

    @Test
    fun smoothingAvoidsSingleFrameFlips() {
        val e = AmbientLightEstimator()
        repeat(30) { e.onSample(iso = 100, exposureNs = 10_000_000L) }
        e.onSample(iso = 1600, exposureNs = 66_000_000L) // quadro isolado escuro
        assertFalse(e.isDark())
    }
}
