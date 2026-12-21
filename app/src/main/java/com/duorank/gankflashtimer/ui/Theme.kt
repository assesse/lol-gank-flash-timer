package com.duorank.gankflashtimer.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object AppShapes {
    val Card = RoundedCornerShape(10.dp)
    val Control = RoundedCornerShape(7.dp)
    val Chip = RoundedCornerShape(5.dp)
}

object HextechColors {
    // Tactical OLED Cockpit neutrals (Option A)
    val BgObsidian = Color(0xFF040507)
    val SurfaceDark = Color(0xFF0A0D12)
    val SurfaceCard = Color(0xFF0F131A)
    val SurfaceElevated = Color(0xFF161C26)
    val BorderSubtle = Color(0xFF1E2633)
    val BorderStrong = Color(0xFF2E3A4D)

    // Primary crisp ice accent (aliased to HextechGold for existing callers)
    val PrimaryAccent = Color(0xFFE2E8F0)
    val OnAccent = Color(0xFF040507)
    val HextechGold = PrimaryAccent

    // Semantic signal colors (lit only when active/cooling/alerting)
    val FlashGold = Color(0xFFFFD038)
    val UltViolet = Color(0xFFA855F7)
    val UltVioletDeep = Color(0xFF7E22CE)
    val UltSurface = Color(0xFF1A102B)
    val CosmicCyan = Color(0xFF22D3EE)
    val CyanSurface = Color(0xFF0A2029)
    val LucidityBlue = Color(0xFF3B82F6)

    val DangerCrimson = Color(0xFFFF2E4C)
    val DangerBg = Color(0xFF240B11)
    val DangerBorder = Color(0xFF7F1D2B)
    val DangerTextSoft = Color(0xFFFCA5A5)
    val WarningAmber = Color(0xFFFF9F1C)
    val WarningBg = Color(0xFF241707)
    val SafeEmerald = Color(0xFF10B981)
    val SafeBg = Color(0xFF091F18)

    val TeamBlue = Color(0xFF3B82F6)
    val TeamRed = Color(0xFFEF4444)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val HextechDarkScheme = darkColorScheme(
    primary = HextechColors.PrimaryAccent,
    onPrimary = HextechColors.OnAccent,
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
