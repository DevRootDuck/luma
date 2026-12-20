package com.luma.camera.camera

import android.app.Application
import android.media.MediaActionSound
import androidx.camera.core.MeteringPoint
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.luma.camera.capture.CaptureCoordinator
import com.luma.camera.capture.CaptureMode
import com.luma.camera.capture.CapturedMedia
import com.luma.camera.core.AppContainer
import com.luma.camera.core.LumaLog
import com.luma.camera.core.ZoomPresets
import com.luma.camera.flash.AmbientLightEstimator
import com.luma.camera.flash.FlashController
import com.luma.camera.flash.FlashMode
import com.luma.camera.livephoto.LivePhotoRecorder
import com.luma.camera.media.FrameExtractor
import com.luma.camera.settings.AppSettings
import com.luma.camera.storage.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class CameraViewModel(
    app: Application,
    private val container: AppContainer,
) : AndroidViewModel(app) {

    private val recorder = LivePhotoRecorder()
    private val light = AmbientLightEstimator()
    private val engine = CameraEngine(app, recorder, light)
    private val flashController = FlashController(engine)
    private val coordinator = CaptureCoordinator(engine, recorder, light, flashController, container.storage)
    private val sound = MediaActionSound()

    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()

    /** Verdadeiro enquanto a tela deve ficar branca (iluminação pela tela). */
    val screenFlash: StateFlow<Boolean> = flashController.screenFlash

    private var settings = AppSettings()
    private var settingsLoaded = false
    private var owner: LifecycleOwner? = null
    private var previewView: PreviewView? = null
    private var bindJob: Job? = null
    private var captureJob: Job? = null

    init {
        sound.load(MediaActionSound.SHUTTER_CLICK)
        sound.load(MediaActionSound.START_VIDEO_RECORDING)
        sound.load(MediaActionSound.STOP_VIDEO_RECORDING)

        viewModelScope.launch {
            container.settingsRepository.settings.collect { onSettings(it) }
        }
        viewModelScope.launch {
            container.mediaRepository.latest.collect { latest ->
                _state.update { it.copy(latestPoster = latest?.posterPath) }
            }
        }
        viewModelScope.launch {
            recorder.supported.collect { ok ->
                if (!ok) {
                    _state.update {
                        it.copy(
                            liveAvailable = false,
                            mode = if (it.mode.isLive) CaptureMode.PHOTO else it.mode,
                            message = "Este aparelho não suporta a codificação necessária para Live Photo. Usando o modo Foto.",
                        )
                    }
                    recorder.setEnabled(false)
                }
            }
        }
    }

    // ------------------------------------------------------------ configurações

    private fun onSettings(s: AppSettings) {
        settings = s
        _state.update {
            it.copy(
                grid = s.gridEnabled,
                timer = s.timer,
                liveDurationSec = s.liveDurationSec,
                liveAudio = s.liveAudio,
                haptics = s.haptics,
                flash = if (!settingsLoaded) s.defaultFlash else it.flash,
            )
        }
        settingsLoaded = true
        if (owner != null) syncRecorder()
    }

    fun setMicGranted(granted: Boolean) {
        _state.update { it.copy(micGranted = granted) }
        if (owner != null) syncRecorder()
    }

    // ---------------------------------------------------------------- ciclo de vida

    /** Abre a câmera (tela da câmera visível). */
    fun attach(lifecycleOwner: LifecycleOwner, view: PreviewView) {
        owner = lifecycleOwner
        previewView = view
        rebind()
    }

    /** Fecha a câmera e libera os codificadores (tela saiu da frente / app em segundo plano). */
    fun detach() {
        bindJob?.cancel()
        captureJob?.cancel()
        owner = null
        previewView = null
        viewModelScope.launch { flashController.forceOff() }
        engine.stopVideo()
        recorder.setEnabled(false)
        recorder.setAudioEnabled(false)
        engine.unbind()
        _state.update { it.copy(ready = false, busy = false, progress = null, countdown = null, recording = false) }
    }

    private fun rebind() {
        val o = owner ?: return
        val pv = previewView ?: return
        bindJob?.cancel()
        bindJob = viewModelScope.launch {
            _state.update { it.copy(ready = false) }
            try {
                val s = _state.value
                val set = if (s.mode == CaptureMode.VIDEO) UseCaseSet.VIDEO else UseCaseSet.STILL_LIVE
                val result = engine.bind(o, pv, s.lens, set, settings)
                applyBind(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LumaLog.e("Falha ao abrir a câmera", e)
                toast("Não foi possível abrir a câmera: ${e.message ?: "erro desconhecido"}")
            }
        }
    }

    private fun applyBind(r: BindResult) {
        val info = r.info
        _state.update { s ->
            var mode = s.mode
            if (!r.liveAvailable && mode.isLive) mode = CaptureMode.PHOTO
            var flash = s.flash
            if (mode == CaptureMode.LIVE_PHOTO_FLASH && flash == FlashMode.OFF) flash = FlashMode.AUTO
            if (mode == CaptureMode.VIDEO && flash == FlashMode.AUTO) flash = FlashMode.OFF
            s.copy(
                ready = true,
                mode = mode,
                flash = flash,
                lens = info.lens,
                hasFlashUnit = info.hasFlashUnit,
                liveAvailable = r.liveAvailable && recorder.supported.value,
                minZoom = info.minZoom,
                maxZoom = info.maxZoom,
                zoom = info.minZoom.coerceAtLeast(1f).coerceAtMost(info.maxZoom),
                evMin = info.evMin,
                evMax = info.evMax,
                evIndex = 0,
                evSupported = info.evSupported,
                resolutionLabel = info.videoLabel
                    ?: info.stillMegapixels?.let { "${Math.round(it)}MP" }.orEmpty(),
                message = r.notice ?: s.message,
            )
        }
        syncRecorder()
    }

    /** Liga o buffer circular só nos modos Live Photo (e o microfone só se permitido). */
    private fun syncRecorder() {
        val s = _state.value
        val live = s.mode.isLive && s.liveAvailable && engine.isBound
        recorder.setEnabled(live)
        val wantAudio = live && settings.liveAudio && s.micGranted
        viewModelScope.launch(Dispatchers.Default) { recorder.setAudioEnabled(wantAudio) }
    }

    // -------------------------------------------------------------- controles

    fun selectMode(mode: CaptureMode) {
        val s = _state.value
        if (s.mode == mode || s.busy || s.recording) return
        if (mode.isLive && !s.liveAvailable) {
            toast("Live Photo não está disponível neste aparelho com as configurações atuais.")
            return
        }
        val needRebind = (mode == CaptureMode.VIDEO) != (s.mode == CaptureMode.VIDEO)
        var flash = s.flash
        if (mode == CaptureMode.LIVE_PHOTO_FLASH && flash == FlashMode.OFF) flash = FlashMode.AUTO
        if (mode == CaptureMode.VIDEO && flash == FlashMode.AUTO) flash = FlashMode.OFF
        _state.update { it.copy(mode = mode, flash = flash, ready = if (needRebind) false else it.ready) }
        if (needRebind) rebind() else syncRecorder()
    }

    fun cycleFlash() {
        val s = _state.value
        if (s.busy || s.recording) return
        when (s.mode) {
            // Na Live Photo simples o flash é desligado; tocar nele ativa a versão com flash.
            CaptureMode.LIVE_PHOTO -> selectMode(CaptureMode.LIVE_PHOTO_FLASH)
            CaptureMode.VIDEO -> _state.update { it.copy(flash = if (it.flash == FlashMode.ON) FlashMode.OFF else FlashMode.ON) }
            else -> _state.update { it.copy(flash = it.flash.next()) }
        }
    }

    fun toggleLens() {
        val s = _state.value
        if (s.busy || s.recording) return
        _state.update { it.copy(lens = it.lens.flip(), ready = false) }
        rebind()
    }

    fun toggleGrid() {
        viewModelScope.launch { container.settingsRepository.update { it.copy(gridEnabled = !it.gridEnabled) } }
    }

    fun cycleTimer() {
        viewModelScope.launch { container.settingsRepository.update { it.copy(timer = it.timer.next()) } }
    }

    fun setLiveDuration(seconds: Int) {
        viewModelScope.launch { container.settingsRepository.update { it.copy(liveDurationSec = seconds) } }
    }

    fun setLiveAudio(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.update { it.copy(liveAudio = enabled) } }
    }

    fun setZoom(ratio: Float) {
        val s = _state.value
        val r = ratio.coerceIn(s.minZoom, s.maxZoom)
        engine.setZoomRatio(r)
        _state.update { it.copy(zoom = r) }
    }

    fun pinchZoom(scale: Float) = setZoom(_state.value.zoom * scale)

    fun cycleZoom() {
        val s = _state.value
        setZoom(ZoomPresets.next(s.zoom, s.minZoom, s.maxZoom))
    }

    fun setExposureIndex(index: Int) {
        val s = _state.value
        val i = index.coerceIn(s.evMin, s.evMax)
        engine.setExposureIndex(i)
        _state.update { it.copy(evIndex = i) }
    }

    fun focus(point: MeteringPoint) = engine.focusAt(point)

    // ----------------------------------------------------------------- captura

    fun onShutter() {
        val s = _state.value
        if (!s.ready && s.countdown == null) return
        // Segundo toque durante a contagem regressiva cancela.
        if (s.countdown != null) {
            captureJob?.cancel()
            return
        }
        when {
            s.mode == CaptureMode.VIDEO && s.recording -> stopVideo()
            s.mode == CaptureMode.VIDEO -> startVideoWithTimer()
            !s.busy -> startCapture(s.mode, s.flash)
        }
    }

    private fun startCapture(mode: CaptureMode, flash: FlashMode) {
        captureJob = viewModelScope.launch {
            _state.update { it.copy(busy = true, progress = null) }
            try {
                runCountdown()
                if (settings.shutterSound) sound.play(MediaActionSound.SHUTTER_CLICK)
                _state.update { it.copy(shutterTick = it.shutterTick + 1) }
                val micOk = _state.value.micGranted
                val media = when (mode) {
                    CaptureMode.PHOTO -> coordinator.capturePhoto(flash)
                    CaptureMode.LIVE_PHOTO ->
                        coordinator.captureLive(false, FlashMode.OFF, settings, micOk) { p -> _state.update { it.copy(progress = p) } }
                    CaptureMode.LIVE_PHOTO_FLASH ->
                        coordinator.captureLive(true, flash, settings, micOk) { p -> _state.update { it.copy(progress = p) } }
                    CaptureMode.VIDEO -> return@launch
                }
                handleCaptured(media)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LumaLog.e("Falha na captura", e)
                toast("Falha na captura: ${e.message ?: "erro desconhecido"}")
            } finally {
                _state.update { it.copy(busy = false, progress = null, countdown = null) }
            }
        }
    }

    private suspend fun runCountdown() {
        val seconds = settings.timer.seconds
        if (seconds <= 0) return
        try {
            for (i in seconds downTo 1) {
                _state.update { it.copy(countdown = i) }
                delay(1000)
            }
        } finally {
            _state.update { it.copy(countdown = null) }
        }
    }

    private suspend fun handleCaptured(media: CapturedMedia) {
        media.notice?.let { toast(it) }
        if (settings.autoSave) {
            container.mediaRepository.save(media)
        } else {
            _state.update { it.copy(review = media) }
        }
    }

    fun confirmReview() {
        val media = _state.value.review ?: return
        _state.update { it.copy(review = null) }
        viewModelScope.launch { container.mediaRepository.save(media) }
    }

    fun discardReview() {
        val media = _state.value.review ?: return
        _state.update { it.copy(review = null) }
        viewModelScope.launch { container.mediaRepository.discard(media) }
    }

    // ------------------------------------------------------------------- vídeo

    private fun startVideoWithTimer() {
        captureJob = viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                runCountdown()
                startVideo()
            } catch (e: CancellationException) {
                throw e
            } finally {
                _state.update { it.copy(busy = false, countdown = null) }
            }
        }
    }

    private suspend fun startVideo() {
        val base = container.storage.newBaseName("LUMA_VID")
        val file = container.storage.videoFile(base)
        try {
            if (_state.value.flash == FlashMode.ON) flashController.illuminate(true)
            engine.startVideo(file, withAudio = _state.value.micGranted) { event -> onVideoEvent(event, base, file) }
            if (settings.shutterSound) sound.play(MediaActionSound.START_VIDEO_RECORDING)
            _state.update { it.copy(recording = true, recordingMs = 0) }
        } catch (e: Exception) {
            LumaLog.e("Falha ao iniciar o vídeo", e)
            flashController.illuminate(false)
            toast("Não foi possível iniciar a gravação: ${e.message ?: "erro desconhecido"}")
        }
    }

    private fun stopVideo() {
        if (settings.shutterSound) sound.play(MediaActionSound.STOP_VIDEO_RECORDING)
        engine.stopVideo()
    }

    private fun onVideoEvent(event: VideoRecordEvent, base: String, file: File) {
        when (event) {
            is VideoRecordEvent.Status -> {
                val ms = event.recordingStats.recordedDurationNanos / 1_000_000
                _state.update { it.copy(recordingMs = ms) }
            }
            is VideoRecordEvent.Finalize -> viewModelScope.launch {
                flashController.illuminate(false)
                _state.update { it.copy(recording = false) }
                if (event.hasError() && (!file.exists() || file.length() < 2048)) {
                    file.delete()
                    toast("A gravação falhou (código ${event.error}).")
                } else {
                    val media = buildVideoMedia(base, file)
                    if (media == null) {
                        file.delete()
                        toast("Não foi possível ler o vídeo gravado.")
                    } else {
                        handleCaptured(media)
                    }
                }
            }
            else -> Unit
        }
    }

    private suspend fun buildVideoMedia(base: String, file: File): CapturedMedia? = withContext(Dispatchers.IO) {
        val info = FrameExtractor.probe(file.absolutePath) ?: return@withContext null
        val poster = container.storage.photoFile(base)
        val frame = FrameExtractor.extract(file.absolutePath, minOf(300L, info.durationMs / 2))
        if (frame != null) {
            runCatching { FileOutputStream(poster).use { frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }
        }
        CapturedMedia(
            type = MediaType.VIDEO,
            posterFile = poster,
            videoFile = file,
            width = info.width,
            height = info.height,
            durationMs = info.durationMs,
            keyOffsetMs = 0,
            hasAudio = _state.value.micGranted,
            usedFlash = false,
            createdAt = System.currentTimeMillis(),
        )
    }

    // --------------------------------------------------------------- mensagens

    private fun toast(text: String) = _state.update { it.copy(message = text) }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    override fun onCleared() {
        sound.release()
        recorder.release()
        engine.shutdown()
        super.onCleared()
    }
}
