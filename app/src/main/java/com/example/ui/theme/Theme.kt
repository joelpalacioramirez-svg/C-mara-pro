package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorOutlineSubtle = androidx.compose.ui.graphics.Color(0xFF1F242E)

private val OpticaDarkColorScheme = darkColorScheme(
    primary = ShutterAmber,
    onPrimary = ObsidianBlack,
    primaryContainer = ShutterAmberSoft,
    onPrimaryContainer = ShutterAmber,
    secondary = OpticalCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = OpticalCyanSoft,
    onSecondaryContainer = OpticalCyan,
    tertiary = CinemaRed,
    onTertiary = TextPrimary,
    tertiaryContainer = CinemaRedSoft,
    onTertiaryContainer = CinemaRed,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ViewfinderBg,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceCard,
    outline = HairlineBorder,
    outlineVariant = ColorOutlineSubtle
)

private val OpticaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OpticaProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OpticaDarkColorScheme,
        typography = OpticaTypography,
        shapes = OpticaShapes,
        content = content
    )
}
