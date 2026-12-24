package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.ui.visualizer.ComicColors

/**
 * Shared palette for Chess Bot Arena, unified with the Comic Match Visualizer & Replay design system.
 */
object ArenaColors {
    val BgDeepNavy = ComicColors.AppCanvas            // #12112B
    val SurfaceDark = ComicColors.PanelSurface        // #1A1940
    val SurfaceElevated = ComicColors.PanelElevated   // #232154
    val SurfaceHighlight = Color(0xFF2E2B69)
    val BorderHairline = ComicColors.SoftBorder       // #35326E
    val InkOutline = ComicColors.InkOutline           // #0B0A1A

    // Primary comic accents (preserving existing property names for cohesive repo-wide theming)
    val ElectricGreen = ComicColors.ElectricYellow    // #FFE629 primary hero action / highlight
    val ElectricGreenDim = Color(0xFF4F460A)
    val TacticalCyan = ComicColors.ElectricCyan       // #22E5FF electric cyan secondary accent
    val TacticalBlue = ComicColors.NeonPurple         // #8B5CF6 neon purple tertiary accent
    val TealAccent = ComicColors.TealPanel            // #12A89D player/mode teal panel
    val GoldAccent = ComicColors.GoldBadge            // #FFC928 gold badge / award
    val WarnOrange = Color(0xFFFF8C2B)
    val DangerRed = ComicColors.CoralRed              // #FF4D6A coral red alert / threat

    val TextPrimary = ComicColors.TextBright          // #FFFFFF
    val TextSecondary = ComicColors.TextMuted         // #B5B7DB
    val TextMuted = Color(0xFF8386BD)
    val TextOnAccent = ComicColors.TextInk            // #0B0A1A high-contrast dark ink on bright fills

    // Tactical comic arrow colors
    val ArrowBestGreen = Color(0xDD22E5FF)            // Electric Cyan best-move arrow
    val ArrowTacticalYellow = Color(0xDDFFE629)       // Electric Yellow tactical arrow
    val ArrowThreatRed = Color(0xDDFF3E5B)            // Coral Red threat arrow
    val ArrowAltBlue = Color(0xDD8B5CF6)              // Neon Purple alternative arrow
}
