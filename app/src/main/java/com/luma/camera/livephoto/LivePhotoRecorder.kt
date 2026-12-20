package com.luma.camera.livephoto

import androidx.camera.core.ImageProxy
import com.luma.camera.core.LumaLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Pedido de clipe em andamento: aguarda o pós-roll terminar para ser montado. */
class PendingClip internal constructor(
    internal val startUs: Long,
    internal val endUs: Long,
    internal val stillPtsUs: Long,
    internal val withAudio: Boolean,
    internal val tightStart: Boolean,
) {
    val result = CompletableDeferred<ClipSnapshot?>()
}

/**
 * Coração da Live Photo: mantém um buffer circular de vídeo (e áudio) já codificado.
 *
 * Fluxo:
 * 1. Cada quadro do ImageAnalysis entra em [onFrame] e é codificado em H.264 (MediaCodec).
 * 2. As amostras ficam num buffer circular de [RING_WINDOW_US].
 * 3. Ao disparar, [requestClip] registra a janela [foto - pré-roll, foto + pós-roll].
 * 4. Quando o pós-roll termina, o trecho é copiado do buffer ([ClipSnapshot]) e gravado em MP4
 *    por [ClipMuxer].
 */
class LivePhotoRecorder {

    val clock = FrameClock()
    val luma = LumaTracker()

    @Volatile
    var latestFramePtsUs: Long = 0L
        private set

    private val _supported = MutableStateFlow(true)

    /** Falso quando o aparelho não aceita o codificador por Image (Live Photo indisponível). */
    val supported: StateFlow<Boolean> = _supported

    private val lock = Any()
    @Volatile
    private var enabled = false
    private var video: VideoRingEncoder? = null
    private var audio: AudioRingEncoder? = null
    private var rotationDegrees = 90
    private val pending = mutableListOf<PendingClip>()

    /** Liga/desliga a codificação. Desligado, nenhum recurso de codificação fica alocado. */
    fun setEnabled(value: Boolean) {
        synchronized(lock) {
            if (enabled == value) return
            enabled = value
            if (!value) releaseVideoLocked()
        }
    }

    /** Liga/desliga a captura contínua de áudio (exige permissão concedida). */
    fun setAudioEnabled(value: Boolean): Boolean = synchronized(lock) {
        if (!value) {
            audio?.stop()
            audio = null
            false
        } else if (audio != null) {
            true
        } else {
            val a = AudioRingEncoder(RING_WINDOW_US)
            if (a.start()) {
                audio = a
                true
            } else {
                false
            }
        }
    }

    /** Chamado pela thread de análise para cada quadro. Não fecha a imagem. */
    fun onFrame(image: ImageProxy) {
        val ptsUs = clock.toUs(image.imageInfo.timestamp)
        latestFramePtsUs = ptsUs
        luma.add(meanLuma(image))
        if (!enabled || !_supported.value) return

        synchronized(lock) {
            if (!enabled) return
            var enc = video
            if (enc == null || enc.width != image.width || enc.height != image.height) {
                enc?.release()
                enc = createEncoder(image.width, image.height)
                video = enc
                if (enc == null) {
                    _supported.value = false
                    return
                }
            }
            rotationDegrees = image.imageInfo.rotationDegrees
            if (!enc.encode(image, ptsUs)) {
                LumaLog.w("Codificação desativada: o aparelho não aceitou os quadros")
                _supported.value = false
                releaseVideoLocked()
            }
        }
    }

    private fun createEncoder(w: Int, h: Int): VideoRingEncoder? = try {
        VideoRingEncoder(w, h, bitrateFor(w, h), FPS, RING_WINDOW_US) { onVideoSample(it) }
            .also { it.start() }
    } catch (t: Throwable) {
        LumaLog.e("Não foi possível criar o codificador ${w}x$h", t)
        null
    }

    private fun onVideoSample(sample: EncodedSample) {
        val ready = synchronized(pending) {
            val r = pending.filter { sample.ptsUs >= it.endUs }
            pending.removeAll(r.toSet())
            r
        }
        for (p in ready) p.result.complete(buildSnapshot(p))
    }

    /**
     * Registra um clipe ao redor de [stillPtsUs].
     * @param notBeforeUs instante mínimo de início (flash: só quadros já iluminados).
     */
    fun requestClip(
        stillPtsUs: Long,
        preUs: Long,
        postUs: Long,
        notBeforeUs: Long? = null,
        withAudio: Boolean,
    ): PendingClip {
        val start = if (notBeforeUs != null) maxOf(stillPtsUs - preUs, notBeforeUs) else stillPtsUs - preUs
        val p = PendingClip(start, stillPtsUs + postUs, stillPtsUs, withAudio, tightStart = notBeforeUs != null)
        synchronized(pending) { pending.add(p) }
        val latest = synchronized(lock) { video?.ring?.latestPtsUs() }
        if (latest != null && latest >= p.endUs) {
            synchronized(pending) { pending.remove(p) }
            p.result.complete(synchronized(lock) { buildSnapshot(p) })
        }
        return p
    }

    /** Conclui o pedido com o que já existe no buffer (tempo esgotado ou câmera fechando). */
    fun forceComplete(p: PendingClip) {
        synchronized(pending) { pending.remove(p) }
        if (!p.result.isCompleted) p.result.complete(synchronized(lock) { buildSnapshot(p) })
    }

    private fun buildSnapshot(p: PendingClip): ClipSnapshot? {
        val enc = video ?: return null
        val format = enc.outputFormat ?: return null
        val v = enc.ring.snapshot(p.startUs, p.endUs, startAtOrAfter = p.tightStart, anchorUs = p.stillPtsUs)
        if (v.isEmpty()) return null
        val a = audio
        val audioSamples = if (p.withAudio && a != null) a.ring.between(v.first().ptsUs, v.last().ptsUs) else emptyList()
        return ClipSnapshot(
            video = v,
            audio = audioSamples,
            videoFormat = format,
            audioFormat = a?.outputFormat,
            rotationDegrees = rotationDegrees,
            width = enc.width,
            height = enc.height,
            stillPtsUs = p.stillPtsUs,
        )
    }

    /** Descarta o conteúdo atual (troca de câmera/lente): quadros de lentes diferentes não se misturam. */
    fun reset() {
        synchronized(lock) {
            releaseVideoLocked()
            clock.reset()
            luma.reset()
            latestFramePtsUs = 0L
        }
        val toFail = synchronized(pending) {
            val copy = pending.toList()
            pending.clear()
            copy
        }
        toFail.forEach { it.result.complete(null) }
    }

    /** Libera tudo (câmera fechando). */
    fun release() {
        setEnabled(false)
        setAudioEnabled(false)
        reset()
    }

    private fun releaseVideoLocked() {
        video?.release()
        video = null
    }

    private fun meanLuma(image: ImageProxy): Double {
        val plane = image.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride
        var sum = 0L
        var n = 0
        var y = 0
        while (y < image.height) {
            var x = 0
            while (x < image.width) {
                val idx = y * rs + x * ps
                if (idx < buf.limit()) {
                    sum += buf.get(idx).toInt() and 0xFF
                    n++
                }
                x += 16
            }
            y += 16
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }

    private fun bitrateFor(w: Int, h: Int): Int {
        val px = w * h
        return when {
            px >= 1_400_000 -> 9_000_000
            px >= 900_000 -> 6_000_000
            else -> 2_500_000
        }
    }

    companion object {
        const val FPS = 30

        /** Histórico mantido no buffer circular (cobre pré-roll + espera pela foto + pós-roll). */
        const val RING_WINDOW_US = 12_000_000L
    }
}
