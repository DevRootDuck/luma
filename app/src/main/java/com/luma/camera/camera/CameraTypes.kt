package com.luma.camera.camera

enum class Lens { BACK, FRONT;
    fun flip(): Lens = if (this == BACK) FRONT else BACK
}

/** Conjuntos de casos de uso que podem ser ligados ao mesmo tempo. */
enum class UseCaseSet {
    /** Preview + ImageCapture + ImageAnalysis (Foto, Live Photo e Live Photo com Flash). */
    STILL_LIVE,

    /** Preview + VideoCapture. */
    VIDEO,
}

/** Capacidades e limites da câmera recém-aberta. */
data class CameraInfoSnapshot(
    val lens: Lens,
    val hasFlashUnit: Boolean,
    val minZoom: Float,
    val maxZoom: Float,
    val evMin: Int,
    val evMax: Int,
    val evStepEv: Float,
    val evSupported: Boolean,
    /** Megapixels reais da foto (modos de foto). */
    val stillMegapixels: Float?,
    /** Rótulo da qualidade do vídeo (modo vídeo), ex.: "1080p". */
    val videoLabel: String?,
)

/** Resultado de abrir a câmera. */
data class BindResult(
    val info: CameraInfoSnapshot,
    /** Falso quando o aparelho não aceitou Preview + Foto + Análise juntos. */
    val liveAvailable: Boolean,
    val notice: String? = null,
)

/** Foto capturada em memória, pronta para ser gravada. */
class TakenPicture(
    val jpeg: ByteArray,
    val rotationDegrees: Int,
    val width: Int,
    val height: Int,
    val timestampNs: Long,
)
