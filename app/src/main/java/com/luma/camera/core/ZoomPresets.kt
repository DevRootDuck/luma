package com.luma.camera.core

/** Pontos de zoom rápidos usados pelo botão "1x" da câmera. */
object ZoomPresets {
    fun presets(min: Float, max: Float): List<Float> = buildList {
        if (min < 0.95f) add(min)
        if (max >= 1f) add(1f)
        if (max >= 2f) add(2f)
        if (max >= 5f) add(5f)
        if (isEmpty()) add(min)
    }

    /** Próximo preset acima do zoom atual; volta ao primeiro depois do último. */
    fun next(current: Float, min: Float, max: Float): Float {
        val p = presets(min, max)
        return p.firstOrNull { it > current + 0.05f } ?: p.first()
    }
}
