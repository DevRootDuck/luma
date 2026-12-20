package com.luma.camera.livephoto

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.SystemClock
import com.luma.camera.core.LumaLog

/**
 * Captura contínua do microfone (AAC-LC) em um buffer circular, para que o áudio anterior ao
 * disparo também entre na Live Photo. Só deve ser iniciado com a permissão RECORD_AUDIO.
 *
 * O carimbo de tempo é ancorado no relógio elapsedRealtime (mesmo do vídeo). A precisão de
 * sincronia é da ordem de dezenas de milissegundos, suficiente para clipes curtos.
 */
internal class AudioRingEncoder(windowUs: Long) {
    val ring = SampleRing(windowUs)

    @Volatile
    var outputFormat: MediaFormat? = null
        private set

    @Volatile
    private var running = false
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(): Boolean {
        if (running) return true
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return false
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 4,
            )
        } catch (t: Throwable) {
            LumaLog.w("AudioRecord indisponível", t)
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val codec = try {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                it.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                it.start()
            }
        } catch (t: Throwable) {
            LumaLog.w("Codificador AAC indisponível", t)
            record.release()
            return false
        }
        running = true
        thread = Thread({ loop(record, codec) }, "luma-audio").also { it.start() }
        return true
    }

    @Synchronized
    fun stop() {
        running = false
        thread?.let { runCatching { it.join(1500) } }
        thread = null
        ring.clear()
        outputFormat = null
    }

    private fun loop(record: AudioRecord, codec: MediaCodec) {
        val pcm = ByteArray(4096)
        val info = MediaCodec.BufferInfo()
        var framesQueued = 0L
        var baseUs = Long.MIN_VALUE
        try {
            record.startRecording()
            while (running) {
                val n = record.read(pcm, 0, pcm.size)
                if (n < 0) break
                if (n == 0) continue
                if (baseUs == Long.MIN_VALUE) {
                    val nowUs = SystemClock.elapsedRealtimeNanos() / 1000L
                    baseUs = nowUs - (n / 2) * 1_000_000L / SAMPLE_RATE
                }
                var off = 0
                while (off < n && running) {
                    val idx = codec.dequeueInputBuffer(10_000)
                    if (idx >= 0) {
                        val ib = codec.getInputBuffer(idx) ?: break
                        ib.clear()
                        val len = minOf(ib.remaining(), n - off)
                        ib.put(pcm, off, len)
                        val pts = baseUs + framesQueued * 1_000_000L / SAMPLE_RATE
                        codec.queueInputBuffer(idx, 0, len, pts, 0)
                        framesQueued += len / 2
                        off += len
                    }
                    drain(codec, info)
                }
                drain(codec, info)
            }
        } catch (t: Throwable) {
            LumaLog.e("Falha na captura de áudio", t)
        } finally {
            runCatching { record.stop() }
            runCatching { record.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            running = false
        }
    }

    private fun drain(codec: MediaCodec, info: MediaCodec.BufferInfo) {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = codec.outputFormat
                index >= 0 -> {
                    val buf = codec.getOutputBuffer(index)
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (buf != null && info.size > 0 && !isConfig) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        val bytes = ByteArray(info.size)
                        buf.get(bytes)
                        ring.add(EncodedSample(bytes, info.presentationTimeUs, true))
                    }
                    codec.releaseOutputBuffer(index, false)
                }
            }
        }
    }

    private companion object {
        const val SAMPLE_RATE = 44_100
    }
}
