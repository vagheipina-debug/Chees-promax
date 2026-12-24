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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.chess.ai.BotCatalog
import com.example.chess.data.TournamentFixtureEntity
import com.example.ui.board.BotAvatarEmblem
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.comicPanel
import com.example.viewmodel.ArenaUiState
import com.example.viewmodel.TournamentStandingRow

@Composable
fun TournamentScreen(
    state: ArenaUiState,
    standings: List<TournamentStandingRow>,
    onCreateTournament: (doubleRoundRobin: Boolean) -> Unit,
    onStartAutoTournament: () -> Unit,
    onStopAutoTournament: () -> Unit,
    onWatchFixtureLive: (TournamentFixtureEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTournament = state.tournaments.firstOrNull { it.id == state.activeTournamentId }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Creation Controls
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 14.dp,
                        borderWidth = 2.5.dp,
                        shadowOffset = 3.5.dp
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("ROUND-ROBIN ENGINE LEAGUE", style = MaterialTheme.typography.titleLarge, color = ArenaColors.TextPrimary)
                Text(
                    "All five AI bots battle in an automated offline schedule (Win = 1.0, Draw = 0.5, Loss = 0.0).",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCreateTournament(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("create_single_rr_button")
                    ) { Text("NEW 10-GAME CUP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }

                    OutlinedButton(
                        onClick = { onCreateTournament(true) },
                        modifier = Modifier.weight(1f).height(46.dp).testTag("create_double_rr_button")
                    ) { Text("DOUBLE RR (20)", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }

        if (activeTournament == null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .comicPanel(
                            background = ArenaColors.SurfaceDark,
                            borderColor = ArenaColors.InkOutline,
                            cornerRadius = 14.dp,
                            borderWidth = 2.5.dp,
                            shadowOffset = 3.5.dp
                        )
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ArenaColors.GoldAccent, modifier = Modifier.size(40.dp))
                    Text("Start Your First Offline Tournament", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
                    Text(
                        "Create a Single or Double Round-Robin league above to pit all five bots against each other.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArenaColors.TextSecondary
                    )
                }
            }
        } else {
            // Active Tournament Banner & Auto-Play Controls
            item {
                val progress = if (activeTournament.totalFixtures > 0) {
                    activeTournament.completedFixtures.toFloat() / activeTournament.totalFixtures.toFloat()
                } else 0f

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .comicPanel(
                            background = ArenaColors.SurfaceElevated,
                            borderColor = if (activeTournament.isCompleted) ArenaColors.GoldAccent else ArenaColors.InkOutline,
                            cornerRadius = 14.dp,
                            borderWidth = 2.5.dp,
                            shadowOffset = 3.5.dp
                        )
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(activeTournament.title, style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
                            Text(
                                "${activeTournament.completedFixtures} / ${activeTournament.totalFixtures} fixtures completed",
                                style = MaterialTheme.typography.labelSmall,
                                color = ArenaColors.TacticalCyan
                            )
                        }
                        if (!activeTournament.isCompleted) {
                            Button(
                                onClick = { if (state.isAutoTournamentRunning) onStopAutoTournament() else onStartAutoTournament() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (state.isAutoTournamentRunning) ArenaColors.WarnOrange else ArenaColors.ElectricGreen,
                                    contentColor = ArenaColors.TextOnAccent
                                ),
                                modifier = Modifier.height(42.dp).testTag("auto_play_tournament_button")
                            ) {
                                Icon(
                                    if (state.isAutoTournamentRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (state.isAutoTournamentRunning) "STOP AUTO" else "AUTO-RUN ALL",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = ArenaColors.ElectricGreen,
                        trackColor = ArenaColors.BgDeepNavy
                    )

                    if (activeTournament.isCompleted && activeTournament.championBotId != null) {
                        val champ = BotCatalog.byNameOrDefault(activeTournament.championBotId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ArenaColors.GoldAccent.copy(alpha = 0.16f))
                                .border(1.dp, ArenaColors.GoldAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = "Champion", tint = ArenaColors.GoldAccent, modifier = Modifier.size(28.dp))
                            Column {
                                Text("TOURNAMENT CHAMPION", style = MaterialTheme.typography.labelSmall, color = ArenaColors.GoldAccent, fontWeight = FontWeight.Bold)
                                Text(champ.name, style = MaterialTheme.typography.titleMedium, color = ArenaColors.TextPrimary)
                            }
                        }
                    }
                }
            }

            // Live Standings Table
            item {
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
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComicSectionHeader(title = "POINTS TABLE", accent = ArenaColors.TacticalCyan)
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        Text("#", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, modifier = Modifier.width(22.dp))
                        Text("BOT", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, modifier = Modifier.weight(1f))
                        Text("P", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, modifier = Modifier.width(26.dp))
                        Text("W", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, modifier = Modifier.width(26.dp))
                        Text("D", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, modifier = Modifier.width(26.dp))
                        Text("L", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, modifier = Modifier.width(26.dp))
                        Text("PTS", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen, modifier = Modifier.width(36.dp))
                    }
                    standings.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (idx == 0) ArenaColors.ElectricGreen.copy(alpha = 0.08f) else ArenaColors.BgDeepNavy)
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary, modifier = Modifier.width(22.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                BotAvatarEmblem(bot = row.bot, size = 22.dp)
                                Text(row.bot.shortName, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Text("${row.played}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary, modifier = Modifier.width(26.dp))
                            Text("${row.wins}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen, modifier = Modifier.width(26.dp))
                            Text("${row.draws}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary, modifier = Modifier.width(26.dp))
                            Text("${row.losses}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.DangerRed, modifier = Modifier.width(26.dp))
                            Text(String.format("%.1f", row.points), style = MaterialTheme.typography.labelMedium, color = ArenaColors.ElectricGreen, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
                        }
                    }
                }
            }

            // Fixtures Schedule
            item {
                ComicSectionHeader(title = "MATCH SCHEDULE", accent = ArenaColors.ElectricGreen)
            }
            items(state.activeTournamentFixtures, key = { it.id }) { fixture ->
                val w = BotCatalog.byNameOrDefault(fixture.whiteBotId)
                val b = BotCatalog.byNameOrDefault(fixture.blackBotId)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .comicPanel(
                            background = ArenaColors.SurfaceDark,
                            borderColor = if (fixture.status == "RUNNING") ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                            cornerRadius = 10.dp,
                            borderWidth = 2.dp,
                            shadowOffset = 2.5.dp
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "R${fixture.roundIndex} • ${w.shortName} (W) vs ${b.shortName} (B)",
                            style = MaterialTheme.typography.titleSmall,
                            color = ArenaColors.TextPrimary
                        )
                        Text(
                            text = when (fixture.status) {
                                "COMPLETED" -> "${fixture.resultCode ?: ""} • ${fixture.resultDetail ?: ""} (${fixture.totalMoves} ply)"
                                "RUNNING" -> "In progress..."
                                else -> "Pending"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (fixture.status == "RUNNING") ArenaColors.ElectricGreen else ArenaColors.TextSecondary
                        )
                    }

                    if (fixture.status != "COMPLETED") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArenaColors.ElectricGreen.copy(alpha = 0.16f))
                                .clickable { onWatchFixtureLive(fixture) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                                .testTag("watch_fixture_${fixture.id}")
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = "Watch Live", tint = ArenaColors.ElectricGreen, modifier = Modifier.size(14.dp))
                            Text("WATCH", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ArenaColors.BgDeepNavy)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(fixture.resultCode ?: "-", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TacticalCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
