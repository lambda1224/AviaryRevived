package com.aviary.revived.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Classic 2013-2014 Aviary Holo Dark / early Material Dark palette
object AviaryColors {
    val Background = Color(0xFF1A1A1A)
    val SurfaceDark = Color(0xFF111111)
    val SurfacePanel = Color(0xFF222222)
    val SurfaceElevated = Color(0xFF2B2B2B)
    val Divider = Color(0xFF333333)
    val HoloBlue = Color(0xFF33B5E5)
    val HoloBlueDark = Color(0xFF0099CC)
    val TextPrimary = Color(0xFFF2F2F2)
    val TextSecondary = Color(0xFF9E9E9E)
    val DangerRed = Color(0xFFFF4444)
    val SuccessGreen = Color(0xFF99CC00)
}

private val AviaryColorScheme = darkColorScheme(
    primary = AviaryColors.HoloBlue,
    onPrimary = Color.Black,
    secondary = AviaryColors.HoloBlueDark,
    background = AviaryColors.Background,
    onBackground = AviaryColors.TextPrimary,
    surface = AviaryColors.SurfacePanel,
    onSurface = AviaryColors.TextPrimary,
    surfaceVariant = AviaryColors.SurfaceElevated,
    onSurfaceVariant = AviaryColors.TextSecondary,
    outline = AviaryColors.Divider
)

@Composable
fun AviaryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AviaryColorScheme,
        content = content
    )
}
