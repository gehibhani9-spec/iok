package com.holoai.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HoloColors {
    val DeepSpace = Color(0xFF040712)
    val GlassSurface = Color(0xB30F1733)
    val GlassCard = Color(0xCC162044)
    val HoloCyan = Color(0xFF22D3EE)
    val HoloViolet = Color(0xFFA855F7)
    val HoloEmerald = Color(0xFF10B981)
    val HoloWarn = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFEAF2FF)
    val TextMuted = Color(0xFF94A3B8)
    val BorderGlow = Color(0x5522D3EE)
}

private val HoloColorScheme = darkColorScheme(
    primary = HoloColors.HoloCyan,
    secondary = HoloColors.HoloViolet,
    tertiary = HoloColors.HoloEmerald,
    background = HoloColors.DeepSpace,
    surface = HoloColors.GlassSurface,
    surfaceVariant = HoloColors.GlassCard,
    onPrimary = Color(0xFF021019),
    onSecondary = Color.White,
    onBackground = HoloColors.TextPrimary,
    onSurface = HoloColors.TextPrimary,
    onSurfaceVariant = HoloColors.TextMuted
)

@Composable
fun HoloTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HoloColorScheme,
        content = content
    )
}
