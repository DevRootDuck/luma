package com.luma.camera.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.luma.camera.core.LumaLog

/** Utilitários sobre arquivos de vídeo (quadros e metadados), sempre locais. */
object FrameExtractor {

    data class VideoInfo(val width: Int, val height: Int, val durationMs: Long)

    /** Extrai o quadro mais próximo de [timeMs]; a rotação do arquivo já é aplicada. */
    fun extract(videoPath: String, timeMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoPath)
            retriever.getFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (t: Throwable) {
            LumaLog.w("Não foi possível extrair o quadro de $videoPath", t)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Lê largura, altura (já considerando a rotação) e duração. */
    fun probe(videoPath: String): VideoInfo? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoPath)
            var w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            var h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) { val t = w; w = h; h = t }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            VideoInfo(w, h, duration)
        } catch (t: Throwable) {
            LumaLog.w("Não foi possível ler $videoPath", t)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
