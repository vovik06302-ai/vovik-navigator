package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CockpitDarkColorScheme = darkColorScheme(
    primary = RouteCyan,
    onPrimary = OnRouteCyan,
    primaryContainer = RouteCyanContainer,
    onPrimaryContainer = RouteCyan,
    secondary = TrafficFreeGreen,
    onSecondary = OnRouteCyan,
    secondaryContainer = CockpitSurfaceHigh,
    onSecondaryContainer = TextPrimary,
    tertiary = TrafficModerateAmber,
    onTertiary = CockpitVoid,
    background = CockpitVoid,
    onBackground = TextPrimary,
    surface = CockpitSurface,
    onSurface = TextPrimary,
    surfaceVariant = CockpitSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CockpitVoid,
    surfaceContainerLow = CockpitSurface,
    surfaceContainer = CockpitSurface,
    surfaceContainerHigh = CockpitSurfaceHigh,
    surfaceContainerHighest = CockpitSurfaceHighest,
    outline = CockpitOutline,
    outlineVariant = CockpitOutlineSubtle,
    error = TrafficHeavyRed,
    onError = SignWhite,
)

private val CockpitLightColorScheme = lightColorScheme(
    primary = DayPrimary,
    onPrimary = SignWhite,
    primaryContainer = DaySurfaceHigh,
    onPrimaryContainer = DayPrimary,
    secondary = TrafficFreeGreen,
    onSecondary = SignWhite,
    tertiary = TrafficModerateAmber,
    onTertiary = DayTextPrimary,
    background = DayBackground,
    onBackground = DayTextPrimary,
    surface = DaySurface,
    onSurface = DayTextPrimary,
    surfaceVariant = DaySurfaceHigh,
    onSurfaceVariant = DayTextSecondary,
    outline = DayOutline,
    outlineVariant = DaySurfaceHigh,
    error = TrafficHeavyRed,
    onError = SignWhite,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun NavigatorTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) CockpitDarkColorScheme else CockpitLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
