package com.luma.camera.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Formatters {
    private val ptBr: Locale = Locale.forLanguageTag("pt-BR")

    fun date(millis: Long): String =
        SimpleDateFormat("dd 'de' MMMM 'de' yyyy, HH:mm", ptBr).format(Date(millis))

    fun shortDate(millis: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", ptBr).format(Date(millis))

    fun size(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(ptBr, "%.0f KB", bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> String.format(ptBr, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(ptBr, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun duration(millis: Long): String {
        val totalSec = (millis / 1000).coerceAtLeast(0)
        return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
    }

    fun megapixels(width: Int, height: Int): String =
        "${(width.toLong() * height / 1_000_000.0).roundToInt()} MP"

    fun zoom(ratio: Float): String {
        val rounded = (ratio * 10).roundToInt() / 10f
        return if (rounded % 1f == 0f) "${rounded.toInt()}x" else "${rounded}x"
    }
}
