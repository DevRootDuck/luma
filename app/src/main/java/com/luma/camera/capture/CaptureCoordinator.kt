package com.luma.camera.capture

import android.os.SystemClock
import androidx.exifinterface.media.ExifInterface
import com.luma.camera.camera.CameraEngine
import com.luma.camera.camera.Lens
import com.luma.camera.camera.TakenPicture
import com.luma.camera.core.LumaLog
import com.luma.camera.flash.AmbientLightEstimator
import com.luma.camera.flash.FlashController
import com.luma.camera.flash.FlashMode
import com.luma.camera.livephoto.ClipMuxer
import com.luma.camera.livephoto.LivePhotoRecorder
import com.luma.camera.settings.AppSettings
import com.luma.camera.storage.MediaType
import com.luma.camera.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Orquestra uma captura completa: iluminação, foto, clipe de movimento sincronizado e gravação
 * dos arquivos. Não conhece a interface.
 */
class CaptureCoordinator(
    private val engine: CameraEngine,
    private val recorder: LivePhotoRecorder,
    private val light: AmbientLightEstimator,
    private val flash: FlashController,
    private val storage: StorageManager,
) {

    // ------------------------------------------------------------------ foto

    suspend fun capturePhoto(mode: FlashMode): CapturedMedia {
        // Câmera traseira com LED: flash nativo (estroboscópico) do ImageCapture.
        // Frontal / sem LED: iluminação pela tela, controlada por nós.
        val native = engine.lens == Lens.BACK && engine.hasFlashUnit
        val wantsFlash = when (mode) {
            FlashMode.ON -> true
            FlashMode.AUTO -> light.isDark()
            FlashMode.OFF -> false
        }
        var lit = false
        try {
            if (native) {
                engine.setStillFlash(mode)
            } else {
                engine.setStillFlash(FlashMode.OFF)
                if (wantsFlash) {
                    flash.illuminate(true)
                    delay(SETTLE_MIN_MS)
                    engine.setAeLock(true)
                    lit = true
                }
            }
            val picture = engine.takePicture()
            val base = storage.newBaseName()
            val (file, w, h) = writePhoto(picture, base)
            return CapturedMedia(
                type = MediaType.PHOTO,
                posterFile = file,
                videoFile = null,
                width = w,
                height = h,
                durationMs = 0,
                keyOffsetMs = 0,
                hasAudio = false,
                usedFlash = lit || (native && wantsFlash),
                createdAt = System.currentTimeMillis(),
            )
        } finally {
            withContext(NonCancellable) {
                engine.setAeLock(false)
                flash.illuminate(false)
            }
        }
    }

    // ------------------------------------------------------------ Live Photo

    /**
     * @param withFlash true para "Live Photo com Flash".
     * @param onProgress progresso (0..1) do pós-roll, usado no anel do botão de captura.
     */
    suspend fun captureLive(
        withFlash: Boolean,
        flashMode: FlashMode,
        settings: AppSettings,
        micGranted: Boolean,
        onProgress: (Float) -> Unit,
    ): CapturedMedia {
        val preUs = settings.liveDurationSec * 500_000L
        val postUs = settings.liveDurationSec * 500_000L
        val useFlash = withFlash && when (flashMode) {
            FlashMode.ON -> true
            FlashMode.AUTO -> light.isDark()
            FlashMode.OFF -> false
        }
        engine.setStillFlash(FlashMode.OFF) // a iluminação é contínua (lanterna/tela), não estroboscópica
        try {
            var lightStartUs: Long? = null
            if (useFlash) {
                flash.illuminate(true)
                lightStartUs = settleLight()
                engine.setAeLock(true) // exposição travada: sem "pulsos" de brilho no clipe
            }

            val picture = engine.takePicture()
            val stillUs = recorder.clock.toUs(picture.timestampNs)
            val pending = recorder.requestClip(
                stillPtsUs = stillUs,
                preUs = preUs,
                postUs = postUs,
                notBeforeUs = lightStartUs,
                withAudio = settings.liveAudio && micGranted,
            )

            val postMs = postUs / 1000
            val clip = coroutineScope {
                val progress = launch {
                    val t0 = SystemClock.elapsedRealtime()
                    while (true) {
                        val e = SystemClock.elapsedRealtime() - t0
                        onProgress((e.toFloat() / postMs).coerceIn(0f, 1f))
                        if (e >= postMs) break
                        delay(16)
                    }
                }
                val c = withTimeoutOrNull(postMs + CLIP_WAIT_EXTRA_MS) { pending.result.await() }
                    ?: run {
                        recorder.forceComplete(pending)
                        pending.result.await()
                    }
                progress.cancel()
                c
            }
            onProgress(1f)

            val base = storage.newBaseName()
            val (poster, w, h) = writePhoto(picture, base)
            val createdAt = System.currentTimeMillis()

            if (clip == null) {
                return CapturedMedia(
                    MediaType.PHOTO, poster, null, w, h, 0, 0, false, useFlash, createdAt,
                    notice = "Não foi possível gravar o movimento neste aparelho. A foto foi salva sem Live Photo.",
                )
            }
            val motion = storage.motionFile(base)
            try {
                withContext(Dispatchers.IO) { ClipMuxer.write(clip, motion) }
            } catch (t: Throwable) {
                LumaLog.e("Falha ao gravar o clipe de movimento", t)
                motion.delete()
                return CapturedMedia(
                    MediaType.PHOTO, poster, null, w, h, 0, 0, false, useFlash, createdAt,
                    notice = "Falha ao gravar o movimento. A foto foi salva sem Live Photo.",
                )
            }
            return CapturedMedia(
                type = MediaType.LIVE,
                posterFile = poster,
                videoFile = motion,
                width = w,
                height = h,
                durationMs = clip.durationUs / 1000,
                keyOffsetMs = clip.stillOffsetUs / 1000,
                hasAudio = clip.hasAudio,
                usedFlash = useFlash,
                createdAt = createdAt,
            )
        } finally {
            withContext(NonCancellable) {
                engine.setAeLock(false)
                flash.illuminate(false)
            }
        }
    }

    /** Espera a exposição estabilizar depois de acender o LED/tela; devolve o instante (tempo do quadro). */
    private suspend fun settleLight(): Long {
        delay(SETTLE_MIN_MS)
        var waited = SETTLE_MIN_MS
        while (waited < SETTLE_MAX_MS && !recorder.luma.isStable()) {
            delay(50)
            waited += 50
        }
        return recorder.latestFramePtsUs
    }

    // ----------------------------------------------------------------- arquivos

    private suspend fun writePhoto(p: TakenPicture, base: String): Triple<File, Int, Int> =
        withContext(Dispatchers.IO) {
            val file = storage.photoFile(base)
            file.writeBytes(p.jpeg)
            try {
                val exif = ExifInterface(file.absolutePath)
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation(p.rotationDegrees).toString())
                exif.saveAttributes()
            } catch (t: Throwable) {
                LumaLog.w("Não foi possível gravar a orientação EXIF", t)
            }
            val swap = p.rotationDegrees == 90 || p.rotationDegrees == 270
            Triple(file, if (swap) p.height else p.width, if (swap) p.width else p.height)
        }

    private fun exifOrientation(rotation: Int): Int = when (((rotation % 360) + 360) % 360) {
        90 -> ExifInterface.ORIENTATION_ROTATE_90
        180 -> ExifInterface.ORIENTATION_ROTATE_180
        270 -> ExifInterface.ORIENTATION_ROTATE_270
        else -> ExifInterface.ORIENTATION_NORMAL
    }

    private companion object {
        const val SETTLE_MIN_MS = 300L
        const val SETTLE_MAX_MS = 800L
        const val CLIP_WAIT_EXTRA_MS = 4000L
    }
}
