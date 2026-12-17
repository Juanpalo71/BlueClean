package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BlueCleanLightColorScheme = lightColorScheme(
    primary = BlueCleanPrimary,
    onPrimary = OnBlueCleanPrimary,
    primaryContainer = BlueCleanPrimaryContainer,
    onPrimaryContainer = OnBlueCleanPrimaryContainer,
    secondary = BlueCleanSecondary,
    onSecondary = OnBlueCleanSecondary,
    secondaryContainer = BlueCleanSecondaryContainer,
    onSecondaryContainer = OnBlueCleanSecondaryContainer,
    tertiary = BlueCleanTertiary,
    onTertiary = OnBlueCleanTertiary,
    tertiaryContainer = BlueCleanTertiaryContainer,
    onTertiaryContainer = OnBlueCleanTertiaryContainer,
    error = ErrorRed,
    onError = OnErrorRed,
    errorContainer = ErrorContainerRed,
    onErrorContainer = OnErrorContainerRed,
    background = PureWhite,
    onBackground = OnWhiteInk,
    surface = PureWhite,
    onSurface = OnWhiteInk,
    surfaceVariant = SoftSurface,
    onSurfaceVariant = SubtleGrayInk,
    outline = SubtleGrayInk,
    outlineVariant = HairlineBorder,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftSurfaceLow,
    surfaceContainer = SoftSurface,
    surfaceContainerHigh = SoftSurfaceHigh,
    surfaceContainerHighest = SoftSurfaceHighest,
)

private val BlueCleanBlackColorScheme = darkColorScheme(
    primary = BlackBluePrimary,
    onPrimary = OnBlackBluePrimary,
    primaryContainer = BlackBluePrimaryContainer,
    onPrimaryContainer = OnBlackBluePrimaryContainer,
    secondary = BlueCleanSecondary,
    onSecondary = OnBlueCleanSecondary,
    secondaryContainer = BlackBlueSecondaryContainer,
    onSecondaryContainer = OnBlackBlueSecondaryContainer,
    tertiary = BlueCleanTertiary,
    onTertiary = OnBlueCleanTertiary,
    tertiaryContainer = BlackBlueSecondaryContainer,
    onTertiaryContainer = OnBlackBluePrimaryContainer,
    error = BlackErrorRed,
    onError = OnBlackErrorRed,
    errorContainer = BlackErrorContainer,
    onErrorContainer = OnBlackErrorContainer,
    background = PureBlack,
    onBackground = OnBlackInk,
    surface = BlackSurface,
    onSurface = OnBlackInk,
    surfaceVariant = BlackSurfaceLow,
    onSurfaceVariant = BlackSubtleInk,
    outline = BlackSubtleInk,
    outlineVariant = BlackHairlineBorder,
    surfaceContainerLowest = PureBlack,
    surfaceContainerLow = BlackSurfaceLow,
    surfaceContainer = BlackSurface,
    surfaceContainerHigh = BlackSurfaceHigh,
    surfaceContainerHighest = BlackSurfaceHighest,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun BlueCleanTheme(
    isBlackTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (isBlackTheme) BlueCleanBlackColorScheme else BlueCleanLightColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
