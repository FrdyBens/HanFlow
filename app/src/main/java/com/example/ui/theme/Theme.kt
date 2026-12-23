package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = InkIndigo,
    onPrimary = Color.White,
    primaryContainer = InkIndigoContainer,
    onPrimaryContainer = OnInkIndigoContainer,
    secondary = PersimmonCoral,
    onSecondary = Color.White,
    secondaryContainer = PersimmonContainer,
    onSecondaryContainer = OnPersimmonContainer,
    tertiary = CeladonJade,
    onTertiary = Color.White,
    tertiaryContainer = CeladonContainer,
    onTertiaryContainer = OnCeladonContainer,
    background = HanjiBackground,
    onBackground = MeokTextPrimary,
    surface = HanjiSurface,
    onSurface = MeokTextPrimary,
    surfaceVariant = HanjiSurfaceVariant,
    onSurfaceVariant = MeokTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = HanjiSurfaceVariant,
    surfaceContainerHigh = HanjiSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFE1D8CA),
    outline = HanjiOutline,
    outlineVariant = HanjiOutlineVariant,
    error = PersimmonCoral,
    onError = Color.White,
    errorContainer = PersimmonContainer,
    onErrorContainer = OnPersimmonContainer
)

private val DarkColors = darkColorScheme(
    primary = NightIndigo,
    onPrimary = Color(0xFF0A1D56),
    primaryContainer = NightIndigoContainer,
    onPrimaryContainer = Color(0xFFDCE4FA),
    secondary = NightCoral,
    onSecondary = Color(0xFF470D09),
    secondaryContainer = NightCoralContainer,
    onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = NightJade,
    onTertiary = Color(0xFF003731),
    tertiaryContainer = NightJadeContainer,
    onTertiaryContainer = Color(0xFFBEF2EA),
    background = NightBackground,
    onBackground = NightTextPrimary,
    surface = NightSurface,
    onSurface = NightTextPrimary,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightTextSecondary,
    surfaceContainerLowest = Color(0xFF0C0F14),
    surfaceContainerLow = Color(0xFF151821),
    surfaceContainer = NightSurfaceVariant,
    surfaceContainerHigh = NightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF353C4E),
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
    error = NightCoral,
    onError = Color(0xFF470D09),
    errorContainer = NightCoralContainer,
    onErrorContainer = Color(0xFFFFDAD6)
)

val HanFlowShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HanFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = HanFlowShapes,
        content = content
    )
}
