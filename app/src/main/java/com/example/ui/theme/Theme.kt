package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LumoraDarkColorScheme = darkColorScheme(
    primary = LumoraYellow,
    onPrimary = LumoraBlack,
    primaryContainer = LumoraYellowDim,
    onPrimaryContainer = LumoraYellow,
    secondary = LumoraWhite,
    onSecondary = LumoraBlack,
    secondaryContainer = LumoraSurfaceElevated,
    onSecondaryContainer = LumoraWhite,
    tertiary = LumoraAmber,
    onTertiary = LumoraBlack,
    background = LumoraBlack,
    onBackground = LumoraWhite,
    surface = LumoraObsidian,
    onSurface = LumoraWhite,
    surfaceVariant = LumoraSurface,
    onSurfaceVariant = LumoraSilver,
    surfaceContainerLowest = LumoraBlack,
    surfaceContainerLow = LumoraObsidian,
    surfaceContainer = LumoraSurface,
    surfaceContainerHigh = LumoraSurfaceElevated,
    surfaceContainerHighest = LumoraSurfaceVariant,
    outline = LumoraDivider,
    outlineVariant = LumoraSurfaceVariant,
    error = LumoraRed,
    onError = LumoraWhite
)

val LumoraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LumoraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LumoraDarkColorScheme,
        typography = LumoraTypography,
        shapes = LumoraShapes,
        content = content
    )
}
