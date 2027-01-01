package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val LipiStudioColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ElectricCyanDark,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyanLight,
    secondary = EmeraldGreen,
    onSecondary = EmeraldDark,
    secondaryContainer = EmeraldDark,
    onSecondaryContainer = EmeraldSoft,
    tertiary = VioletChip,
    onTertiary = VioletSoft,
    tertiaryContainer = VioletBg,
    onTertiaryContainer = VioletSoft,
    background = StudioBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = StudioSurfaceDeep,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceElevated,
    outline = StudioBorder,
    outlineVariant = StudioBorder,
    error = CrimsonDanger,
    onError = CrimsonSoft,
    errorContainer = CrimsonBg,
    onErrorContainer = CrimsonSoft,
)

private val LipiStudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LipiStudioColorScheme,
        typography = Typography,
        shapes = LipiStudioShapes,
        content = content,
    )
}
