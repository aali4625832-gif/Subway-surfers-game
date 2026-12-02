package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val MetroDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = MidnightBg,
    primaryContainer = NeonCyanDark,
    onPrimaryContainer = TextPrimary,
    secondary = ArcadeGold,
    onSecondary = MidnightBg,
    secondaryContainer = ArcadeGoldDeep,
    onSecondaryContainer = MidnightBg,
    tertiary = ElectricCoral,
    onTertiary = TextPrimary,
    background = MidnightBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = ElectricCoral,
    onError = TextPrimary
)

val MetroShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun MetroDashTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MetroDarkColorScheme,
        typography = MetroTypography,
        shapes = MetroShapes,
        content = content
    )
}
