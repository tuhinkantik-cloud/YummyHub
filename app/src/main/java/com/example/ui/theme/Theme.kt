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

private val KhowaiLightColorScheme = lightColorScheme(
    primary = BrandTerracotta,
    onPrimary = Color.White,
    primaryContainer = BrandPeachContainer,
    onPrimaryContainer = OnBrandPeachContainer,
    secondary = SaffronAmber,
    onSecondary = Color.White,
    secondaryContainer = SaffronContainer,
    onSecondaryContainer = OnSaffronContainer,
    tertiary = CardamomGreen,
    onTertiary = Color.White,
    tertiaryContainer = CardamomContainer,
    onTertiaryContainer = OnCardamomContainer,
    background = IvoryBackground,
    onBackground = EspressoInk,
    surface = CrispSurface,
    onSurface = EspressoInk,
    surfaceVariant = SurfaceWarmLow,
    onSurfaceVariant = WarmMutedInk,
    surfaceContainerLowest = CrispSurface,
    surfaceContainerLow = SurfaceWarmLow,
    surfaceContainer = SurfaceWarmHigh,
    surfaceContainerHigh = SurfaceWarmHighest,
    surfaceContainerHighest = SurfaceWarmHighest,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val KhowaiDarkColorScheme = darkColorScheme(
    primary = BrandTerracottaLight,
    onPrimary = Color(0xFF3E1000),
    primaryContainer = BrandTerracottaDarkContainer,
    onPrimaryContainer = BrandPeachContainer,
    secondary = SaffronAmberLight,
    onSecondary = Color(0xFF3D2600),
    secondaryContainer = SaffronDarkContainer,
    onSecondaryContainer = SaffronContainer,
    tertiary = CardamomGreenLight,
    onTertiary = Color(0xFF00391D),
    tertiaryContainer = CardamomDarkContainer,
    onTertiaryContainer = CardamomContainer,
    background = DarkEspressoBackground,
    onBackground = DarkInk,
    surface = DarkEspressoSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkMutedInk,
    surfaceContainerLowest = DarkEspressoBackground,
    surfaceContainerLow = DarkEspressoSurface,
    surfaceContainer = DarkSurfaceHigh,
    surfaceContainerHigh = DarkSurfaceHighest,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5F0A0A),
    errorContainer = Color(0xFF6B1414),
    onErrorContainer = Color(0xFFFFDAD6)
)

val KhowaiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KhowaiBitesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KhowaiDarkColorScheme else KhowaiLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = KhowaiShapes,
        content = content
    )
}
