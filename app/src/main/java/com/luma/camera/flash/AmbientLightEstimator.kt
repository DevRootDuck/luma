package com.luma.camera.flash

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult

/**
 * Estima se a cena é escura usando o que a própria câmera precisou para expor a imagem:
 * sensibilidade (ISO) x tempo de exposição. O brilho médio da imagem não serve para isso,
 * pois o AE sempre tenta normalizá-lo. Funciona para qualquer lente, inclusive a frontal
 * (que usa iluminação pela tela).
 */
class AmbientLightEstimator {

    @Volatile
    private var smoothedProduct: Double = -1.0

    /** Produto ISO x segundos. Valores altos indicam cena escura. */
    val exposureProduct: Double get() = smoothedProduct

    fun isDark(): Boolean = isDarkProduct(smoothedProduct)

    fun reset() { smoothedProduct = -1.0 }

    fun onSample(iso: Int, exposureNs: Long) {
        val product = iso * (exposureNs / 1_000_000_000.0)
        val prev = smoothedProduct
        smoothedProduct = if (prev < 0) product else prev * 0.85 + product * 0.15
    }

    /** Callback de sessão do Camera2 repassado ao Preview via Camera2Interop. */
    val captureCallback: CameraCaptureSession.CaptureCallback by lazy {
        object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult,
        ) {
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)
            val exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
            if (iso != null && exposure != null) onSample(iso, exposure)
        }
        }
    }

    companion object {
        /** Equivalente a ISO 800 a 1/30 s: abaixo disso a cena é considerada bem iluminada. */
        const val DARK_THRESHOLD = 800.0 / 30.0

        fun isDarkProduct(product: Double): Boolean = product >= DARK_THRESHOLD
    }
}
