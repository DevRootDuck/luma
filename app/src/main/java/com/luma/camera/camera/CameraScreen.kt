package com.luma.camera.camera

import android.view.WindowManager
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.luma.camera.capture.CaptureMode
import com.luma.camera.core.Formatters
import com.luma.camera.flash.FlashMode
import com.luma.camera.ui.components.ExposureSlider
import com.luma.camera.ui.components.FocusIndicator
import com.luma.camera.ui.components.GlassButton
import com.luma.camera.ui.components.GridOverlay
import com.luma.camera.ui.components.InfoChip
import com.luma.camera.ui.components.ModeSelector
import com.luma.camera.ui.components.RecordingBadge
import com.luma.camera.ui.components.ShutterButton
import com.luma.camera.ui.findActivity
import com.luma.camera.ui.icons.FlashIcon
import com.luma.camera.ui.icons.FlipCameraIcon
import com.luma.camera.ui.icons.GridIcon
import com.luma.camera.ui.icons.LiveIcon
import com.luma.camera.ui.icons.TimerIcon
import com.luma.camera.ui.theme.LumaColors
import com.luma.camera.ui.theme.LumaDarkTheme
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    vm: CameraViewModel,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    LumaDarkTheme {
        CameraContent(vm, onOpenGallery, onOpenSettings)
    }
}

@Composable
private fun CameraContent(
    vm: CameraViewModel,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by vm.state.collectAsStateWithLifecycle()
    val screenFlash by vm.screenFlash.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // A câmera só fica aberta enquanto esta tela está visível e o app em primeiro plano.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.attach(lifecycleOwner, previewView)
                Lifecycle.Event.ON_STOP -> vm.detach()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.detach()
        }
    }

    // Brilho máximo enquanto a tela é usada como flash.
    DisposableEffect(screenFlash) {
        val window = context.findActivity()?.window
        val previous = window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (screenFlash && window != null) {
            window.attributes = window.attributes.also { it.screenBrightness = 1f }
        }
        onDispose {
            if (screenFlash && window != null) {
                window.attributes = window.attributes.also { it.screenBrightness = previous }
            }
        }
    }

    // Piscada e vibração a cada disparo.
    val blink = remember { Animatable(0f) }
    LaunchedEffect(state.shutterTick) {
        if (state.shutterTick > 0) {
            if (state.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            blink.snapTo(0.55f)
            blink.animateTo(0f, tween(260))
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            TopBar(state, vm, onOpenSettings)

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                PreviewArea(state, vm, previewView)
            }

            BottomPanel(state, vm, onOpenGallery)
        }

        // Feedback de captura
        Box(Modifier.fillMaxSize().alpha(blink.value).background(Color.White))

        if (screenFlash) {
            Box(Modifier.fillMaxSize().background(Color(0xFFFFFBF0)))
        }

        state.countdown?.let { n ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("$n", color = Color.White, fontSize = 120.sp, fontWeight = FontWeight.Light)
            }
        }

        MessageToast(state.message, onDone = vm::consumeMessage, modifier = Modifier.align(Alignment.TopCenter))
    }

    state.review?.let { media ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = LumaColors.SurfaceHigh,
            title = { Text("Salvar esta captura?", color = Color.White) },
            text = {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(media.posterFile).size(900).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(14.dp)),
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmReview) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = vm::discardReview) { Text("Descartar", color = LumaColors.Muted) } },
        )
    }
}

// ------------------------------------------------------------------------ barra superior

@Composable
private fun TopBar(state: CameraUiState, vm: CameraViewModel, onOpenSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Flash
        val flashTint = when {
            state.mode == CaptureMode.LIVE_PHOTO -> Color.White.copy(alpha = 0.55f)
            state.flash == FlashMode.OFF -> Color.White
            else -> Color(0xFFFFD60A)
        }
        val shownFlash = if (state.mode == CaptureMode.LIVE_PHOTO) FlashMode.OFF else state.flash
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClick = vm::cycleFlash),
            contentAlignment = Alignment.Center,
        ) { FlashIcon(shownFlash, tint = flashTint) }

        ModePill(state, vm)

        Box(Modifier.width(1.dp).height(26.dp).background(LumaColors.Outline))

        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClick = vm::cycleTimer),
            contentAlignment = Alignment.Center,
        ) {
            TimerIcon(state.timer.seconds, tint = if (state.timer.seconds > 0) LumaColors.Blue else Color.White)
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClick = vm::toggleGrid),
            contentAlignment = Alignment.Center,
        ) { GridIcon(tint = if (state.grid) LumaColors.Purple else Color.White) }
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Settings, contentDescription = "Configurações", tint = Color.White, modifier = Modifier.size(26.dp)) }
    }
}

/** Selo "LIVE" no visor: amarelo com ponto pulsante quando a Live Photo está ativa. */
@Composable
private fun LiveBadge(active: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(800),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val yellow = Color(0xFFFFD60A)
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) yellow else Color(0x99000000))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(if (active) Color.Black.copy(alpha = pulse) else Color.White.copy(alpha = 0.6f)),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            if (active) "LIVE" else "LIVE DESLIGADA",
            color = if (active) Color.Black else Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Pílula com o modo atual; abre menu com os modos e as opções da Live Photo. */
