package com.jcmr5720.mel.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MelColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = DarkBg,
    secondary = NeonPurple,
    onSecondary = DarkBg,
    background = DarkBg,
    onBackground = TextPrimary,
    surface = GlassBg,
    onSurface = TextPrimary,
    surfaceVariant = GlassBg,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    error = SignalRed,
    onError = DarkBg
)

@Composable
fun MelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MelColorScheme, typography = Typography, content = content)
}
