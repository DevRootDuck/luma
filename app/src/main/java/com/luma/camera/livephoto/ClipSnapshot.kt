package com.luma.camera.livephoto

import android.media.MediaFormat

/** Cópia imutável do trecho (vídeo + áudio) que formará uma Live Photo. */
class ClipSnapshot(
    val video: List<EncodedSample>,
    val audio: List<EncodedSample>,
    val videoFormat: MediaFormat,
    val audioFormat: MediaFormat?,
    val rotationDegrees: Int,
    val width: Int,
    val height: Int,
    val stillPtsUs: Long,
) {
    val originUs: Long get() = video.first().ptsUs
    val durationUs: Long get() = video.last().ptsUs - originUs

    /** Posição da foto principal dentro do clipe. */
    val stillOffsetUs: Long get() = (stillPtsUs - originUs).coerceIn(0L, durationUs.coerceAtLeast(0L))

    val hasAudio: Boolean get() = audio.isNotEmpty() && audioFormat != null
}
