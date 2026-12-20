package com.luma.camera.storage

import android.graphics.Bitmap
import com.luma.camera.capture.CapturedMedia
import com.luma.camera.core.LumaLog
import com.luma.camera.media.FrameExtractor
import com.luma.camera.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Ponto único de acesso às capturas: banco de dados + arquivos + exportação. */
class MediaRepository(
    private val dao: MediaDao,
    val storage: StorageManager,
    private val settings: SettingsRepository,
) {
    val all: Flow<List<MediaEntity>> = dao.observeAll()
    val latest: Flow<MediaEntity?> = dao.observeLatest()
    val totalBytes: Flow<Long> = dao.observeTotalBytes()

    /** Grava a captura no banco e, se configurado, exporta para a galeria do sistema. */
    suspend fun save(media: CapturedMedia): MediaEntity = withContext(Dispatchers.IO) {
        val cfg = settings.settings.first()
        var photoUri: String? = null
        var videoUri: String? = null
        if (cfg.saveToSystemGallery) {
            if (media.type != MediaType.VIDEO) {
                photoUri = storage.exportPhotoOrMotion(media.posterFile, media.videoFile, media.keyOffsetMs)?.toString()
            }
            if (media.type == MediaType.VIDEO && media.videoFile != null) {
                videoUri = storage.exportVideo(media.videoFile, media.videoFile.name)?.toString()
            }
        }
        val size = media.posterFile.length() + (media.videoFile?.length() ?: 0L)
        val entity = MediaEntity(
            type = media.type.name,
            createdAt = media.createdAt,
            posterPath = media.posterFile.absolutePath,
            videoPath = media.videoFile?.absolutePath,
            width = media.width,
            height = media.height,
            durationMs = media.durationMs,
            keyOffsetMs = media.keyOffsetMs,
            originalKeyOffsetMs = media.keyOffsetMs,
            hasAudio = media.hasAudio,
            usedFlash = media.usedFlash,
            sizeBytes = size,
            exportedPhotoUri = photoUri,
            exportedVideoUri = videoUri,
        )
        val id = dao.insert(entity)
        entity.copy(id = id)
    }

    /** Descarta uma captura ainda não salva (modo "salvamento automático" desligado). */
    suspend fun discard(media: CapturedMedia) = withContext(Dispatchers.IO) {
        media.posterFile.delete()
        media.videoFile?.delete()
        Unit
    }

    suspend fun delete(entities: List<MediaEntity>) = withContext(Dispatchers.IO) {
        for (e in entities) {
            storage.deleteFile(e.posterPath)
            storage.deleteFile(e.originalPosterPath)
            storage.deleteFile(e.videoPath)
            storage.deleteExported(e.exportedPhotoUri)
            storage.deleteExported(e.exportedVideoUri)
            dao.delete(e)
        }
    }

    /**
     * Exporta o clipe de movimento (ou o vídeo) para Movies/Luma.
     * Retorna null em caso de falha; se já tiver sido exportado, devolve a URI existente.
     */
    suspend fun exportVideo(entity: MediaEntity): String? = withContext(Dispatchers.IO) {
        entity.exportedVideoUri?.let { return@withContext it }
        val path = entity.videoPath ?: return@withContext null
        val file = File(path)
        val name = file.nameWithoutExtension + (if (entity.isLive) "_live" else "") + ".mp4"
        val uri = storage.exportVideo(file, name)?.toString() ?: return@withContext null
        dao.update(entity.copy(exportedVideoUri = uri))
        uri
    }

    /** Define o quadro [offsetMs] do clipe como nova foto principal da Live Photo. */
    suspend fun setKeyFrame(entity: MediaEntity, offsetMs: Long): MediaEntity? = withContext(Dispatchers.IO) {
        val videoPath = entity.videoPath ?: return@withContext null
        val bitmap = FrameExtractor.extract(videoPath, offsetMs) ?: return@withContext null
        val base = File(videoPath).nameWithoutExtension
        val out = storage.keyFrameFile(base, offsetMs)
        try {
            FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        } catch (t: Throwable) {
            LumaLog.e("Falha ao salvar o quadro", t)
            return@withContext null
        }
        val previous = File(entity.posterPath)
        val original = entity.originalPosterPath ?: entity.posterPath
        if (previous.absolutePath != original) previous.delete()
        storage.deleteExported(entity.exportedPhotoUri)
        val cfg = settings.settings.first()
        val newUri = if (cfg.saveToSystemGallery) storage.exportPhotoOrMotion(out, File(videoPath), offsetMs)?.toString() else null
        val updated = entity.copy(
            posterPath = out.absolutePath,
            originalPosterPath = original,
            keyOffsetMs = offsetMs,
            width = bitmap.width,
            height = bitmap.height,
            sizeBytes = out.length() + File(original).length() + File(videoPath).length(),
            exportedPhotoUri = newUri,
        )
        dao.update(updated)
        updated
    }

    /** Volta à foto principal original, capturada no momento do disparo. */
    suspend fun restoreOriginalKeyFrame(entity: MediaEntity): MediaEntity? = withContext(Dispatchers.IO) {
        val original = entity.originalPosterPath ?: return@withContext null
        if (!File(original).exists()) return@withContext null
        if (entity.posterPath != original) File(entity.posterPath).delete()
        storage.deleteExported(entity.exportedPhotoUri)
        val cfg = settings.settings.first()
        val newUri = if (cfg.saveToSystemGallery) storage.exportPhotoOrMotion(File(original), entity.videoPath?.let { File(it) }, entity.originalKeyOffsetMs)?.toString() else null
        val updated = entity.copy(
            posterPath = original,
            originalPosterPath = null,
            keyOffsetMs = entity.originalKeyOffsetMs,
            exportedPhotoUri = newUri,
        )
        dao.update(updated)
        updated
    }

    /** Remove arquivos soltos (capturas interrompidas ou descartadas). */
    suspend fun cleanOrphans(): Int = withContext(Dispatchers.IO) {
        val referenced = dao.getAll().flatMap {
            listOfNotNull(it.posterPath, it.originalPosterPath, it.videoPath)
        }.toSet()
        storage.deleteOrphans(referenced)
    }

    suspend fun get(id: Long): MediaEntity? = dao.get(id)
}
