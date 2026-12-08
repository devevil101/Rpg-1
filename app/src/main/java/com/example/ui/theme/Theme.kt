package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AethelgardColorScheme = darkColorScheme(
    primary = AntiqueGold,
    onPrimary = ObsidianNight,
    primaryContainer = BronzeTrim,
    onPrimaryContainer = ParchmentWhite,
    secondary = ArcaneCyan,
    onSecondary = ObsidianNight,
    secondaryContainer = RoyalAzure,
    onSecondaryContainer = ParchmentWhite,
    tertiary = EmeraldStamina,
    onTertiary = ObsidianNight,
    background = ObsidianNight,
    onBackground = ParchmentWhite,
    surface = ObsidianSurface,
    onSurface = ParchmentWhite,
    surfaceVariant = SlateGlass,
    onSurfaceVariant = MistSilver,
    outline = SlateBorder,
    error = CrimsonHp,
    onError = ParchmentWhite
)

private val AethelgardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AethelgardTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AethelgardColorScheme,
        typography = AethelgardTypography,
        shapes = AethelgardShapes,
        content = content
    )
}
