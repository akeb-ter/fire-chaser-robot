package com.firechaser.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ThemeTokens {
    val SurfaceBg = Color(0xFF0C0F14)
    val SurfacePanel = Color(0xFF141923)
    val SurfaceCard = Color(0xFF1B2230)
    val SurfaceElevated = Color(0xFF232C3D)
    val BorderSubtle = Color(0xFF2D384D)

    val TextPrimary = Color(0xFFF2F5FA)
    val TextSecondary = Color(0xFFB0BACB)
    val TextMuted = Color(0xFF7B879B)

    val AccentSafe = Color(0xFF2EBD6E)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentWater = Color(0xFF0EA5E9)
    val AccentWarn = Color(0xFFF59E0B)
    val AccentFlame = Color(0xFFEF4444)
    val AccentCriticalBg = Color(0xFF451216)

    val MonoValue = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        fontFeatureSettings = "tnum"
    )

    val MonoSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        fontFeatureSettings = "tnum"
    )
}
