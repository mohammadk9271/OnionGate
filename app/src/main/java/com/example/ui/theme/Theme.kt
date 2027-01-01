package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OnionGateColorScheme = darkColorScheme(
    primary = AmethystPrimary,
    onPrimary = OnAmethyst,
    primaryContainer = AmethystContainer,
    onPrimaryContainer = TextPrimary,
    secondary = EmeraldActive,
    onSecondary = VoidBackground,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldActive,
    tertiary = AmberBootstrap,
    onTertiary = VoidBackground,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberBootstrap,
    background = VoidBackground,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBackground,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    surfaceContainerHighest = OutlineSubtle,
    outline = OutlineSubtle,
    outlineVariant = SurfaceContainerHigh,
    error = CoralError,
    onError = VoidBackground,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError
)

private val OnionGateShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun OnionGateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OnionGateColorScheme,
        typography = AppTypography,
        shapes = OnionGateShapes,
        content = content
    )
}
