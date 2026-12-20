package com.luma.camera

import com.luma.camera.core.ZoomPresets
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomPresetsTest {
    @Test
    fun cyclesThroughPresetsWithUltraWide() {
        assertEquals(listOf(0.6f, 1f, 2f, 5f), ZoomPresets.presets(0.6f, 10f))
        assertEquals(2f, ZoomPresets.next(1f, 0.6f, 10f), 0.001f)
        assertEquals(0.6f, ZoomPresets.next(5f, 0.6f, 10f), 0.001f)
    }

    @Test
    fun smallRangeWraps() {
        assertEquals(2f, ZoomPresets.next(1f, 1f, 3f), 0.001f)
        assertEquals(1f, ZoomPresets.next(2f, 1f, 3f), 0.001f)
    }

    @Test
    fun fixedLensStaysPut() {
        assertEquals(1f, ZoomPresets.next(1f, 1f, 1f), 0.001f)
    }
}
