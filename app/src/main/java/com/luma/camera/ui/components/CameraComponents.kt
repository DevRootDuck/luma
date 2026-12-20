package com.luma.camera.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.camera.capture.CaptureMode
import com.luma.camera.ui.icons.SunIcon
import com.luma.camera.ui.theme.LumaColors
import kotlin.math.roundToInt

/** Botão circular translúcido usado na câmera. */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 46.dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF1A1A21))
            .border(1.dp, LumaColors.Outline, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Seletor de modos com sublinhado em gradiente. */
@Composable
fun ModeSelector(
    selected: CaptureMode,
    enabled: Boolean,
    liveAvailable: Boolean,
    onSelect: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.Top) {
        CaptureMode.entries.forEach { mode ->
            val weight = when (mode) {
                CaptureMode.VIDEO -> 0.8f
                CaptureMode.PHOTO -> 0.8f
                CaptureMode.LIVE_PHOTO -> 1.15f
                CaptureMode.LIVE_PHOTO_FLASH -> 1.4f
            }
            val isSelected = mode == selected
            val unavailable = mode.isLive && !liveAvailable
            val underline by animateDpAsState(if (isSelected) 30.dp else 0.dp, tween(220), label = "underline")
            Column(
                Modifier
                    .weight(weight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = enabled,
                    ) { onSelect(mode) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(40.dp).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                    Text(
                        mode.label,
                        color = when {
                            isSelected -> Color.White
                            unavailable -> LumaColors.Muted.copy(alpha = 0.4f)
                            else -> LumaColors.Muted
                        },
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Box(Modifier.height(3.dp).width(underline).background(LumaColors.Accent, RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** Botão de captura com anel de progresso (pós-roll da Live Photo) e estado de gravação. */
@Composable
fun ShutterButton(
    mode: CaptureMode,
    busy: Boolean,
    recording: Boolean,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(90), label = "press")
    val inner by animateDpAsState(
        when {
            recording -> 32.dp
            busy && progress != null -> 54.dp
            else -> 64.dp
        },
        tween(180), label = "inner",
    )
    Box(
        modifier
            .size(84.dp)
            .scale(scale)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawCircle(Color.White, radius = size.minDimension / 2f - inset, style = Stroke(stroke))
            if (progress != null) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(LumaColors.Purple, LumaColors.Blue, LumaColors.Purple)),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke * 1.5f, cap = StrokeCap.Round),
                )
            }
        }
        val shape = if (mode == CaptureMode.VIDEO && recording) RoundedCornerShape(9.dp) else CircleShape
        Box(
            Modifier
                .size(inner)
                .clip(shape)
                .background(if (mode == CaptureMode.VIDEO) LumaColors.Red else Color.White),
        )
    }
}

/** Grade de composição (regra dos terços). */
@Composable
fun GridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val color = Color.White.copy(alpha = 0.35f)
        val sw = 1.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3f
            val y = size.height * i / 3f
            drawLine(color, Offset(x, 0f), Offset(x, size.height), sw)
            drawLine(color, Offset(0f, y), Offset(size.width, y), sw)
        }
    }
}

/** Controle vertical de exposição (compensação EV). Toque duplo restaura 0. */
@Composable
fun ExposureSlider(
    index: Int,
    min: Int,
    max: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackHeight = 190.dp
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        SunIcon(size = 22.dp)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .height(trackHeight)
                .width(40.dp)
                .pointerInput(min, max) {
                    fun set(y: Float) {
                        val frac = (y / size.height).coerceIn(0f, 1f)
                        onChange((max - frac * (max - min)).roundToInt())
                    }
                    detectDragGestures(
                        onDragStart = { set(it.y) },
                        onDrag = { change, _ -> change.consume(); set(change.position.y) },
                    )
                }
                .pointerInput(min, max) {
                    detectTapGestures(
                        onDoubleTap = { onChange(0) },
                        onTap = { o -> onChange((max - (o.y / size.height).coerceIn(0f, 1f) * (max - min)).roundToInt()) },
                    )
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, 0f), Offset(cx, size.height), 2.dp.toPx(), StrokeCap.Round)
                val range = (max - min).coerceAtLeast(1)
                val frac = (max - index).toFloat() / range
                val r = 8.dp.toPx()
                val y = (frac * size.height).coerceIn(r, size.height - r)
                drawCircle(Color.White, r, Offset(cx, y))
            }
        }
    }
}

/** Colchetes de foco que aparecem onde o usuário tocou. */
@Composable
fun FocusIndicator(tick: Int, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(1.3f) }
    LaunchedEffect(tick) {
        alpha.snapTo(1f)
        scale.snapTo(1.3f)
        scale.animateTo(1f, tween(180))
        kotlinx.coroutines.delay(900)
        alpha.animateTo(0f, tween(350))
    }
    Canvas(modifier.size(78.dp).scale(scale.value).alpha(alpha.value)) {
        val c = Color.White
        val sw = 2.dp.toPx()
        val len = size.width * 0.22f
        val w = size.width
        val h = size.height
        // cantos
        drawLine(c, Offset(0f, 0f), Offset(len, 0f), sw); drawLine(c, Offset(0f, 0f), Offset(0f, len), sw)
        drawLine(c, Offset(w, 0f), Offset(w - len, 0f), sw); drawLine(c, Offset(w, 0f), Offset(w, len), sw)
        drawLine(c, Offset(0f, h), Offset(len, h), sw); drawLine(c, Offset(0f, h), Offset(0f, h - len), sw)
        drawLine(c, Offset(w, h), Offset(w - len, h), sw); drawLine(c, Offset(w, h), Offset(w, h - len), sw)
    }
}

/** Pílula pequena com texto, usada para zoom/resolução/mensagens. */
@Composable
fun InfoChip(text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val base = modifier
        .clip(RoundedCornerShape(50))
        .background(Color(0xCC15151B))
        .border(1.dp, LumaColors.Outline, RoundedCornerShape(50))
    Box(
        if (onClick != null) base.clickable(onClick = onClick) else base,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun RecordingBadge(text: String, modifier: Modifier = Modifier) {
    val blink = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            blink.animateTo(0.25f, tween(600))
            blink.animateTo(1f, tween(600))
        }
    }
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xCC15151B))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(9.dp).alpha(blink.value).clip(CircleShape).background(LumaColors.Red))
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
