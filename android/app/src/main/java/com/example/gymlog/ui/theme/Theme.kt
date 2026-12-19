package com.example.gymlog.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Жёлто-чёрная тема: чёрный фон и поверхности, жёлтые акценты, белый текст.
private val BlackYellowColors = darkColorScheme(
    primary = Color(0xFFFFD400),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF332B00),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFFFC400),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF3D3200),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFFFE066),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF3A3000),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0E0E0E),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1E1E1E),
    onSurfaceVariant = Color(0xFFEDEDED),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF121212),
    surfaceContainer = Color(0xFF161616),
    surfaceContainerHigh = Color(0xFF1F1F1F),
    surfaceContainerHighest = Color(0xFF292929),
    outline = Color(0xFF7A7A7A),
    outlineVariant = Color(0xFF3A3A3A),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF4A1414),
    onErrorContainer = Color(0xFFFFFFFF),
    inverseSurface = Color(0xFFFFD400),
    inverseOnSurface = Color(0xFF000000),
    inversePrimary = Color(0xFF3A3000),
    scrim = Color(0xFF000000)
)

@Composable
fun GymLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BlackYellowColors,
        content = content
    )
}
