package com.luma.camera.livephoto

/** Acompanha o brilho médio recente para detectar quando a exposição estabilizou. */
class LumaTracker {
    private val recent = DoubleArray(WINDOW)
    private var count = 0

    @Synchronized
    fun add(value: Double) {
        recent[count % WINDOW] = value
        count++
    }

    @Synchronized
    fun reset() { count = 0 }

    @Synchronized
    fun isStable(): Boolean {
        if (count < WINDOW) return false
        var min = Double.MAX_VALUE
        var max = -Double.MAX_VALUE
        for (v in recent) { if (v < min) min = v; if (v > max) max = v }
        return max - min < STABLE_DELTA
    }

    companion object {
        private const val WINDOW = 6
        private const val STABLE_DELTA = 3.0
    }
}
