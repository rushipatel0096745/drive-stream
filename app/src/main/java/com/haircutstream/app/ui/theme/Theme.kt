package com.haircutstream.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val YtBackground = Color(0xFF0F0F0F)
val YtSurface = Color(0xFF1A1A1A)
val YtSurfaceVariant = Color(0xFF272727)
val YtRed = Color(0xFFFF0033)
val YtTextPrimary = Color(0xFFF1F1F1)
val YtTextSecondary = Color(0xFFAAAAAA)
val YtBadgeIndian = Color(0xFFE65100)
val YtBadgeGirls = Color(0xFFAD1457)

private val DarkColorScheme = darkColorScheme(
    primary = YtRed,
    onPrimary = Color.White,
    secondary = YtSurfaceVariant,
    onSecondary = YtTextPrimary,
    background = YtBackground,
    onBackground = YtTextPrimary,
    surface = YtSurface,
    onSurface = YtTextPrimary,
    surfaceVariant = YtSurfaceVariant,
    onSurfaceVariant = YtTextSecondary
)

@Composable
fun HaircutStreamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
