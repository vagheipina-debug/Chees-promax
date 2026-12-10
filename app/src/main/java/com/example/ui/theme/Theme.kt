package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ArenaDarkColorScheme = darkColorScheme(
    primary = ArenaColors.ElectricGreen,
    onPrimary = Color(0xFF041C10),
    primaryContainer = ArenaColors.ElectricGreenDim,
    onPrimaryContainer = Color(0xFFD6FFE8),
    secondary = ArenaColors.TacticalCyan,
    onSecondary = Color(0xFF031B20),
    secondaryContainer = Color(0xFF0E3A4A),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = ArenaColors.TacticalBlue,
    onTertiary = Color.White,
    background = ArenaColors.BgDeepNavy,
    onBackground = ArenaColors.TextPrimary,
    surface = ArenaColors.SurfaceDark,
    onSurface = ArenaColors.TextPrimary,
    surfaceVariant = ArenaColors.SurfaceElevated,
    onSurfaceVariant = ArenaColors.TextSecondary,
    outline = ArenaColors.BorderHairline,
    outlineVariant = Color(0xFF1F2B42),
    error = ArenaColors.DangerRed,
    onError = Color.White
)

private val ArenaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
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
