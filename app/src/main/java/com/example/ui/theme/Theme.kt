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

private val MangaDarkColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerDark,
    onPrimaryContainer = CrimsonOnContainerDark,
    secondary = AmberBookmark,
    onSecondary = Color(0xFF281800),
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberOnContainerDark,
    tertiary = CyanAccent,
    onTertiary = Color(0xFF002024),
    tertiaryContainer = CyanContainerDark,
    onTertiaryContainer = Color(0xFFB2EBF2),
    background = SumiBlack,
    onBackground = InkWhite,
    surface = SumiSurface,
    onSurface = InkWhite,
    surfaceVariant = SumiSurfaceElevated,
    onSurfaceVariant = InkMuted,
    surfaceContainerLow = SumiSurface,
    surfaceContainer = SumiSurfaceElevated,
    surfaceContainerHigh = SumiSurfaceHighest,
    outline = SumiBorder,
    outlineVariant = Color(0xFF252836)
)

private val MangaLightColorScheme = lightColorScheme(
    primary = CrimsonLight,
    onPrimary = Color.White,
    primaryContainer = CrimsonContainerLight,
    onPrimaryContainer = CrimsonOnContainerLight,
    secondary = AmberLight,
    onSecondary = Color.White,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = AmberOnContainerLight,
    tertiary = Color(0xFF006874),
    onTertiary = Color.White,
    background = PaperBackground,
    onBackground = InkDark,
    surface = PaperSurface,
    onSurface = InkDark,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = InkDarkMuted,
    surfaceContainerLow = PaperSurface,
    surfaceContainer = PaperSurfaceVariant,
    surfaceContainerHigh = Color(0xFFE6E0D4),
    outline = PaperBorder,
    outlineVariant = Color(0xFFE8E2D5)
)

val MangaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MangaBindTheme(
    themeMode: String = "DARK",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "LIGHT" -> false
        "SYSTEM" -> isSystemInDarkTheme()
        else -> true
    }
    val colorScheme = if (darkTheme) MangaDarkColorScheme else MangaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MangaTypography,
        shapes = MangaShapes,
        content = content
    )
}
