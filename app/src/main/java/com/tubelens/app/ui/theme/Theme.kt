package com.tubelens.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Good = Color(0xFF2FB673)
val Warn = Color(0xFFF0A235)
val Bad = Color(0xFFE5484D)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF7A5F),
    onPrimary = Color(0xFF2A0A03),
    primaryContainer = Color(0xFF5A1F12),
    onPrimaryContainer = Color(0xFFFFDAD2),
    secondary = Color(0xFF4FD1C0),
    onSecondary = Color(0xFF00201C),
    background = Color(0xFF111214),
    onBackground = Color(0xFFE8E8EA),
    surface = Color(0xFF111214),
    onSurface = Color(0xFFE8E8EA),
    surfaceVariant = Color(0xFF26282C),
    onSurfaceVariant = Color(0xFFB4B7BE),
    surfaceContainerLowest = Color(0xFF0C0D0F),
    surfaceContainerLow = Color(0xFF16181A),
    surfaceContainer = Color(0xFF1A1C1F),
    surfaceContainerHigh = Color(0xFF232529),
    surfaceContainerHighest = Color(0xFF2B2E32),
    outline = Color(0xFF5A5E66),
    outlineVariant = Color(0xFF32353A),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFD9411F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD2),
    onPrimaryContainer = Color(0xFF3A0B02),
    secondary = Color(0xFF00897B),
    onSecondary = Color.White,
    background = Color(0xFFF7F6F4),
    onBackground = Color(0xFF1A1B1E),
    surface = Color(0xFFF7F6F4),
    onSurface = Color(0xFF1A1B1E),
    surfaceVariant = Color(0xFFECEAE6),
    onSurfaceVariant = Color(0xFF55585E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFAF8),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF1EFEB),
    surfaceContainerHighest = Color(0xFFE9E6E1),
    outline = Color(0xFF8A8D93),
    outlineVariant = Color(0xFFE0DDD8),
)

@Composable
fun TubeLensTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}

fun scoreColor(score: Int): Color = when {
    score >= 70 -> Good
    score >= 45 -> Warn
    else -> Bad
}

fun outlierColor(multiple: Double): Color = when {
    multiple >= 2 -> Good
    multiple >= 0.8 -> Color.Unspecified
    multiple >= 0.5 -> Warn
    else -> Bad
}
