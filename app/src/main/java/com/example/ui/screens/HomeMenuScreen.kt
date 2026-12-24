package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.ComicBadgePill
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.comicPanel
import com.example.ui.visualizer.ComicColors
import com.example.ui.visualizer.drawHalftoneDots
import com.example.viewmodel.ArenaTab

@Composable
fun HomeMenuScreen(
    hasActiveBotVsBot: Boolean,
    hasActiveHumanVsBot: Boolean,
    hasActiveFriendsMatch: Boolean,
    totalSavedGames: Int,
    onNavigate: (ArenaTab) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Comic Esports Hero Masthead Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 16.dp,
                        borderWidth = 3.dp,
                        shadowOffset = 4.5.dp
                    )
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                ComicColors.TealPanelDark.copy(alpha = 0.85f),
                                ComicColors.PanelSurface,
                                ComicColors.CoralPanelDark.copy(alpha = 0.65f)
                            )
                        )
                    )
                    drawHalftoneDots(
                        color = Color.White.copy(alpha = 0.08f),
                        spacing = 18f,
                        maxRadius = 2.4f,
                        fadeEdges = true
                    )
                    // Sharp diagonal yellow & cyan comic speed slashes
                    drawLine(
                        color = ComicColors.ElectricYellow.copy(alpha = 0.35f),
                        start = Offset(size.width * 0.72f, -10f),
                        end = Offset(size.width * 0.90f, size.height + 10f),
                        strokeWidth = 22f
                    )
                    drawLine(
                        color = ComicColors.ElectricCyan.copy(alpha = 0.30f),
                        start = Offset(size.width * 0.83f, -10f),
                        end = Offset(size.width + 10f, size.height + 10f),
                        strokeWidth = 12f
                    )
                }

                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_chess_arena_1796889542194),
                        contentDescription = "Chess Bot Arena Emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(66.dp)
                            .comicPanel(
                                background = ArenaColors.SurfaceElevated,
                                borderColor = ArenaColors.InkOutline,
                                cornerRadius = 14.dp,
                                borderWidth = 2.5.dp,
                                shadowOffset = 3.dp
                            )
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        ComicBadgePill(
                            text = "OFFLINE ARENA • AI COACH",
                            background = ArenaColors.ElectricGreen,
                            textColor = ArenaColors.TextOnAccent
                        )
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "CHESS BOT",
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                fontSize = 27.sp,
                                lineHeight = 28.sp,
                                color = ArenaColors.TextPrimary
                            )
                            Text(
                                text = "ARENA",
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                fontSize = 27.sp,
                                lineHeight = 28.sp,
                                color = ArenaColors.ElectricGreen
                            )
                        }
                        Text(
                            text = "Watch AI clashes, battle six personalities, ask the AI Coach, or play friends offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ArenaColors.TextSecondary
                        )
                    }
                }
            }

            ComicSectionHeader(
                title = "SELECT GAME MODE",
                accent = ArenaColors.ElectricGreen
            )

            val modeCards = listOf(
                HomeCardSpec(
                    tab = ArenaTab.BOT_VS_BOT,
                    title = "BOT VS BOT",
                    badge = if (hasActiveBotVsBot) "ACTIVE MATCH" else "SPECTATOR",
                    description = "Watch 6 AI personalities clash automatically with Multi-PV, Eval Graph, Coach & 10x Bullet.",
                    icon = Icons.Filled.SmartToy,
                    accent = ComicColors.ElectricYellow,
                    isActive = hasActiveBotVsBot
                ),
                HomeCardSpec(
                    tab = ArenaTab.HUMAN_VS_BOT,
                    title = "HUMAN VS BOT",
                    badge = if (hasActiveHumanVsBot) "RESUME" else "6 LEVELS",
                    description = "Challenge Beginner to The Dipanshu (3000+ Elo) with hints, undo & learning assistance.",
                    icon = Icons.Filled.Person,
                    accent = ComicColors.ElectricCyan,
                    isActive = hasActiveHumanVsBot
                ),
                HomeCardSpec(
                    tab = ArenaTab.FRIENDS_MULTIPLAYER,
                    title = "FRIENDS MULTIPLAYER",
                    badge = if (hasActiveFriendsMatch) "RESUME" else "PASS & PLAY",
                    description = "Two-player local pass-and-play with optional Privacy Screen, auto-flip & unlimited time.",
                    icon = Icons.Filled.Groups,
                    accent = ComicColors.TealPanel,
                    isActive = hasActiveFriendsMatch
                ),
                HomeCardSpec(
                    tab = ArenaTab.GEMINI_COACH,
                    title = "GEMINI AI COACH",
                    badge = "FREE GEMINI",
                    description = "Streaming chess coaching, tactical breakdowns, opening plans & game Q&A — no API key needed.",
                    icon = Icons.Filled.AutoAwesome,
                    accent = ComicColors.ElectricYellow,
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.SCREEN_ANALYZER,
                    title = "SCREEN ANALYZER",
                    badge = "CV & ARROWS",
                    description = "Capture chessboards, import photos/FEN/PGN, review blunders & draw live move arrows.",
                    icon = Icons.Filled.CenterFocusStrong,
                    accent = ComicColors.ElectricCyan,
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.TOURNAMENT,
                    title = "TOURNAMENT CUP",
                    badge = "ROUND-ROBIN",
                    description = "All 6 bots compete in an automated offline league with standings & champion tracking.",
                    icon = Icons.Filled.EmojiEvents,
                    accent = ComicColors.GoldBadge,
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.HISTORY,
                    title = "GAME HISTORY",
                    badge = "$totalSavedGames SAVED",
                    description = "Review past games across all modes, export PGNs, and browse the Bot Leaderboard.",
                    icon = Icons.Filled.History,
                    accent = ComicColors.NeonPurple,
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.SETTINGS,
                    title = "SETTINGS",
                    badge = "ENGINE",
                    description = "Customize board themes, audio, animations, thinking budget & run FIDE engine self-tests.",
                    icon = Icons.Filled.Settings,
                    accent = ComicColors.CoralRed,
                    isActive = false
                )
            )

            if (isWide) {
                modeCards.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { spec ->
                            HomeModeCard(
                                spec = spec,
                                onClick = { onNavigate(spec.tab) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else {
                modeCards.take(3).forEach { spec ->
                    HomeModeCard(
                        spec = spec,
                        onClick = { onNavigate(spec.tab) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ComicSectionHeader(
                    title = "COMPETITION & TOOLS",
                    accent = ArenaColors.TacticalCyan,
                    modifier = Modifier.padding(top = 4.dp)
                )

                modeCards.drop(3).forEach { spec ->
                    HomeModeCard(
                        spec = spec,
                        onClick = { onNavigate(spec.tab) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

private data class HomeCardSpec(
    val tab: ArenaTab,
    val title: String,
    val badge: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val isActive: Boolean
)

@Composable
private fun HomeModeCard(
    spec: HomeCardSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconInkColor = if (spec.accent == ComicColors.NeonPurple || spec.accent == ComicColors.CoralRed) {
        Color.White
    } else {
        ArenaColors.TextOnAccent
    }
    Row(
        modifier = modifier
            .comicPanel(
                background = if (spec.isActive) ArenaColors.SurfaceElevated else ArenaColors.SurfaceDark,
                borderColor = if (spec.isActive) spec.accent else ArenaColors.InkOutline,
                cornerRadius = 14.dp,
                borderWidth = 2.5.dp,
                shadowOffset = 3.5.dp
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("home_card_${spec.tab.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(50.dp)
                .comicPanel(
                    background = spec.accent,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 12.dp,
                    borderWidth = 2.dp,
                    shadowOffset = 2.5.dp
                )
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.title,
                tint = iconInkColor,
                modifier = Modifier.size(26.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = spec.title,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    style = MaterialTheme.typography.titleMedium,
                    color = ArenaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                ComicBadgePill(
                    text = spec.badge,
                    background = spec.accent,
                    textColor = iconInkColor
                )
            }
            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ArenaColors.SurfaceElevated)
                .border(1.5.dp, ArenaColors.InkOutline, RoundedCornerShape(8.dp))
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open ${spec.title}",
                tint = spec.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
