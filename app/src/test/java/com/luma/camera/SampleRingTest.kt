package com.luma.camera

import com.luma.camera.livephoto.EncodedSample
import com.luma.camera.livephoto.SampleRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleRingTest {

    /** 30 fps (33 ms por quadro) com quadro-chave a cada 15 quadros (~0,5 s). */
    private fun filled(window: Long = 2_000_000L, frames: Int = 150): SampleRing {
        val ring = SampleRing(window)
        for (i in 0 until frames) ring.add(EncodedSample(ByteArray(1), i * 33_000L, i % 15 == 0))
        return ring
    }

    @Test
    fun trimKeepsWindowAndStartsAtKeyframe() {
        val ring = filled()
        val latest = 149 * 33_000L
        val snap = ring.snapshot(0, Long.MAX_VALUE)
        assertTrue(snap.first().isKey)
        assertTrue(snap.first().ptsUs <= latest - 2_000_000L)
        assertTrue(snap.first().ptsUs >= latest - 2_000_000L - 15 * 33_000L)
        assertEquals(latest, snap.last().ptsUs)
    }

    @Test
    fun snapshotStartsAtLastKeyframeBeforeStart() {
        val ring = filled(window = 10_000_000L)
        val snap = ring.snapshot(3_000_000L, 4_000_000L)
        assertEquals(90 * 33_000L, snap.first().ptsUs) // quadro-chave em 2,97 s
        assertTrue(snap.last().ptsUs <= 4_000_000L)
        assertTrue(snap.last().ptsUs > 3_900_000L)
    }

    @Test
    fun tightStartUsesFirstKeyframeAfterStart() {
        val ring = filled(window = 10_000_000L)
        val snap = ring.snapshot(3_000_000L, 4_000_000L, startAtOrAfter = true, anchorUs = 4_000_000L)
        assertEquals(105 * 33_000L, snap.first().ptsUs) // próximo quadro-chave: 3,465 s
    }

    @Test
    fun tightStartFallsBackWhenKeyframeIsAfterTheStill() {
        val ring = filled(window = 10_000_000L)
        // O próximo quadro-chave (3,465 s) viria depois da foto (3,1 s): mantém o anterior.
        val snap = ring.snapshot(3_000_000L, 4_000_000L, startAtOrAfter = true, anchorUs = 3_100_000L)
        assertEquals(90 * 33_000L, snap.first().ptsUs)
    }

    @Test
    fun emptyRingGivesEmptySnapshot() {
        assertTrue(SampleRing(1_000_000L).snapshot(0, 1_000_000L).isEmpty())
    }

    @Test
    fun betweenFiltersByTime() {
        val ring = SampleRing(10_000_000L)
        for (i in 0 until 10) ring.add(EncodedSample(ByteArray(1), i * 100_000L, true))
        val part = ring.between(200_000L, 500_000L)
        assertEquals(listOf(200_000L, 300_000L, 400_000L, 500_000L), part.map { it.ptsUs })
    }
}
