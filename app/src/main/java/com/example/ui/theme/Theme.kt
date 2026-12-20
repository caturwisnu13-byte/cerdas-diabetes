package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealPrimaryContainer,
    onPrimaryContainer = OnTealPrimaryContainer,
    secondary = EmeraldSecondary,
    onSecondary = Color.White,
    secondaryContainer = EmeraldSecondaryContainer,
    onSecondaryContainer = OnEmeraldSecondaryContainer,
    tertiary = ClinicalCoralTertiary,
    onTertiary = Color.White,
    tertiaryContainer = ClinicalCoralContainer,
    onTertiaryContainer = OnClinicalCoralContainer,
    background = PorcelainBackground,
    onBackground = SlateOnSurface,
    surface = PorcelainSurface,
    onSurface = SlateOnSurface,
    surfaceVariant = PorcelainSurfaceVariant,
    onSurfaceVariant = SlateOnSurfaceVariant,
    outline = SlateOutline,
    outlineVariant = SlateOutlineVariant,
    error = RiskCriticalAccent,
    onError = Color.White,
    errorContainer = RiskCriticalBg,
    onErrorContainer = RiskCriticalFg
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTealPrimary,
    onPrimary = DarkOnTealPrimary,
    primaryContainer = DarkTealPrimaryContainer,
    onPrimaryContainer = DarkOnTealPrimaryContainer,
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF003824),
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF3B1A00),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF263B40),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

private val CerdasShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CerdasDabetesTheme(
    backgroundPreference: BackgroundThemePreference = BackgroundThemePreference(),
    content: @Composable () -> Unit
) {
    val isDark = backgroundPreference.resolvedIsDark()
    val baseScheme = if (isDark) DarkColorScheme else LightColorScheme
    val colorScheme = baseScheme.copy(
        background = backgroundPreference.resolvedBackgroundColor(),
        surface = backgroundPreference.resolvedSurfaceColor()
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CerdasShapes,
        content = content
    )
}
