package com.abdo.dawak.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

private val Green = Color(0xFF0F7A5F)
private val GreenLight = Color(0xFF7FD3B8)

private val LightScheme = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    secondary = Green,
    surface = Color(0xFFFFFFFF),
    background = Color(0xFFF4F5F6),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1C1D),
    onSurfaceVariant = Color(0xFF5F6368),
    outline = Color(0xFFDADCE0),
)

private val DarkScheme = darkColorScheme(
    primary = GreenLight,
    onPrimary = Color(0xFF00382A),
    secondary = GreenLight,
    surface = Color(0xFF16181A),
    background = Color(0xFF0F1113),
    surfaceVariant = Color(0xFF1D2023),
    onSurface = Color(0xFFE6E8EA),
    onSurfaceVariant = Color(0xFFAEB3B8),
    outline = Color(0xFF3A3F44),
)

private val DawakTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp),
    titleMedium = TextStyle(fontSize = 18.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 20.sp),
)

/** mode: 0 = follow the system, 1 = light, 2 = dark. */
@Composable
fun DawakTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = DawakTypography,
        content = content,
    )
}
