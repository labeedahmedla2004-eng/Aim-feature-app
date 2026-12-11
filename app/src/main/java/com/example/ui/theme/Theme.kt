package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TacticalDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = TacticalAmber,
    onSecondary = OnAmber,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = TacticalAmber,
    tertiary = EmeraldHit,
    onTertiary = ObsidianBackground,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldHit,
    error = CrimsonMiss,
    onError = IceWhite,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonMiss,
    background = ObsidianBackground,
    onBackground = IceWhite,
    surface = TacticalSurface,
    onSurface = IceWhite,
    surfaceVariant = TacticalSurfaceElevated,
    onSurfaceVariant = SteelMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = TacticalSurface,
    surfaceContainer = TacticalSurfaceElevated,
    surfaceContainerHigh = TacticalSurfaceHighest,
    surfaceContainerHighest = TacticalSurfaceHighest,
    outline = TacticalBorder,
    outlineVariant = TacticalBorder.copy(alpha = 0.55f),
)

val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun VanguardAimTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography = VanguardTypography,
        shapes = TacticalShapes,
        content = content
    )
}
