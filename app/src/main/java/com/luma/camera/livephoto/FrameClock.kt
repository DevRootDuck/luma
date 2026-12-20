package com.luma.camera.livephoto

import android.os.SystemClock
import kotlin.math.abs

/**
 * Normaliza os carimbos de tempo dos quadros da câmera para o relógio "elapsedRealtime"
 * (o mesmo usado para o áudio). Na maioria dos aparelhos a câmera já usa esse relógio
 * (deslocamento zero); quando não usa, o deslocamento é estimado no primeiro quadro.
 */
class FrameClock {
    @Volatile
    private var offsetNs: Long? = null

    fun reset() { offsetNs = null }

    fun toUs(timestampNs: Long): Long {
        var off = offsetNs
        if (off == null) {
            val diff = SystemClock.elapsedRealtimeNanos() - timestampNs
            off = if (abs(diff) < 1_000_000_000L) 0L else diff
            offsetNs = off
        }
        return (timestampNs + off) / 1000L
    }
}
