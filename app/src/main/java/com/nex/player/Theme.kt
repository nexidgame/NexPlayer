package com.nex.player

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5EFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E4FF),
    onPrimaryContainer = Color(0xFF00205F),
    secondary = Color(0xFF3F6BFF),
    onSecondary = Color.White,
    background = Color(0xFFF2F5FF),
    onBackground = Color(0xFF0E1530),
    surface = Color.White,
    onSurface = Color(0xFF0E1530),
    surfaceVariant = Color(0xFFE3E9FA),
    onSurfaceVariant = Color(0xFF4A5578),
    outline = Color(0xFF8A94B5),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5B8CFF),
    onPrimary = Color(0xFF00133F),
    primaryContainer = Color(0xFF1B3FB3),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFF7FA3FF),
    onSecondary = Color(0xFF00133F),
    background = Color(0xFF0A0F1F),
    onBackground = Color(0xFFE6EBFF),
    surface = Color(0xFF121A33),
    onSurface = Color(0xFFE6EBFF),
    surfaceVariant = Color(0xFF1C2646),
    onSurfaceVariant = Color(0xFFA9B4D8),
    outline = Color(0xFF6B7699),
)

@Composable
fun NexTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}

/** Warna bar atas: biru pekat (tidak pucat) di mode terang maupun gelap. */
@Composable
fun barColor(): Color = if (isSystemInDarkTheme()) Color(0xFF1A3AA6) else Color(0xFF1F5EFF)
