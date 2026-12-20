package com.luma.camera.livephoto

import android.media.MediaCodec
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** Grava um [ClipSnapshot] em MP4 (H.264 + AAC) com MediaMuxer, sem recodificar. */
object ClipMuxer {

    fun write(clip: ClipSnapshot, file: File) {
        file.parentFile?.mkdirs()
        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            muxer.setOrientationHint(clip.rotationDegrees)
            val videoTrack = muxer.addTrack(clip.videoFormat)
            val origin = clip.originUs
            val endUs = clip.video.last().ptsUs

            val audioSamples = if (clip.hasAudio) clip.audio.filter { it.ptsUs in origin..endUs } else emptyList()
            val audioTrack = if (audioSamples.isNotEmpty()) {
                runCatching { muxer.addTrack(clip.audioFormat!!) }.getOrDefault(-1)
            } else -1

            muxer.start()
            started = true

            val info = MediaCodec.BufferInfo()
            var vi = 0
            var ai = 0
            val useAudio = audioTrack >= 0
            while (vi < clip.video.size || (useAudio && ai < audioSamples.size)) {
                val takeVideo = !useAudio || ai >= audioSamples.size ||
                    (vi < clip.video.size && clip.video[vi].ptsUs <= audioSamples[ai].ptsUs)
                if (takeVideo) {
                    put(muxer, videoTrack, clip.video[vi], origin, info)
                    vi++
                } else {
                    put(muxer, audioTrack, audioSamples[ai], origin, info)
                    ai++
                }
            }
            muxer.stop()
            started = false
        } finally {
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun put(muxer: MediaMuxer, track: Int, s: EncodedSample, origin: Long, info: MediaCodec.BufferInfo) {
        val flags = if (s.isKey) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        info.set(0, s.data.size, (s.ptsUs - origin).coerceAtLeast(0L), flags)
        muxer.writeSampleData(track, ByteBuffer.wrap(s.data), info)
    }
}
