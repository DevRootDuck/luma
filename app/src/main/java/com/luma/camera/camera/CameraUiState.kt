package com.luma.camera.camera

import com.luma.camera.capture.CaptureMode
import com.luma.camera.capture.CapturedMedia
import com.luma.camera.flash.FlashMode
import com.luma.camera.settings.TimerOption

data class CameraUiState(
    val mode: CaptureMode = CaptureMode.LIVE_PHOTO,
    val lens: Lens = Lens.BACK,
    val flash: FlashMode = FlashMode.AUTO,
    val hasFlashUnit: Boolean = false,
    val ready: Boolean = false,
    val liveAvailable: Boolean = true,
    val zoom: Float = 1f,
    val minZoom: Float = 1f,
    val maxZoom: Float = 1f,
    val evIndex: Int = 0,
    val evMin: Int = 0,
    val evMax: Int = 0,
    val evSupported: Boolean = false,
    val resolutionLabel: String = "",
    val grid: Boolean = true,
    val timer: TimerOption = TimerOption.OFF,
    val liveDurationSec: Int = 3,
    val liveAudio: Boolean = true,
    val micGranted: Boolean = false,
    val haptics: Boolean = true,
    val busy: Boolean = false,
    val progress: Float? = null,
    val countdown: Int? = null,
    val recording: Boolean = false,
    val recordingMs: Long = 0,
    val latestPoster: String? = null,
    val message: String? = null,
    /** Incrementa a cada disparo: a interface reage com piscada e vibração. */
    val shutterTick: Int = 0,
    val review: CapturedMedia? = null,
)
