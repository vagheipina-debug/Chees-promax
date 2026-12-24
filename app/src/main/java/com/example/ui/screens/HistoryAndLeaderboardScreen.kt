package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.chess.ai.BotCatalog
import com.example.chess.data.BotStatsEntity
import com.example.chess.data.HeadToHeadEntity
import com.example.chess.data.MatchHistoryEntity
import com.example.ui.board.BotAvatarEmblem
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ComicBadgePill
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.comicPanel
import com.example.viewmodel.ArenaUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryAndLeaderboardScreen(
    state: ArenaUiState,
    onLoadReview: (MatchHistoryEntity) -> Unit,
    onCopyPgn: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Leaderboard, 1 = Match History

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Sub-tab switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .comicPanel(
                    background = ArenaColors.SurfaceDark,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 12.dp,
                    borderWidth = 2.5.dp,
                    shadowOffset = 3.dp
                )
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("BOT LEADERBOARD", "HISTORY (${state.savedHistory.size})").forEachIndexed { idx, label ->
                val selected = subTab == idx
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) ArenaColors.ElectricGreen else Color.Transparent)
                        .border(
                            if (selected) 1.5.dp else 0.dp,
                            if (selected) ArenaColors.InkOutline else Color.Transparent,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { subTab = idx }
                        .testTag("history_subtab_$idx")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) ArenaColors.TextOnAccent else ArenaColors.TextSecondary
                    )
                }
            }
        }

        if (subTab == 0) {
            BotLeaderboardView(
                careerStats = state.careerBotStats,
                headToHead = state.headToHeadStats
            )
        } else {
            MatchHistoryListView(
                history = state.savedHistory,
                onLoadReview = onLoadReview,
                onCopyPgn = onCopyPgn
            )
        }
    }
}

