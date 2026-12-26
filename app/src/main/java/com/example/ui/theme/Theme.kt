package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val HanFlowDarkColors = darkColorScheme(
    primary = CeladonAccent,
    onPrimary = Color(0xFF052422),
    primaryContainer = CeladonAccentContainer,
    onPrimaryContainer = OnCeladonAccentContainer,
    secondary = IceBlueSecondary,
    onSecondary = Color(0xFF07232E),
    secondaryContainer = IceBlueContainer,
    onSecondaryContainer = OnIceBlueContainer,
    tertiary = CeladonAccentBright,
    onTertiary = Color(0xFF052422),
    tertiaryContainer = CeladonAccentContainer,
    onTertiaryContainer = OnCeladonAccentContainer,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = Color(0xFF07090D),
    surfaceContainerLow = Color(0xFF0E1118),
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = StatusCoral,
    onError = Color(0xFF3E0A0A),
    errorContainer = StatusCoralContainer,
    onErrorContainer = OnStatusCoralContainer
)

private val HanFlowLightColors = lightColorScheme(
    primary = LightCeladon,
    onPrimary = Color.White,
    primaryContainer = LightCeladonContainer,
    onPrimaryContainer = OnLightCeladonContainer,
    secondary = Color(0xFF0E7490),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = LightCeladon,
    onTertiary = Color.White,
    tertiaryContainer = LightCeladonContainer,
    onTertiaryContainer = OnLightCeladonContainer,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD9DFE9),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightCoral,
    onError = Color.White,
    errorContainer = LightCoralContainer,
    onErrorContainer = Color(0xFF7F1D1D)
)

val HanFlowShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun HanFlowTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) HanFlowDarkColors else HanFlowLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = HanFlowShapes,
        content = content
    )
}
