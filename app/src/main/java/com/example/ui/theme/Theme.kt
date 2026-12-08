package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PktLightColorScheme = lightColorScheme(
    primary = HarvestGreen,
    onPrimary = PureWhite,
    primaryContainer = BotanicalMint,
    onPrimaryContainer = HarvestGreenDark,
    secondary = TurmericGold,
    onSecondary = ForestInk,
    secondaryContainer = WarmGoldContainer,
    onSecondaryContainer = OnGoldContainer,
    tertiary = LeafGreen,
    onTertiary = PureWhite,
    tertiaryContainer = SoftMintSurface,
    onTertiaryContainer = HarvestGreenDark,
    background = WarmIvory,
    onBackground = ForestInk,
    surface = PureWhite,
    onSurface = ForestInk,
    surfaceVariant = SoftMintSurface,
    onSurfaceVariant = MutedForestInk,
    outline = SubtleLeafBorder,
    outlineVariant = BotanicalMint,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorBlush,
    onErrorContainer = ErrorCrimson
)

private val PktDarkColorScheme = darkColorScheme(
    primary = LightEmerald,
    onPrimary = HarvestGreenDark,
    primaryContainer = DarkGreenContainer,
    onPrimaryContainer = BotanicalMint,
    secondary = WarmGoldLight,
    onSecondary = OnGoldContainer,
    secondaryContainer = DarkGoldContainer,
    onSecondaryContainer = WarmGoldContainer,
    tertiary = TurmericGold,
    onTertiary = ForestInk,
    background = DarkForestCanvas,
    onBackground = IvoryText,
    surface = DarkForestSurface,
    onSurface = IvoryText,
    surfaceVariant = DarkForestCard,
    onSurfaceVariant = SoftSageText,
    outline = DarkBorder,
    outlineVariant = DarkForestCard
)

private val PktShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PktShoppingTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isTamil: Boolean = false,
    content: @Composable () -> Unit
) {
    // Keep the brand's signature green, white, and yellow color identity across devices
    val colorScheme = if (darkTheme) PktDarkColorScheme else PktLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = pktTypography(isTamil = isTamil),
        shapes = PktShapes,
        content = content
    )
}
