package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.visualizer.ComicColors

private val ArenaDarkColorScheme = darkColorScheme(
    primary = ArenaColors.ElectricGreen,
    onPrimary = ComicColors.TextInk,
    primaryContainer = ArenaColors.ElectricGreenDim,
    onPrimaryContainer = Color(0xFFFFF59D),
    secondary = ArenaColors.TacticalCyan,
    onSecondary = ComicColors.TextInk,
    secondaryContainer = Color(0xFF0E4554),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = ArenaColors.TacticalBlue,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF341E6B),
    onTertiaryContainer = Color(0xFFE9D5FF),
    background = ArenaColors.BgDeepNavy,
    onBackground = ArenaColors.TextPrimary,
    surface = ArenaColors.SurfaceDark,
    onSurface = ArenaColors.TextPrimary,
    surfaceVariant = ArenaColors.SurfaceElevated,
    onSurfaceVariant = ArenaColors.TextSecondary,
    outline = ArenaColors.InkOutline,
    outlineVariant = ArenaColors.BorderHairline,
    error = ArenaColors.DangerRed,
    onError = Color.White
)

private val ArenaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun ChessArenaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ArenaDarkColorScheme,
        typography = ArenaTypography,
        shapes = ArenaShapes,
        content = content
    )
}
