package com.luma.camera

import com.luma.camera.core.Formatters
import com.luma.camera.settings.TimerOption
import com.luma.camera.settings.enumOrDefault
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersAndSettingsTest {
    @Test
    fun durationFormat() {
        assertEquals("0:03", Formatters.duration(3_200))
        assertEquals("1:05", Formatters.duration(65_000))
    }

    @Test
    fun zoomFormat() {
        assertEquals("1x", Formatters.zoom(1f))
        assertEquals("2x", Formatters.zoom(2.04f))
        assertEquals("0.6x", Formatters.zoom(0.6f))
    }

    @Test
    fun megapixelsFormat() {
        assertEquals("12 MP", Formatters.megapixels(4000, 3000))
    }

    @Test
    fun sizeFormat() {
        assertEquals("512 B", Formatters.size(512))
    }

    @Test
    fun enumParsingFallsBackToDefault() {
        assertEquals(TimerOption.S3, enumOrDefault("S3", TimerOption.OFF))
        assertEquals(TimerOption.OFF, enumOrDefault("INEXISTENTE", TimerOption.OFF))
        assertEquals(TimerOption.OFF, enumOrDefault(null, TimerOption.OFF))
    }

    @Test
    fun timerCycles() {
        assertEquals(TimerOption.S3, TimerOption.OFF.next())
        assertEquals(TimerOption.S10, TimerOption.S3.next())
        assertEquals(TimerOption.OFF, TimerOption.S10.next())
    }
}
