package com.luma.camera.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.luma.camera.core.LumaLog
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Organização dos arquivos do Luma.
 *
 * Todos os arquivos nascem na pasta privada do app (sem permissões). Quando "Salvar na galeria
 * do sistema" está ativo, uma cópia é exportada via MediaStore (Pictures/Luma e Movies/Luma).
 */
class StorageManager(private val context: Context) {

    val captureDir: File
        get() = File(context.filesDir, "captures").also { it.mkdirs() }

    fun newBaseName(prefix: String = "LUMA"): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return "${prefix}_$stamp"
    }

    fun photoFile(base: String) = File(captureDir, "$base.jpg")
    fun motionFile(base: String) = File(captureDir, "$base.mp4")
    fun videoFile(base: String) = File(captureDir, "$base.mp4")
    fun keyFrameFile(base: String, offsetMs: Long) = File(captureDir, "${base}_key_$offsetMs.jpg")

    fun shareUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Gera (em cache) a Motion Photo: foto + vídeo no mesmo JPEG. Null se não for possível. */
    fun motionPhoto(poster: File, video: File, keyOffsetMs: Long): File? {
        val dir = File(context.cacheDir, "motion").also { it.mkdirs() }
        val out = File(dir, poster.name)
        return if (MotionPhoto.build(poster, video, out, keyOffsetMs * 1000L)) out else null
    }

    /**
     * Exporta a foto para Pictures/Luma. Se houver vídeo (Live Photo), exporta como Motion Photo,
     * para a galeria do sistema reconhecer o movimento; se falhar, exporta só a foto.
     */
    fun exportPhotoOrMotion(poster: File, video: File?, keyOffsetMs: Long): Uri? {
        val motion = if (video != null && video.exists()) motionPhoto(poster, video, keyOffsetMs) else null
        // Galerias (Google, Xiaomi) costumam reconhecer Motion Photo pelo nome ("MV..." no início e
        // "_MP" no fim) e pela pasta de câmera (DCIM).
        val uri = if (motion != null) {
            val stem = poster.nameWithoutExtension
            exportFile(motion, "MVIMG_${stem}_MP.jpg", "image/jpeg", "${Environment.DIRECTORY_DCIM}/Luma", isVideo = false)
        } else {
            exportImage(poster, poster.name)
        }
        motion?.delete()
        return uri
    }

    /** Copia uma foto para Pictures/Luma. */
    fun exportImage(file: File, displayName: String): Uri? =
        exportFile(file, displayName, "image/jpeg", "${Environment.DIRECTORY_PICTURES}/Luma", isVideo = false)

    /** Copia um vídeo para Movies/Luma. */
    fun exportVideo(file: File, displayName: String): Uri? =
        exportFile(file, displayName, "video/mp4", "${Environment.DIRECTORY_MOVIES}/Luma", isVideo = true)

    private fun exportFile(file: File, displayName: String, mime: String, relativePath: String, isVideo: Boolean): Uri? {
        if (!file.exists()) return null
        val resolver = context.contentResolver
        val collection = if (isVideo) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } ?: throw IllegalStateException("Sem fluxo de saída")
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            uri
        } catch (t: Throwable) {
            LumaLog.e("Falha ao exportar $displayName", t)
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    fun deleteExported(uriString: String?) {
        if (uriString.isNullOrBlank()) return
        runCatching { context.contentResolver.delete(Uri.parse(uriString), null, null) }
            .onFailure { LumaLog.w("Não foi possível apagar a cópia exportada", it) }
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    /** Bytes usados em disco pela pasta de capturas. */
    fun usedBytes(): Long = captureDir.listFiles()?.sumOf { it.length() } ?: 0L

    /**
     * Remove arquivos da pasta de capturas que não pertencem a nenhum registro.
     * Arquivos recentes (menos de 10 min) são preservados: podem ser uma captura em andamento
     * ou aguardando revisão.
     */
    fun deleteOrphans(referencedPaths: Set<String>): Int {
        var removed = 0
        val limit = System.currentTimeMillis() - 10 * 60 * 1000L
        captureDir.listFiles()?.forEach { f ->
            if (f.absolutePath !in referencedPaths && f.lastModified() < limit) {
                if (f.delete()) removed++
            }
        }
        return removed
    }
}