@Composable
private fun BotLeaderboardView(
    careerStats: Map<String, BotStatsEntity>,
    headToHead: List<HeadToHeadEntity>
) {
    val ranked = BotCatalog.all.map { bot ->
        bot to (careerStats[bot.id.name] ?: BotStatsEntity(bot.id.name))
    }.sortedWith(
        compareByDescending<Pair<com.example.chess.ai.BotProfile, BotStatsEntity>> { it.second.leaderboardPoints }
            .thenByDescending { it.second.winRatePct }
            .thenByDescending { it.first.estimatedElo }
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            ComicSectionHeader(
                title = "RANKED BY ACTUAL OFFLINE RESULTS",
                accent = ArenaColors.TacticalCyan
            )
        }

        items(ranked.indices.toList()) { idx ->
            val (bot, stats) = ranked[idx]
            val accent = Color(bot.accentHex)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = if (idx == 0 && stats.totalGames > 0) ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                        cornerRadius = 12.dp,
                        borderWidth = 2.5.dp,
                        shadowOffset = 3.dp
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "#${idx + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (idx == 0) ArenaColors.ElectricGreen else ArenaColors.TextSecondary,
                        modifier = Modifier.width(28.dp)
                    )
                    BotAvatarEmblem(bot = bot, size = 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(bot.name, style = MaterialTheme.typography.titleSmall, color = ArenaColors.TextPrimary)
                            Text(bot.estimatedEloLabel, style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                        Text(bot.personalityTagline, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${String.format("%.1f", stats.leaderboardPoints)} pts",
                            style = MaterialTheme.typography.labelLarge,
                            color = ArenaColors.ElectricGreen
                        )
                        Text(
                            text = "${stats.totalGames} games",
                            style = MaterialTheme.typography.labelSmall,
                            color = ArenaColors.TextMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ArenaColors.BgDeepNavy)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("W-D-L: ${stats.wins}-${stats.draws}-${stats.losses}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextPrimary)
                    Text("Win: ${String.format("%.0f", stats.winRatePct)}%", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen)
                    Text("Draw: ${String.format("%.0f", stats.drawRatePct)}%", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
                    Text(
                        "Acc: ${if (stats.gamesWithAccuracy == 0) "--" else "${String.format("%.0f", stats.averageAccuracy)}%"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.TacticalCyan
                    )
                }
            }
        }

        // Head-to-Head Records Section
        if (headToHead.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                ComicSectionHeader(
                    title = "HEAD-TO-HEAD MATRIX",
                    accent = ArenaColors.ElectricGreen
                )
            }
            items(headToHead) { h2h ->
                val botA = BotCatalog.byNameOrDefault(h2h.botAId)
                val botB = BotCatalog.byNameOrDefault(h2h.botBId)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .comicPanel(
                            background = ArenaColors.SurfaceDark,
                            borderColor = ArenaColors.InkOutline,
                            cornerRadius = 10.dp,
                            borderWidth = 2.dp,
                            shadowOffset = 2.5.dp
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(botA.shortName, style = MaterialTheme.typography.labelMedium, color = Color(botA.accentHex), modifier = Modifier.weight(1f))
                    Text(
                        text = "${h2h.botAWins}W  •  ${h2h.draws}D  •  ${h2h.botBWins}W",
                        style = MaterialTheme.typography.labelMedium,
                        color = ArenaColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        botB.shortName,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(botB.accentHex),
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchHistoryListView(
    history: List<MatchHistoryEntity>,
    onLoadReview: (MatchHistoryEntity) -> Unit,
    onCopyPgn: (String) -> Unit
) {
    if (history.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = "No saved matches",
                tint = ArenaColors.TextMuted,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text("No Completed Matches Yet", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                "Finish any battle in the Arena or run a Round-Robin Tournament to archive PGNs and populate the Bot Leaderboard.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        return
    }

    val dateFmt = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(history, key = { it.id }) { match ->
            val wBot = BotCatalog.byNameOrDefault(match.whiteBotId)
            val bBot = BotCatalog.byNameOrDefault(match.blackBotId)
            val whiteLabel = match.whiteDisplayName.ifBlank { wBot.shortName }
            val blackLabel = match.blackDisplayName.ifBlank { bBot.shortName }
            val (modeLabel, modeColor) = when (match.gameMode) {
                "HUMAN_VS_BOT" -> "HUMAN VS BOT" to ArenaColors.TacticalCyan
                "FRIENDS_LOCAL" -> "FRIENDS" to ArenaColors.GoldAccent
                else -> "BOT VS BOT" to ArenaColors.ElectricGreen
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 12.dp,
                        borderWidth = 2.5.dp,
                        shadowOffset = 3.dp
                    )
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ComicBadgePill(
                            text = modeLabel,
                            background = modeColor,
                            textColor = ArenaColors.TextOnAccent
                        )
                        Text(
                            text = "$whiteLabel vs $blackLabel",
                            style = MaterialTheme.typography.titleSmall,
                            color = ArenaColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ArenaColors.ElectricGreen.copy(alpha = 0.18f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            match.resultCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = ArenaColors.ElectricGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = "${match.resultDetail} • ${match.totalMoves} ply • ${dateFmt.format(Date(match.timestampMs))}" +
                        (match.openingName?.let { " • ${match.ecoCode ?: ""} $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (match.gameMode == "FRIENDS_LOCAL") {
                            "Local Offline Match • No Clock • No AI"
                        } else {
                            "W: ${String.format("%.0f", match.whiteAccuracy)}% (${String.format("%.0f", match.whiteAcpl)} ACPL)  •  B: ${String.format("%.0f", match.blackAccuracy)}% (${String.format("%.0f", match.blackAcpl)} ACPL)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (match.gameMode == "FRIENDS_LOCAL") ArenaColors.GoldAccent else ArenaColors.TacticalCyan
                    )
                    Row {
                        IconButton(
                            onClick = { onLoadReview(match) },
                            modifier = Modifier.size(48.dp).testTag("review_saved_match_${match.id}")
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = "Review saved match", tint = ArenaColors.ElectricGreen, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { onCopyPgn(match.pgn) },
                            modifier = Modifier.size(48.dp).testTag("copy_saved_pgn_${match.id}")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy saved PGN", tint = ArenaColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
