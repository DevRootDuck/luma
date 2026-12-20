package com.luma.camera.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MeteringPoint
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.luma.camera.core.LumaLog
import com.luma.camera.core.awaitResult
import com.luma.camera.flash.AmbientLightEstimator
import com.luma.camera.flash.FlashMode
import com.luma.camera.flash.TorchControl
import com.luma.camera.livephoto.LivePhotoRecorder
import com.luma.camera.settings.AppSettings
import com.luma.camera.settings.PhotoResolution
import com.luma.camera.settings.VideoQualityPref
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Encapsula o CameraX: abertura/fechamento da câmera, zoom, exposição, foco, lanterna,
 * captura de foto em memória e gravação de vídeo. Controles avançados (travar AE) usam Camera2
 * por interoperabilidade.
 */
class CameraEngine(
    private val context: Context,
    private val recorder: LivePhotoRecorder,
    private val light: AmbientLightEstimator,
) : TorchControl {

    private val mainExecutor: Executor = ContextCompat.getMainExecutor(context)
    private val analysisExecutor: ExecutorService =
        Executors.newSingleThreadExecutor { r -> Thread(r, "luma-analysis") }
    private val captureExecutor: ExecutorService =
        Executors.newSingleThreadExecutor { r -> Thread(r, "luma-capture") }

    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var analysis: ImageAnalysis? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null

    var lens: Lens = Lens.BACK
        private set

    override var hasFlashUnit: Boolean = false
        private set

    val isBound: Boolean get() = camera != null

    // ---------------------------------------------------------------- abertura

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    suspend fun bind(
        owner: LifecycleOwner,
        previewView: PreviewView,
        lens: Lens,
        set: UseCaseSet,
        settings: AppSettings,
    ): BindResult {
        val p = provider
            ?: ProcessCameraProvider.getInstance(context).awaitResult(context).also { provider = it }
        unbindInternal(p)
        recorder.reset()
        light.reset()

        val selector = if (lens == Lens.FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        check(p.hasCamera(selector)) { "Este aparelho não tem a câmera ${if (lens == Lens.FRONT) "frontal" else "traseira"}." }
        this.lens = lens

        return when (set) {
            UseCaseSet.STILL_LIVE -> bindStill(p, owner, previewView, selector, lens, settings)
            UseCaseSet.VIDEO -> bindVideo(p, owner, previewView, selector, lens, settings)
        }
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun buildPreview(previewView: PreviewView, ratio: AspectRatioStrategy): Preview {
        val builder = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratio).build())
        // Estimativa de luz ambiente (ISO x exposição) para o flash automático.
        Camera2Interop.Extender(builder).setSessionCaptureCallback(light.captureCallback)
        return builder.build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
    }

    private fun bindStill(
        p: ProcessCameraProvider,
        owner: LifecycleOwner,
        previewView: PreviewView,
        selector: CameraSelector,
        lens: Lens,
        settings: AppSettings,
    ): BindResult {
        val order = listOf(PhotoResolution.MAX, PhotoResolution.MP12, PhotoResolution.MP8, PhotoResolution.MP2)
        val descending = order.drop(order.indexOf(settings.photoResolution))
        // Tenta com análise (Live Photo) em resoluções decrescentes e, por último, sem análise.
        val attempts = descending.map { it to true } + (settings.photoResolution to false)
        var lastError: Throwable? = null
        for ((res, withAnalysis) in attempts) {
            val preview = buildPreview(previewView, AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            val capture = buildImageCapture(res)
            val analysisCase = if (withAnalysis) buildAnalysis(settings) else null
            try {
                val cases = listOfNotNull<UseCase>(preview, capture, analysisCase)
                val cam = p.bindToLifecycle(owner, selector, *cases.toTypedArray())
                camera = cam
                imageCapture = capture
                analysis = analysisCase
                videoCapture = null
                hasFlashUnit = cam.cameraInfo.hasFlashUnit()
                val notice = when {
                    !withAnalysis -> "Este aparelho não permite Live Photo junto com a foto atual; apenas Foto e Vídeo estão disponíveis."
                    res != settings.photoResolution -> "Resolução reduzida para ${res.label} para permitir Live Photo neste aparelho."
                    else -> null
                }
                return BindResult(snapshot(cam, lens, capture, null), liveAvailable = withAnalysis, notice = notice)
            } catch (e: IllegalArgumentException) {
                LumaLog.w("Combinação de casos de uso recusada (${res.name}, analysis=$withAnalysis)", e)
                lastError = e
                p.unbindAll()
            }
        }
        throw lastError ?: IllegalStateException("Não foi possível abrir a câmera")
    }

    private fun bindVideo(
        p: ProcessCameraProvider,
        owner: LifecycleOwner,
        previewView: PreviewView,
        selector: CameraSelector,
        lens: Lens,
        settings: AppSettings,
    ): BindResult {
        val quality = pickQuality(p.getCameraInfo(selector), settings.videoQuality)
        val rec = Recorder.Builder().setQualitySelector(QualitySelector.from(quality)).build()
        val capture = VideoCapture.withOutput(rec)
        val preview = buildPreview(previewView, AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
        val cam = p.bindToLifecycle(owner, selector, preview, capture)
        camera = cam
        videoCapture = capture
        imageCapture = null
        analysis = null
        hasFlashUnit = cam.cameraInfo.hasFlashUnit()
        return BindResult(snapshot(cam, lens, null, qualityLabel(quality)), liveAvailable = false)
    }

    private fun buildImageCapture(res: PhotoResolution): ImageCapture {
        val closest = ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
        val strategy = when (res) {
            PhotoResolution.MAX -> ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
            PhotoResolution.MP12 -> ResolutionStrategy(Size(4032, 3024), closest)
            PhotoResolution.MP8 -> ResolutionStrategy(Size(3264, 2448), closest)
            PhotoResolution.MP2 -> ResolutionStrategy(Size(1600, 1200), closest)
        }
        return ImageCapture.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(strategy)
                    .build(),
            )
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(95)
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
            .build()
    }

    private fun buildAnalysis(settings: AppSettings): ImageAnalysis {
        val target = when (settings.videoQuality) {
            VideoQualityPref.AUTO, VideoQualityPref.HD -> Size(1280, 960)
            VideoQualityPref.FHD, VideoQualityPref.UHD -> Size(1440, 1080)
            VideoQualityPref.SD -> Size(640, 480)
        }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(target, ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    )
                    .build(),
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .build()
        analysis.setAnalyzer(analysisExecutor, ImageAnalysis.Analyzer { image: ImageProxy ->
            try {
                recorder.onFrame(image)
            } catch (t: Throwable) {
                LumaLog.e("Erro ao processar quadro", t)
            } finally {
                image.close()
            }
        })
        return analysis
    }

    private fun pickQuality(info: CameraInfo, pref: VideoQualityPref): Quality {
        val supported = Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
        val order = listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
        val wanted = when (pref) {
            VideoQualityPref.AUTO, VideoQualityPref.FHD -> Quality.FHD
            VideoQualityPref.UHD -> Quality.UHD
            VideoQualityPref.HD -> Quality.HD
            VideoQualityPref.SD -> Quality.SD
        }
        val idx = order.indexOf(wanted)
        return order.drop(idx).firstOrNull { it in supported }
            ?: order.take(idx).reversed().firstOrNull { it in supported }
            ?: Quality.HIGHEST
    }

    private fun qualityLabel(q: Quality): String = when (q) {
        Quality.UHD -> "4K"
        Quality.FHD -> "1080p"
        Quality.HD -> "720p"
        Quality.SD -> "480p"
        else -> "Vídeo"
    }

    private fun snapshot(cam: Camera, lens: Lens, capture: ImageCapture?, videoLabel: String?): CameraInfoSnapshot {
        val zoom = cam.cameraInfo.zoomState.value
        val exposure = cam.cameraInfo.exposureState
        val range = exposure.exposureCompensationRange
        val size = capture?.resolutionInfo?.resolution
        return CameraInfoSnapshot(
            lens = lens,
            hasFlashUnit = cam.cameraInfo.hasFlashUnit(),
            minZoom = zoom?.minZoomRatio ?: 1f,
            maxZoom = zoom?.maxZoomRatio ?: 1f,
            evMin = range.lower,
            evMax = range.upper,
            evStepEv = exposure.exposureCompensationStep.toFloat(),
            evSupported = exposure.isExposureCompensationSupported,
            stillMegapixels = size?.let { it.width.toLong() * it.height / 1_000_000f },
            videoLabel = videoLabel,
        )
    }

    // ---------------------------------------------------------------- fechamento

    /** Fecha a câmera e libera os recursos de codificação. */
    fun unbind() {
        provider?.let { unbindInternal(it) }
        recorder.reset()
    }

    private fun unbindInternal(p: ProcessCameraProvider) {
        runCatching { recording?.stop() }
        recording = null
        runCatching { analysis?.clearAnalyzer() }
        runCatching { p.unbindAll() }
        camera = null
        imageCapture = null
        analysis = null
        videoCapture = null
        hasFlashUnit = false
    }

    /** Encerra as threads do motor (ao destruir o ViewModel). */
    fun shutdown() {
        unbind()
        analysisExecutor.shutdown()
        captureExecutor.shutdown()
    }

    // ---------------------------------------------------------------- controles

    fun setZoomRatio(ratio: Float) {
        camera?.cameraControl?.setZoomRatio(ratio)
    }

    fun setExposureIndex(index: Int) {
        camera?.cameraControl?.setExposureCompensationIndex(index)
    }

    fun focusAt(point: MeteringPoint) {
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        camera?.cameraControl?.startFocusAndMetering(action)
    }

    override suspend fun setTorch(on: Boolean) {
        val c = camera ?: return
        c.cameraControl.enableTorch(on).awaitResult(context)
    }

    /** Trava/destrava a exposição automática (Camera2) para evitar oscilações durante o flash. */
    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    fun setAeLock(locked: Boolean) {
        val c = camera ?: return
        runCatching {
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, locked)
                .build()
            Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(options)
        }.onFailure { LumaLog.w("Não foi possível travar a exposição", it) }
    }

    /** Define o flash nativo (estroboscópico) usado na foto com LED traseiro. */
    fun setStillFlash(mode: FlashMode) {
        imageCapture?.flashMode = when (mode) {
            FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
            FlashMode.ON -> ImageCapture.FLASH_MODE_ON
            FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
        }
    }

    // ---------------------------------------------------------------- captura

    suspend fun takePicture(): TakenPicture = suspendCancellableCoroutine { cont ->
        val capture = imageCapture
        if (capture == null) {
            cont.resumeWithException(IllegalStateException("A câmera de fotos não está pronta"))
            return@suspendCancellableCoroutine
        }
        capture.takePicture(captureExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    val buffer = image.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    cont.resume(
                        TakenPicture(
                            jpeg = bytes,
                            rotationDegrees = image.imageInfo.rotationDegrees,
                            width = image.width,
                            height = image.height,
                            timestampNs = image.imageInfo.timestamp,
                        ),
                    )
                } catch (t: Throwable) {
                    cont.resumeWithException(t)
                } finally {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                cont.resumeWithException(exception)
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun startVideo(file: File, withAudio: Boolean, onEvent: (VideoRecordEvent) -> Unit) {
        val capture = videoCapture ?: throw IllegalStateException("O modo de vídeo não está ativo")
        var pending = capture.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
        if (withAudio) pending = pending.withAudioEnabled()
        recording = pending.start(mainExecutor) { event -> onEvent(event) }
    }

    fun stopVideo() {
        recording?.stop()
        recording = null
    }
}
