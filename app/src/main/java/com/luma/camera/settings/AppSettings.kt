package com.luma.camera.settings

import com.luma.camera.flash.FlashMode

enum class PhotoResolution(val label: String) {
    MAX("Máxima disponível"),
    MP12("12 MP"),
    MP8("8 MP"),
    MP2("2 MP"),
}

enum class VideoQualityPref(val label: String) {
    AUTO("Automática"),
    UHD("4K (2160p)"),
    FHD("Full HD (1080p)"),
    HD("HD (720p)"),
    SD("SD (480p)"),
}

enum class ThemeMode(val label: String) {
    DARK("Escuro"),
    LIGHT("Claro"),
    SYSTEM("Seguir o sistema"),
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Desligado"),
    S3(3, "3 segundos"),
    S10(10, "10 segundos");

    fun next(): TimerOption = when (this) {
        OFF -> S3
        S3 -> S10
        S10 -> OFF
    }
}

data class AppSettings(
    val photoResolution: PhotoResolution = PhotoResolution.MP12,
    val videoQuality: VideoQualityPref = VideoQualityPref.AUTO,
    /** Duração total da Live Photo em segundos (metade antes e metade depois do disparo). */
    val liveDurationSec: Int = 3,
    val liveAudio: Boolean = true,
    val shutterSound: Boolean = true,
    val gridEnabled: Boolean = true,
    val timer: TimerOption = TimerOption.OFF,
    val defaultFlash: FlashMode = FlashMode.AUTO,
    val autoSave: Boolean = true,
    val saveToSystemGallery: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val haptics: Boolean = true,
) {
    companion object {
        val LIVE_DURATIONS = listOf(2, 3, 4, 5)
    }
}
