package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorElevatedSurface = androidx.compose.ui.graphics.Color(0xFF213041)

private val VoltMateDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = EmeraldCharge,
    onSecondary = ObsidianVoid,
    secondaryContainer = EmeraldChargeContainer,
    onSecondaryContainer = EmeraldCharge,
    tertiary = SuperchargerAmber,
    onTertiary = ObsidianVoid,
    tertiaryContainer = SuperchargerAmberContainer,
    onTertiaryContainer = SuperchargerAmber,
    error = VampireCrimson,
    onError = IceWhite,
    errorContainer = VampireCrimsonContainer,
    onErrorContainer = VampireCrimson,
    background = ObsidianSurface,
    onBackground = IceWhite,
    surface = ObsidianSurface,
    onSurface = IceWhite,
    surfaceVariant = CarbonCard,
    onSurfaceVariant = SteelMuted,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = CarbonCard,
    surfaceContainerHigh = CarbonCardElevated,
    surfaceContainerHighest = ColorElevatedSurface,
    outline = CarbonBorder,
    outlineVariant = SteelSubtle
)

val VoltMateShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VoltMateTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VoltMateDarkColorScheme,
        typography = VoltMateTypography,
        shapes = VoltMateShapes,
        content = content
    )
}
