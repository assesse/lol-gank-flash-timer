package com.duorank.gankflashtimer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HextechColors {
    val BgObsidian = Color(0xFF070B12)
    val SurfaceDark = Color(0xFF0F1724)
    val SurfaceElevated = Color(0xFF162133)
    val SurfaceCard = Color(0xFF121C2C)
    val BorderSubtle = Color(0xFF23324A)

    val HextechGold = Color(0xFFC8AA6E)
    val FlashGold = Color(0xFFFFD84D)
    val UltViolet = Color(0xFFC084FC)
    val UltVioletDeep = Color(0xFF7E22CE)
    val CosmicCyan = Color(0xFF38BDF8)
    val LucidityBlue = Color(0xFF60A5FA)

    val DangerCrimson = Color(0xFFFF3B5C)
    val DangerBg = Color(0xFF2B1019)
    val WarningAmber = Color(0xFFF59E0B)
    val WarningBg = Color(0xFF2A1D0D)
    val SafeEmerald = Color(0xFF10B981)
    val SafeBg = Color(0xFF0B221C)

    val TeamBlue = Color(0xFF3B82F6)
    val TeamRed = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val HextechDarkScheme = darkColorScheme(
    primary = HextechColors.HextechGold,
    onPrimary = Color(0xFF0A0E14),
    secondary = HextechColors.CosmicCyan,
    background = HextechColors.BgObsidian,
    surface = HextechColors.SurfaceDark,
    surfaceVariant = HextechColors.SurfaceElevated,
    onBackground = HextechColors.TextPrimary,
    onSurface = HextechColors.TextPrimary,
    error = HextechColors.DangerCrimson
)

@Composable
fun HextechTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HextechDarkScheme,
        content = content
    )
}
