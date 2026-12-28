package com.telecon.gcheck.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.telecon.gcheck.model.ProbeStatus

object GcheckColors {
    val DeepSlate = Color(0xFF0F172A)
    val Slate800 = Color(0xFF1E293B)
    val Slate800Soft = Color(0xCC1E293B)
    val Slate700 = Color(0xFF334155)
    val Slate500 = Color(0xFF64748B)
    val Slate400 = Color(0xFF94A3B8)
    val TextPrimary = Color(0xFFE2E8F0)
    val TextSecondary = Color(0xFFCBD5E1)

    val PrimaryBlue = Color(0xFF3B82F6)
    val PrimaryBlueHover = Color(0xFF4F8EF7)

    val Green = Color(0xFF22C55E)
    val GreenText = Color(0xFF4ADE80)
    val GreenBg = Color(0x1F22C55E)

    val Amber = Color(0xFFF59E0B)
    val AmberText = Color(0xFFFBBF24)
    val AmberBg = Color(0x1FF59E0B)

    val Red = Color(0xFFEF4444)
    val RedText = Color(0xFFF87171)
    val RedBg = Color(0x1FEF4444)

    val BorderSubtle = Color(0x0FFFFFFF)
    val BorderCard = Color(0x14FFFFFF)
    val BorderStrong = Color(0x24FFFFFF)

    fun dotColor(status: ProbeStatus): Color = when (status) {
        ProbeStatus.PASS -> Green
        ProbeStatus.WARN -> Amber
        ProbeStatus.FAIL -> Red
        ProbeStatus.LOADING -> PrimaryBlue
        ProbeStatus.SKIP, ProbeStatus.IDLE -> Slate500
    }

    fun textColor(status: ProbeStatus): Color = when (status) {
        ProbeStatus.PASS -> GreenText
        ProbeStatus.WARN -> AmberText
        ProbeStatus.FAIL -> RedText
        ProbeStatus.LOADING -> PrimaryBlueHover
        ProbeStatus.SKIP, ProbeStatus.IDLE -> Slate400
    }

    fun badgeBg(status: ProbeStatus): Color = when (status) {
        ProbeStatus.PASS -> GreenBg
        ProbeStatus.WARN -> AmberBg
        ProbeStatus.FAIL -> RedBg
        ProbeStatus.LOADING -> Color(0x243B82F6)
        ProbeStatus.SKIP, ProbeStatus.IDLE -> Color(0x1A64748B)
    }
}

private val DarkScheme = darkColorScheme(
    primary = GcheckColors.PrimaryBlue,
    onPrimary = Color.White,
    secondary = GcheckColors.PrimaryBlueHover,
    onSecondary = Color.White,
    background = GcheckColors.DeepSlate,
    onBackground = GcheckColors.TextPrimary,
    surface = GcheckColors.Slate800,
    onSurface = GcheckColors.TextPrimary,
    surfaceVariant = GcheckColors.Slate700,
    onSurfaceVariant = GcheckColors.Slate400,
    error = GcheckColors.Red,
    onError = Color.White,
    outline = GcheckColors.BorderStrong
)

@Composable
fun GcheckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        content = content
    )
}
