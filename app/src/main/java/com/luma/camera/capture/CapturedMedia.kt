package com.luma.camera.capture

import com.luma.camera.storage.MediaType
import java.io.File

/** Resultado de uma captura, ainda não registrado no banco (aguarda salvar ou descartar). */
data class CapturedMedia(
    val type: MediaType,
    val posterFile: File,
    val videoFile: File?,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val keyOffsetMs: Long,
    val hasAudio: Boolean,
    val usedFlash: Boolean,
    val createdAt: Long,
    /** Aviso para o usuário (ex.: Live Photo indisponível, salva só a foto). */
    val notice: String? = null,
)
