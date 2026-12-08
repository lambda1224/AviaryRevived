package com.aviary.revived.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AviaryColors {
    val Background @Composable get() = MaterialTheme.colorScheme.surface
    val SurfaceDark @Composable get() = MaterialTheme.colorScheme.surfaceContainer
    val SurfaceElevated @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val Divider @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val HoloBlue @Composable get() = MaterialTheme.colorScheme.tertiary
    val CoralRed @Composable get() = MaterialTheme.colorScheme.primary
    val TextPrimary @Composable get() = MaterialTheme.colorScheme.onSurface
    val TextSecondary @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun AviaryTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
