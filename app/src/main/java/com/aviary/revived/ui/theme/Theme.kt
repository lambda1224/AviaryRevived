package com.aviary.revived.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Exact classic Aviary dark slate + coral red + gallery cyan palette
object AviaryColors {
    val Background = Color(0xFF1C2327)
    val SurfaceDark = Color(0xFF263238)
    val SurfacePanel = Color(0xFF212B30)
    val SurfaceElevated = Color(0xFF2F3B42)
    val Divider = Color(0xFF36434A)
    val HoloBlue = Color(0xFF03A9F4)
    val CoralRed = Color(0xFFEF5350)
    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFFB0BEC5)
    val DangerRed = Color(0xFFFF4444)
}

private val AviaryColorScheme = darkColorScheme(
    primary = AviaryColors.CoralRed,
    onPrimary = Color.White,
    secondary = AviaryColors.HoloBlue,
    background = AviaryColors.Background,
    onBackground = AviaryColors.TextPrimary,
    surface = AviaryColors.SurfaceDark,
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
