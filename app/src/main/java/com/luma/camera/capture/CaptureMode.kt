package com.luma.camera.capture

enum class CaptureMode(val label: String) {
    VIDEO("Vídeo"),
    PHOTO("Foto"),
    LIVE_PHOTO("Live Photo"),
    LIVE_PHOTO_FLASH("Live Photo com Flash");

    val isLive: Boolean get() = this == LIVE_PHOTO || this == LIVE_PHOTO_FLASH
}
