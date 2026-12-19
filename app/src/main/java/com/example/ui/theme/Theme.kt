package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioTeal,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = StudioTealContainerDark,
    onPrimaryContainer = StudioTeal,
    secondary = StudioAmber,
    onSecondary = Color(0xFF2D1903),
    secondaryContainer = StudioAmberContainerDark,
    onSecondaryContainer = StudioAmber,
    tertiary = StudioIndigo,
    onTertiary = Color(0xFF15183C),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StudioRose,
    onError = Color.White,
    errorContainer = StudioRoseContainerDark,
    onErrorContainer = StudioRose
)

private val StudioLightColorScheme = lightColorScheme(
    primary = StudioTealDark,
    onPrimary = Color.White,
    primaryContainer = StudioTealContainerLight,
    onPrimaryContainer = Color(0xFF115E59),
    secondary = StudioAmberDark,
    onSecondary = Color.White,
    secondaryContainer = StudioAmberContainerLight,
    onSecondaryContainer = Color(0xFF92400E),
    tertiary = Color(0xFF4F46E5),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = StudioRoseContainerLight,
    onErrorContainer = Color(0xFF9F1239)
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VoiceMasterTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = StudioShapes,
        content = content
    )
}
