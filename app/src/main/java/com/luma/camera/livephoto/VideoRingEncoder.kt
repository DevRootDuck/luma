package com.luma.camera.livephoto

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import androidx.camera.core.ImageProxy
import com.luma.camera.core.LumaLog

/**
 * Codificador H.264 em tempo real que alimenta o buffer circular.
 *
 * Os quadros chegam do ImageAnalysis (YUV_420_888); a codificação é feita de forma síncrona na
 * thread de análise. Um quadro-chave a cada 0,5 s permite começar o clipe perto do instante
 * desejado.
 */
internal class VideoRingEncoder(
    val width: Int,
    val height: Int,
    private val bitrate: Int,
    private val fps: Int,
    windowUs: Long,
    private val onSample: (EncodedSample) -> Unit,
) {
    val ring = SampleRing(windowUs)

    @Volatile
    var outputFormat: MediaFormat? = null
        private set

    var droppedFrames = 0
        private set

    private var codec: MediaCodec? = null
    private val copier = YuvCopier()
    private val info = MediaCodec.BufferInfo()

    fun start() {
        val c = try {
            create(0.5f)
        } catch (t: Throwable) {
            LumaLog.w("Codificador recusou intervalo de quadro-chave fracionado; usando 1 s", t)
            create(1)
        }
        codec = c
    }

    private fun create(iFrameInterval: Number): MediaCodec {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            if (iFrameInterval is Float) {
                setFloat(MediaFormat.KEY_I_FRAME_INTERVAL, iFrameInterval)
            } else {
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, iFrameInterval.toInt())
            }
        }
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            c.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            c.start()
        } catch (t: Throwable) {
            runCatching { c.release() }
            throw t
        }
        return c
    }

    /** Retorna false se o codificador não conseguir aceitar quadros (sem suporte/erro). */
    fun encode(image: ImageProxy, ptsUs: Long): Boolean {
        val c = codec ?: return false
        return try {
            val idx = c.dequeueInputBuffer(8_000)
            if (idx >= 0) {
                val dst = c.getInputImage(idx)
                if (dst == null) {
                    c.queueInputBuffer(idx, 0, 0, ptsUs, 0)
                    LumaLog.w("Codificador sem suporte a entrada por Image")
                    return false
                }
                copier.copy(image, dst)
                c.queueInputBuffer(idx, 0, width * height * 3 / 2, ptsUs, 0)
            } else {
                droppedFrames++
            }
            drain(c)
            true
        } catch (t: Throwable) {
            LumaLog.e("Falha no codificador de vídeo", t)
            false
        }
    }

    private fun drain(c: MediaCodec) {
        while (true) {
            val index = c.dequeueOutputBuffer(info, 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = c.outputFormat
                index >= 0 -> {
                    val buf = c.getOutputBuffer(index)
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (buf != null && info.size > 0 && !isConfig) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        buf.get(bytes)
                        val key = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                        val sample = EncodedSample(bytes, info.presentationTimeUs, key)
                        ring.add(sample)
                        onSample(sample)
                    }
                    c.releaseOutputBuffer(index, false)
                }
            }
        }
    }

    fun release() {
        val c = codec ?: return
        codec = null
        runCatching { c.stop() }
        runCatching { c.release() }
        ring.clear()
    }
}
