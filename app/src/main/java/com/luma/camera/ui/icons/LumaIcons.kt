package com.luma.camera.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luma.camera.flash.FlashMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Ícones próprios do Luma desenhados em Canvas (consistentes e sem dependências extras). */

private fun DrawScope.bolt(color: Color) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(0.58f * w, 0.04f * h)
        lineTo(0.22f * w, 0.56f * h)
        lineTo(0.46f * w, 0.56f * h)
        lineTo(0.40f * w, 0.96f * h)
        lineTo(0.78f * w, 0.40f * h)
        lineTo(0.54f * w, 0.40f * h)
        close()
    }
    drawPath(path, color)
}

@Composable
fun FlashIcon(mode: FlashMode, modifier: Modifier = Modifier, size: Dp = 26.dp, tint: Color = Color.White) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            bolt(tint)
            if (mode == FlashMode.OFF) {
                val w = this.size.width
                val h = this.size.height
                drawLine(Color.Black, Offset(0.10f * w, 0.10f * h), Offset(0.90f * w, 0.90f * h), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                drawLine(tint, Offset(0.10f * w, 0.10f * h), Offset(0.90f * w, 0.90f * h), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        if (mode == FlashMode.AUTO) {
            Text(
                "A", color = tint, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }
}

@Composable
fun LiveIcon(modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f
        drawCircle(
            tint, radius = r * 0.92f, center = c,
            style = Stroke(width = r * 0.12f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * 0.1f, r * 0.2f))),
        )
        drawCircle(tint, radius = r * 0.58f, center = c, style = Stroke(width = r * 0.14f))
        drawCircle(tint, radius = r * 0.26f, center = c)
    }
}

@Composable
fun GridIcon(modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val step = this.size.width / 3f
        val d = step * 0.5f
        for (i in 0 until 3) for (j in 0 until 3) {
            drawRoundRect(
                tint,
                topLeft = Offset(i * step + (step - d) / 2f, j * step + (step - d) / 2f),
                size = Size(d, d),
                cornerRadius = CornerRadius(d * 0.25f),
            )
        }
    }
}

@Composable
fun TimerIcon(seconds: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = Color.White) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = this.size.width
            val sw = 2.dp.toPx()
            val c = Offset(w / 2f, w * 0.56f)
            val r = w * 0.38f
            drawCircle(tint, r, c, style = Stroke(sw))
            drawLine(tint, Offset(w * 0.42f, w * 0.06f), Offset(w * 0.58f, w * 0.06f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(tint, Offset(w / 2f, w * 0.06f), Offset(w / 2f, c.y - r), strokeWidth = sw)
            if (seconds == 0) {
                drawLine(tint, c, Offset(c.x + r * 0.5f, c.y - r * 0.45f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
        if (seconds > 0) {
            Text(
                "$seconds", color = tint, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
fun FlipCameraIcon(modifier: Modifier = Modifier, size: Dp = 30.dp, tint: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension * 0.42f
        val sw = 2.2.dp.toPx()
        // lente central
        drawCircle(tint, r * 0.42f, c, style = Stroke(sw))
        // dois arcos com setas
        for (start in listOf(205f, 25f)) {
            val sweep = 125f
            drawArc(
                tint, startAngle = start, sweepAngle = sweep, useCenter = false,
                topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2),
                style = Stroke(sw, cap = StrokeCap.Round),
            )
            val endAngle = Math.toRadians((start + sweep).toDouble())
            val p = Offset(c.x + (r * cos(endAngle)).toFloat(), c.y + (r * sin(endAngle)).toFloat())
            val tangent = Offset((-sin(endAngle)).toFloat(), cos(endAngle).toFloat())
            val len = r * 0.42f
            for (sign in listOf(1, -1)) {
                val a = sign * 0.62 // ~35°
                val bx = -tangent.x
                val by = -tangent.y
                val rx = (bx * cos(a) - by * sin(a)).toFloat()
                val ry = (bx * sin(a) + by * cos(a)).toFloat()
                drawLine(tint, p, Offset(p.x + rx * len, p.y + ry * len), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
fun PauseIcon(modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val bar = w * 0.22f
        drawRoundRect(tint, Offset(w * 0.22f, w * 0.14f), Size(bar, w * 0.72f), CornerRadius(bar * 0.3f))
        drawRoundRect(tint, Offset(w * 0.56f, w * 0.14f), Size(bar, w * 0.72f), CornerRadius(bar * 0.3f))
    }
}

@Composable
fun SunIcon(modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = Color.White) {
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f
        val sw = 1.6.dp.toPx()
        drawCircle(tint, r * 0.36f, c, style = Stroke(sw))
        drawCircle(tint, r * 0.18f, c)
        for (i in 0 until 8) {
            val a = i * PI / 4
            val s = Offset(c.x + (r * 0.62f * cos(a)).toFloat(), c.y + (r * 0.62f * sin(a)).toFloat())
            val e = Offset(c.x + (r * 0.92f * cos(a)).toFloat(), c.y + (r * 0.92f * sin(a)).toFloat())
            drawLine(tint, s, e, strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

/** Selo "LIVE" para miniaturas. */
@Composable
fun LiveBadgeIcon(modifier: Modifier = Modifier, size: Dp = 18.dp, tint: Color = Color.White) = LiveIcon(modifier, size, tint)
