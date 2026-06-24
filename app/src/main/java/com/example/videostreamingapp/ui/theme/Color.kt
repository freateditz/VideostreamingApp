package com.example.videostreamingapp.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand
val BrandPrimary = Color(0xFF7C5CFF)        // electric violet
val BrandSecondary = Color(0xFF00E0D1)      // mint cyan
val BrandTertiary = Color(0xFFFF6B81)       // coral

// Surfaces — layered dark scheme
val Surface0 = Color(0xFF06070B)            // page background
val Surface1 = Color(0xFF0E1018)            // raised card
val Surface2 = Color(0xFF161A26)            // nested card
val Surface3 = Color(0xFF1F2433)            // hover / active

// On-surface
val OnSurfaceHigh = Color(0xFFF2F4FB)       // primary text
val OnSurfaceMid = Color(0xFFA6ACBD)        // secondary text
val OnSurfaceLow = Color(0xFF6C7384)        // tertiary text

// Strokes / dividers
val Divider = Color(0x1FFFFFFF)

// Gradients
val HeroGradient = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color(0x66000000),
        Color(0xCC000000),
        Surface0
    )
)

val CardOverlayGradient = Brush.verticalGradient(
    colors = listOf(Color.Transparent, Color(0xCC000000))
)

val AccentGradient = Brush.linearGradient(
    colors = listOf(BrandPrimary, BrandTertiary)
)