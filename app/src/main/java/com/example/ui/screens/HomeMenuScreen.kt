package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ArenaColors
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Masthead Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF132238),
                                ArenaColors.SurfaceDark,
                                Color(0xFF0E2926)
                            )
                        )
                    )
                    .border(1.dp, ArenaColors.ElectricGreen.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_launcher_chess_arena_1796889542194),
                        contentDescription = "Chess Bot Arena Emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, ArenaColors.ElectricGreen.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ArenaColors.ElectricGreen)
                            )
                            Text(
                                text = "100% OFFLINE • FIDE CHESS ENGINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArenaColors.ElectricGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Chess Bot Arena",
                            style = MaterialTheme.typography.headlineSmall,
                            color = ArenaColors.TextPrimary
                        )
                        Text(
                            text = "Watch AI clashes, challenge five personalities, or play friends offline on one device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ArenaColors.TextSecondary
                        )
                    }
                }
            }

            // Section label: Primary Game Modes
            Text(
                text = "SELECT GAME MODE",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TacticalCyan,
                fontWeight = FontWeight.Bold
            )

            val modeCards = listOf(
                HomeCardSpec(
                    tab = ArenaTab.BOT_VS_BOT,
                    title = "Bot vs Bot",
                    badge = if (hasActiveBotVsBot) "ACTIVE MATCH" else "SPECTATOR ONLY",
                    description = "Watch 5 AI personalities clash automatically with Multi-PV, Eval Graph, Coach & 10x Bullet.",
                    icon = Icons.Filled.SmartToy,
                    accent = ArenaColors.ElectricGreen,
                    isActive = hasActiveBotVsBot
                ),
                HomeCardSpec(
                    tab = ArenaTab.HUMAN_VS_BOT,
                    title = "Human vs Bot",
                    badge = if (hasActiveHumanVsBot) "RESUME GAME" else "5 DIFFICULTIES",
                    description = "Challenge Beginner to Expert AI as White or Black with hints, undo & learning assistance.",
                    icon = Icons.Filled.Person,
                    accent = ArenaColors.TacticalCyan,
                    isActive = hasActiveHumanVsBot
                ),
                HomeCardSpec(
                    tab = ArenaTab.FRIENDS_MULTIPLAYER,
                    title = "Friends Multiplayer",
                    badge = if (hasActiveFriendsMatch) "RESUME LOCAL" else "NO CLOCK • OFFLINE",
                    description = "Two-player local pass-and-play with optional Privacy Screen, auto-flip & unlimited time.",
                    icon = Icons.Filled.Groups,
                    accent = ArenaColors.TacticalBlue,
                    isActive = hasActiveFriendsMatch
                ),
                HomeCardSpec(
                    tab = ArenaTab.SCREEN_ANALYZER,
                    title = "Screen Analyzer",
                    badge = "OFFLINE CV & EVAL",
                    description = "Capture chessboards, import photos/FEN/PGN, review blunders, practice tactics & show animated arrows.",
                    icon = Icons.Filled.CenterFocusStrong,
                    accent = ArenaColors.ElectricGreen,
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.TOURNAMENT,
                    title = "Tournament Mode",
                    badge = "ROUND-ROBIN CUP",
                    description = "All 5 bots compete in an automated offline league with standings & champion tracking.",
                    icon = Icons.Filled.EmojiEvents,
                    accent = ArenaColors.GoldAccent,
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.HISTORY,
                    title = "Game History",
                    badge = "$totalSavedGames ARCHIVED",
                    description = "Review past games across all modes, export PGNs, and browse the Bot Leaderboard.",
                    icon = Icons.Filled.History,
                    accent = Color(0xFFA78BFA),
                    isActive = false
                ),
                HomeCardSpec(
                    tab = ArenaTab.SETTINGS,
                    title = "Settings",
                    badge = "ENGINE & PERFT",
                    description = "Customize board themes, audio, animations, thinking budget & run FIDE engine self-tests.",
                    icon = Icons.Filled.Settings,
                    accent = ArenaColors.TextSecondary,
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
                // Primary 3 modes as large hero cards, followed by 3 rich full/grid cards
                modeCards.take(3).forEach { spec ->
                    HomeModeCard(
                        spec = spec,
                        onClick = { onNavigate(spec.tab) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "COMPETITION & TOOLS",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArenaColors.TextSecondary,
                    fontWeight = FontWeight.Bold,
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
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ArenaColors.SurfaceDark)
            .border(
                width = if (spec.isActive) 1.5.dp else 1.dp,
                color = if (spec.isActive) spec.accent.copy(alpha = 0.85f) else ArenaColors.BorderHairline,
                shape = RoundedCornerShape(16.dp)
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
                .clip(RoundedCornerShape(14.dp))
                .background(spec.accent.copy(alpha = 0.16f))
                .border(1.dp, spec.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.title,
                tint = spec.accent,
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
                    style = MaterialTheme.typography.titleMedium,
                    color = ArenaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(spec.accent.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = spec.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = spec.accent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "Open ${spec.title}",
            tint = ArenaColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}
