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

private val EditorialLightColorScheme = lightColorScheme(
    primary = SagePrimary,
    onPrimary = Color.White,
    primaryContainer = SageContainer,
    onPrimaryContainer = SageOnContainer,
    secondary = OchreSecondary,
    onSecondary = Color.White,
    secondaryContainer = OchreContainer,
    onSecondaryContainer = OchreOnContainer,
    tertiary = TerracottaAccent,
    onTertiary = Color.White,
    tertiaryContainer = TerracottaContainer,
    onTertiaryContainer = TerracottaOnContainer,
    background = AlabasterCanvas,
    onBackground = ForestInk,
    surface = CrispLinen,
    onSurface = ForestInk,
    surfaceVariant = OatSurfaceContainer,
    onSurfaceVariant = MossMuted,
    surfaceContainerLowest = CrispLinen,
    surfaceContainerLow = OatSurfaceLow,
    surfaceContainer = OatSurfaceContainer,
    surfaceContainerHigh = OatSurfaceHigh,
    outline = ClayOutlineStrong,
    outlineVariant = ClayOutline,
    error = Color(0xFFB34034),
    onError = Color.White
)

private val EditorialDarkColorScheme = darkColorScheme(
    primary = SageTintDark,
    onPrimary = Color(0xFF0E2518),
    primaryContainer = SageContainerDark,
    onPrimaryContainer = Color(0xFFD5E9DC),
    secondary = OchreTintDark,
    onSecondary = Color(0xFF2B1D04),
    secondaryContainer = OchreContainerDark,
    onSecondaryContainer = Color(0xFFF6E2BE),
    tertiary = TerracottaTintDark,
    onTertiary = Color(0xFF3B150A),
    tertiaryContainer = TerracottaContainerDark,
    onTertiaryContainer = Color(0xFFF9DCD3),
    background = PineNight,
    onBackground = IvoryInk,
    surface = PineSurface,
    onSurface = IvoryInk,
    surfaceVariant = PineSurfaceHigh,
    onSurfaceVariant = SageMist,
    surfaceContainerLowest = PineNight,
    surfaceContainerLow = PineSurface,
    surfaceContainer = PineSurfaceHigh,
    surfaceContainerHigh = PineSurfaceHighest,
    outline = Color(0xFF56655B),
    outlineVariant = PineOutline,
    error = Color(0xFFE88A7E),
    onError = Color(0xFF420D08)
)

val ClearTraceShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ClearTraceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) EditorialDarkColorScheme else EditorialLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ClearTraceShapes,
        content = content
    )
}
