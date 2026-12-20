package com.luma.camera.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.luma.camera.settings.ThemeMode

/** Paleta do Luma: preto profundo com detalhes em roxo e azul, vindos do ícone. */
object LumaColors {
    val Black = Color(0xFF000000)
    val Surface = Color(0xFF0B0B10)
    val SurfaceHigh = Color(0xFF17171E)
    val SurfaceHighest = Color(0xFF22222B)
    val Outline = Color(0xFF2E2E39)
    val Purple = Color(0xFF8B6CFF)
    val Blue = Color(0xFF3FA9FF)
    val Red = Color(0xFFFF3B30)
    val Muted = Color(0xFF9A9AA8)
    val White = Color(0xFFFFFFFF)

    val Accent: Brush get() = Brush.linearGradient(listOf(Purple, Blue))
}

private val DarkScheme = darkColorScheme(
    primary = LumaColors.Purple,
    onPrimary = Color.White,
    secondary = LumaColors.Blue,
    background = LumaColors.Black,
    onBackground = Color.White,
    surface = LumaColors.Surface,
    onSurface = Color.White,
    surfaceVariant = LumaColors.SurfaceHigh,
    onSurfaceVariant = LumaColors.Muted,
    outline = LumaColors.Outline,
    error = LumaColors.Red,
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF6A4DF0),
    onPrimary = Color.White,
    secondary = Color(0xFF1C86D8),
    background = Color(0xFFF6F6FA),
    onBackground = Color(0xFF0B0B10),
    surface = Color.White,
    onSurface = Color(0xFF0B0B10),
    surfaceVariant = Color(0xFFE9E9F1),
    onSurfaceVariant = Color(0xFF5E5E6C),
    outline = Color(0xFFCFCFDB),
    error = Color(0xFFD7261C),
)

@Composable
fun LumaTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}

/** A câmera é sempre escura, independentemente do tema escolhido. */
@Composable
fun LumaDarkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme, content = content)
}
