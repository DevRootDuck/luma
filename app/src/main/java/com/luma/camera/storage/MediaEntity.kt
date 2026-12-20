package com.luma.camera.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MediaType { PHOTO, LIVE, VIDEO }

/**
 * Registro de uma captura do Luma.
 *
 * - PHOTO: apenas [posterPath].
 * - LIVE: [posterPath] é a foto principal; [videoPath] é o clipe de movimento (MP4).
 * - VIDEO: [videoPath] é o vídeo; [posterPath] é um quadro usado como miniatura.
 */
@Entity(tableName = "media")
data class MediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val createdAt: Long,
    val posterPath: String,
    /** Foto principal original (guardada quando o usuário escolhe outro quadro). */
    val originalPosterPath: String? = null,
    val videoPath: String? = null,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0,
    /** Posição da foto principal dentro do clipe, em ms. */
    val keyOffsetMs: Long = 0,
    val originalKeyOffsetMs: Long = 0,
    val hasAudio: Boolean = false,
    val usedFlash: Boolean = false,
    val sizeBytes: Long = 0,
    val exportedPhotoUri: String? = null,
    val exportedVideoUri: String? = null,
) {
    val mediaType: MediaType get() = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.PHOTO)
    val isLive: Boolean get() = mediaType == MediaType.LIVE
    val isVideo: Boolean get() = mediaType == MediaType.VIDEO
}
