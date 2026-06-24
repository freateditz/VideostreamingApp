package com.example.videostreamingapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2A1F66),
    onPrimaryContainer = Color(0xFFE7DEFF),

    secondary = BrandSecondary,
    onSecondary = Color(0xFF003733),
    secondaryContainer = Color(0xFF005049),
    onSecondaryContainer = Color(0xFFB6FFF7),

    tertiary = BrandTertiary,
    onTertiary = Color(0xFF3B0014),
    tertiaryContainer = Color(0xFF7A1F36),
    onTertiaryContainer = Color(0xFFFFD9E0),

    background = Surface0,
    onBackground = OnSurfaceHigh,
    surface = Surface1,
    onSurface = OnSurfaceHigh,
    surfaceVariant = Surface2,
    onSurfaceVariant = OnSurfaceMid,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface3,

    outline = Color(0xFF2E3344),
    outlineVariant = Divider,

    error = Color(0xFFFF6B6B),
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    secondary = BrandSecondary,
    onSecondary = Color(0xFF003733),
    tertiary = BrandTertiary,
    onTertiary = Color.White,
    background = Color(0xFFFAFBFF),
    onBackground = Color(0xFF111321),
    surface = Color.White,
    onSurface = Color(0xFF111321),
    surfaceVariant = Color(0xFFEFF0F6),
    onSurfaceVariant = Color(0xFF46495A),
    outline = Color(0xFFC4C7D2)
)

@Composable
fun VideoStreamingappTheme(
    darkTheme: Boolean = true, // dark by default for a streaming-app feel
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content
    )
}