package com.infinityx.scanner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object IX {
    val Bg = Color(0xFF0B0712)
    val Surface = Color(0xFF151020)
    val SurfaceHigh = Color(0xFF221836)
    val Lilac = Color(0xFFD9B8FF)
    val Purple = Color(0xFFB36DF2)
    val PurpleDeep = Color(0xFF8E2FC4)
    val TextHigh = Color(0xFFF1E9FB)
    val TextLow = Color(0xFFA99BC2)
    val OnPurple = Color(0xFF1E0A33)
    val Gradient: Brush = Brush.linearGradient(listOf(Color(0xFFE6C8FF), Color(0xFFB36DF2), Color(0xFF8E2FC4)))
}

private val scheme = darkColorScheme(
    primary = IX.Purple, onPrimary = IX.OnPurple,
    primaryContainer = Color(0xFF3B1D63), onPrimaryContainer = IX.Lilac,
    background = IX.Bg, onBackground = IX.TextHigh,
    surface = IX.Surface, onSurface = IX.TextHigh,
    surfaceVariant = IX.SurfaceHigh, onSurfaceVariant = IX.TextLow,
    outline = Color(0xFF4A3A66)
)

private val type = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.2.sp)
)

@Composable
fun InfinityXTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
