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

private val LightColorScheme = lightColorScheme(
    primary = LabNavy,
    onPrimary = Color.White,
    primaryContainer = LabNavyContainer,
    onPrimaryContainer = OnLabNavyContainer,
    secondary = LabTeal,
    onSecondary = Color.White,
    secondaryContainer = LabTealContainer,
    onSecondaryContainer = OnLabTealContainer,
    tertiary = LabCrimson,
    onTertiary = Color.White,
    tertiaryContainer = LabCrimsonContainer,
    onTertiaryContainer = OnLabCrimsonContainer,
    error = LabCrimson,
    onError = Color.White,
    errorContainer = LabCrimsonContainer,
    onErrorContainer = OnLabCrimsonContainer,
    background = LabCanvasLight,
    onBackground = LabTextPrimaryLight,
    surface = LabSurfaceLight,
    onSurface = LabTextPrimaryLight,
    surfaceVariant = LabSurfaceVariantLight,
    onSurfaceVariant = LabTextSecondaryLight,
    outline = LabOutlineLight,
    outlineVariant = LabOutlineVariantLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CC4FA),
    onPrimary = Color(0xFF04263B),
    primaryContainer = Color(0xFF0E4569),
    onPrimaryContainer = Color(0xFFD6E6F2),
    secondary = LabTealLight,
    onSecondary = Color(0xFF023631),
    secondaryContainer = Color(0xFF0B4F49),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFFCA5A5),
    onTertiary = Color(0xFF450A0A),
    tertiaryContainer = Color(0xFF7F1D1D),
    onTertiaryContainer = Color(0xFFFEE2E2),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    background = LabCanvasDark,
    onBackground = LabTextPrimaryDark,
    surface = LabSurfaceDark,
    onSurface = LabTextPrimaryDark,
    surfaceVariant = LabSurfaceVariantDark,
    onSurfaceVariant = LabTextSecondaryDark,
    outline = LabOutlineDark,
    outlineVariant = Color(0xFF1F384D),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun ArpanLabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Keep ARPAN PATHO LAB clinical brand palette consistent across all Android versions
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
