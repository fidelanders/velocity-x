package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ShadowCircuitColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = ElevatedCarbon,
    onPrimaryContainer = CyanGlow,
    secondary = ApexGold,
    onSecondary = ObsidianVoid,
    tertiary = LagosEmerald,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TitaniumText,
    surface = CarbonSurface,
    onSurface = TitaniumText,
    surfaceVariant = SlateGlass,
    onSurfaceVariant = SteelMuted,
    outline = PanelStroke,
    error = CrimsonRedline,
    onError = TitaniumText,
)

val VelocityShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun VelocityXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ShadowCircuitColorScheme,
        typography = VelocityTypography,
        shapes = VelocityShapes,
        content = content,
    )
}
