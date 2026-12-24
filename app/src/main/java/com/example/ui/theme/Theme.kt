package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SundaeColorScheme = darkColorScheme(
    primary = CaramelLight,
    onPrimary = OnAccentDark,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CaramelLight,
    secondary = EmeraldPrimary,
    onSecondary = OnAccentDark,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldPrimary,
    tertiary = AmberWarning,
    onTertiary = OnAccentDark,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    error = CrimsonError,
    onError = OnAccentDark,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonError,
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = SurfaceSlate,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceSlateHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgObsidian,
    surfaceContainerLow = BgChocolateSoft,
    surfaceContainer = SurfaceSlate,
    surfaceContainerHigh = SurfaceSlateHigh,
    surfaceContainerHighest = SurfaceSlateHighest,
    outline = OutlineSubtle,
    outlineVariant = WaffleBorder.copy(alpha = 0.22f)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CloneRejoinTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SundaeColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