@Composable
private fun ModePill(state: CameraUiState, vm: CameraViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF1A1A21))
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(50))
                .clickable { expanded = true }
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveIcon(size = 22.dp, tint = if (state.mode.isLive) LumaColors.Purple else Color.White)
            Spacer(Modifier.width(8.dp))
            Text(
                when (state.mode) {
                    CaptureMode.LIVE_PHOTO_FLASH -> "Live + Flash"
                    else -> state.mode.label
                },
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Color.White)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = LumaColors.SurfaceHigh,
        ) {
            CaptureMode.entries.reversed().forEach { mode ->
                val unavailable = mode.isLive && !state.liveAvailable
                DropdownMenuItem(
                    text = {
                        Text(
                            mode.label + if (unavailable) " (indisponível)" else "",
                            color = if (unavailable) LumaColors.Muted else Color.White,
                        )
                    },
                    trailingIcon = {
                        if (mode == state.mode) Icon(Icons.Filled.Check, null, tint = LumaColors.Purple)
                    },
                    onClick = { expanded = false; vm.selectMode(mode) },
                )
            }
            if (state.mode.isLive) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(LumaColors.Outline))
                Text(
                    "Duração da Live Photo", color = LumaColors.Muted, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
                )
                Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.luma.camera.settings.AppSettings.LIVE_DURATIONS.forEach { sec ->
                        val sel = sec == state.liveDurationSec
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) LumaColors.Purple else LumaColors.SurfaceHighest)
                                .clickable { vm.setLiveDuration(sec) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) { Text("$sec s", color = Color.White, fontSize = 14.sp) }
                    }
                }
                DropdownMenuItem(
                    text = { Text("Gravar som", color = if (state.micGranted) Color.White else LumaColors.Muted) },
                    trailingIcon = {
                        if (state.liveAudio && state.micGranted) Icon(Icons.Filled.Check, null, tint = LumaColors.Purple)
                    },
                    onClick = { vm.setLiveAudio(!state.liveAudio) },
                )
            }
        }
    }
}

// ----------------------------------------------------------------------- área do preview

@Composable
private fun PreviewArea(state: CameraUiState, vm: CameraViewModel, previewView: PreviewView) {
    val ratio = if (state.mode == CaptureMode.VIDEO) 9f / 16f else 3f / 4f
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Box(Modifier.aspectRatio(ratio).clip(RoundedCornerShape(18.dp))) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        // Gestos: toque para focar, pinça para zoom.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        focusPoint = offset
                        focusTick++
                        vm.focus(previewView.meteringPointFactory.createPoint(offset.x, offset.y))
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ -> if (zoom != 1f) vm.pinchZoom(zoom) }
                },
        )

        if (state.grid) GridOverlay(Modifier.fillMaxSize())

        focusPoint?.let { p ->
            val half = with(density) { 39.dp.toPx() }
            FocusIndicator(
                tick = focusTick,
                modifier = Modifier.offset { IntOffset((p.x - half).roundToInt(), (p.y - half).roundToInt()) },
            )
        }

        // Zoom (esquerda) e resolução (direita)
        InfoChip(
            Formatters.zoom(state.zoom),
            Modifier.align(Alignment.TopStart).padding(12.dp),
            onClick = vm::cycleZoom,
        )
        if (state.resolutionLabel.isNotEmpty()) {
            InfoChip(state.resolutionLabel, Modifier.align(Alignment.TopEnd).padding(12.dp))
        }

        if (state.recording) {
            RecordingBadge(Formatters.duration(state.recordingMs), Modifier.align(Alignment.TopCenter).padding(top = 14.dp))
        } else if (state.mode != CaptureMode.VIDEO) {
            // Indicador sempre visível: amarelo e pulsando = Live ligada; cinza riscado = desligada (toque para alternar).
            LiveBadge(
                active = state.mode.isLive,
                enabled = state.liveAvailable && !state.busy,
                onClick = {
                    vm.selectMode(if (state.mode.isLive) CaptureMode.PHOTO else CaptureMode.LIVE_PHOTO)
                },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            )
        }

        if (state.evSupported && state.evMax > state.evMin) {
            ExposureSlider(
                index = state.evIndex,
                min = state.evMin,
                max = state.evMax,
                onChange = vm::setExposureIndex,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
            )
        }

        if (!state.ready) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        }
    }
}

// -------------------------------------------------------------------------- painel inferior

@Composable
private fun BottomPanel(state: CameraUiState, vm: CameraViewModel, onOpenGallery: () -> Unit) {
    val locked = state.busy || state.recording
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.Black, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .padding(top = 10.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ModeSelector(
            selected = state.mode,
            enabled = !locked,
            liveAvailable = state.liveAvailable,
            onSelect = vm::selectMode,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LastThumbnail(state.latestPoster, onOpenGallery)
            ShutterButton(
                mode = state.mode,
                busy = state.busy,
                recording = state.recording,
                progress = state.progress,
                onClick = vm::onShutter,
            )
            FlipButton(enabled = !locked, onClick = vm::toggleLens)
        }
    }
}

@Composable
private fun LastThumbnail(path: String?, onClick: () -> Unit) {
    val context = LocalContext.current
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A1A21))
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        if (path != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(File(path)).size(160).crossfade(true).build(),
                contentDescription = "Última captura",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun FlipButton(enabled: Boolean, onClick: () -> Unit) {
    var turns by remember { mutableIntStateOf(0) }
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(turns) {
        if (turns > 0) rotation.animateTo(turns * 180f, tween(320))
    }
    GlassButton(
        onClick = { turns++; onClick() },
        size = 58.dp,
        enabled = enabled,
    ) {
        Box(Modifier.graphicsLayer { rotationZ = rotation.value }) { FlipCameraIcon(size = 32.dp) }
    }
}

// ----------------------------------------------------------------------------- mensagens

@Composable
private fun MessageToast(message: String?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(4500)
            onDone()
        }
    }
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Box(
            Modifier
                .systemBarsPadding()
                .padding(top = 70.dp, start = 24.dp, end = 24.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xEE22222B))
                .border(1.dp, LumaColors.Outline, RoundedCornerShape(16.dp))
                .clickable(onClick = onDone)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(message.orEmpty(), color = Color.White, fontSize = 14.sp)
        }
    }
}
