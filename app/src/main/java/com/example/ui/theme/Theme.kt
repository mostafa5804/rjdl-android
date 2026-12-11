package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode

private val ObsidianDarkScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = OnCoral,
    primaryContainer = CoralContainer,
    onPrimaryContainer = WarmIvoryText,
    secondary = AmberGold,
    onSecondary = ObsidianBg,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberGold,
    tertiary = EmeraldOnline,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = WarmIvoryText,
    surface = ObsidianSurface,
    onSurface = WarmIvoryText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = MutedStoneText,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianSurfaceHighest
)

private val PaperLightScheme = lightColorScheme(
    primary = CoralDeepLight,
    onPrimary = PaperSurface,
    primaryContainer = CoralContainerLight,
    onPrimaryContainer = CoralDeepLight,
    secondary = ForestAccentLight,
    onSecondary = PaperSurface,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = InkDarkText,
    tertiary = ForestAccentLight,
    onTertiary = PaperSurface,
    background = PaperBg,
    onBackground = InkDarkText,
    surface = PaperSurface,
    onSurface = InkDarkText,
    surfaceVariant = PaperSurfaceHigh,
    onSurfaceVariant = SubInkText,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBg,
    surfaceContainer = PaperSurfaceHigh,
    surfaceContainerHigh = PaperSurfaceHighest,
    outline = PaperOutline,
    outlineVariant = PaperSurfaceHighest
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RJStudioTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDark) ObsidianDarkScheme else PaperLightScheme

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudioTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}
