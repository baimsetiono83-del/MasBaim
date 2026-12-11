package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = OxfordNavy,
    onPrimary = PureWhite,
    primaryContainer = CeruleanSoft,
    onPrimaryContainer = OxfordNavyDeep,
    secondary = ElectricCerulean,
    onSecondary = PureWhite,
    secondaryContainer = IceCobalt,
    onSecondaryContainer = DeepCobalt,
    tertiary = EmeraldShield,
    onTertiary = PureWhite,
    tertiaryContainer = MintMist,
    onTertiaryContainer = DeepForest,
    background = IcePaper,
    onBackground = InkNavy,
    surface = PureWhite,
    onSurface = InkNavy,
    surfaceVariant = SoftSlateVariant,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftWhiteSurface,
    surfaceContainer = CoolSlateSurface,
    surfaceContainerHigh = HighSlateSurface,
    outline = CrispOutline,
    outlineVariant = SubtleDivider,
    error = CrimsonAlert,
    onError = PureWhite,
    errorContainer = SoftRose,
    onErrorContainer = DeepCrimson,
)

private val DarkColorScheme = darkColorScheme(
    primary = LuminousSky,
    onPrimary = DarkNavyInk,
    primaryContainer = RoyalSlate,
    onPrimaryContainer = IceSky,
    secondary = ElectricAzure,
    onSecondary = DeepAzureInk,
    secondaryContainer = AzureContainerDark,
    onSecondaryContainer = AzureOnContainerDark,
    tertiary = EmeraldGlow,
    onTertiary = ForestInkDark,
    tertiaryContainer = ForestContainerDark,
    onTertiaryContainer = MintOnContainerDark,
    background = ObsidianNavy,
    onBackground = CrispSnow,
    surface = DeepMidnight,
    onSurface = CrispSnow,
    surfaceVariant = SlateNavyDark,
    onSurfaceVariant = CoolSteel,
    surfaceContainerLowest = MidnightLowest,
    surfaceContainerLow = DeepMidnight,
    surfaceContainer = MidnightContainer,
    surfaceContainerHigh = MidnightHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = SoftCoralRed,
    onError = DarkCrimsonInk,
    errorContainer = DarkCrimsonContainer,
    onErrorContainer = SoftRose,
)

val ExamBrowserShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ExamBrowserTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ExamBrowserTypography,
        shapes = ExamBrowserShapes,
        content = content,
    )
}
