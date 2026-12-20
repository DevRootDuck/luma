package com.luma.camera.flash

/** Estados do flash disponíveis ao usuário. */
enum class FlashMode(val label: String) {
    OFF("Desligado"),
    ON("Ligado"),
    AUTO("Automático");

    fun next(): FlashMode = when (this) {
        OFF -> AUTO
        AUTO -> ON
        ON -> OFF
    }
}
