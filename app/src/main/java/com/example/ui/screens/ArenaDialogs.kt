package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotId
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.engine.PieceColor
import com.example.ui.board.BotAvatarEmblem
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel
import com.example.viewmodel.ArenaUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchupSelectorSheet(
    currentWhite: BotId,
    currentBlack: BotId,
    onDismiss: () -> Unit,
    onApplyMatchup: (white: BotId, black: BotId, autoStart: Boolean) -> Unit,
    onRandomMatch: () -> Unit
) {
    var selectedWhite by remember(currentWhite) { mutableStateOf(currentWhite) }
    var selectedBlack by remember(currentBlack) { mutableStateOf(currentBlack) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ArenaColors.SurfaceDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("BOT MATCHUP ARENA", style = MaterialTheme.typography.titleLarge, color = ArenaColors.TextPrimary)
                    Text(
                        "Mirror matches supported • Elo figures are estimated personality targets",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArenaColors.TextSecondary
                    )
                }
            }

            // White Selector
            BotSelectionRow(
                title = "WHITE ENGINE",
                selected = selectedWhite,
                onSelect = { selectedWhite = it }
            )

            // Black Selector
            BotSelectionRow(
                title = "BLACK ENGINE",
                selected = selectedBlack,
                onSelect = { selectedBlack = it }
            )

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onApplyMatchup(selectedWhite, selectedBlack, true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ArenaColors.ElectricGreen,
                        contentColor = ArenaColors.TextOnAccent
                    ),
                    modifier = Modifier.weight(1.3f).height(48.dp).testTag("quick_match_start_button")
                ) {
                    Text("QUICK MATCH", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onRandomMatch,
                    modifier = Modifier.weight(0.9f).height(48.dp).testTag("sheet_random_match_button")
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = "Random Match", modifier = Modifier.size(16.dp))
                    Text(" RANDOM", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Curated Matchup Presets
            Text("MATCHUP PRESETS", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TacticalCyan)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BotCatalog.presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ArenaColors.BgDeepNavy)
                            .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(10.dp))
                            .clickable { onApplyMatchup(preset.whiteBot, preset.blackBot, true) }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("preset_${preset.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.title, style = MaterialTheme.typography.titleSmall, color = ArenaColors.TextPrimary)
                            Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                        }
                        Text(
                            text = "LAUNCH",
                            style = MaterialTheme.typography.labelSmall,
                            color = ArenaColors.ElectricGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun BotSelectionRow(
    title: String,
    selected: BotId,
    onSelect: (BotId) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
        BotCatalog.all.forEach { bot ->
            val isSelected = bot.id == selected
            val accent = Color(bot.accentHex)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) accent.copy(alpha = 0.14f) else ArenaColors.BgDeepNavy)
                    .border(
                        1.dp,
                        if (isSelected) accent else ArenaColors.BorderHairline,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(bot.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BotAvatarEmblem(bot = bot, size = 34.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(bot.name, style = MaterialTheme.typography.titleSmall, color = ArenaColors.TextPrimary)
                        Text(bot.estimatedEloLabel, style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                    Text(
                        "${bot.targetDepthLabel} • ${bot.personalityTagline}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArenaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isSelected) {
                    Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun GameEndResultDialog(
    state: ArenaUiState,
    pgn: String,
    onDismiss: () -> Unit,
    onRematch: () -> Unit,
    onRandomMatch: () -> Unit,
    onReviewGame: () -> Unit,
    onCopyPgn: () -> Unit
) {
    val outcome = state.outcome
    val winnerName = when (outcome.winner) {
        PieceColor.WHITE -> "${state.whiteBot.name} (White)"
        PieceColor.BLACK -> "${state.blackBot.name} (Black)"
        null -> "Draw — ${outcome.detail}"
    }
    val durationSec = (state.matchDurationMs / 1000L).coerceAtLeast(1L)
    val durationText = if (durationSec >= 60) "${durationSec / 60}m ${durationSec % 60}s" else "${durationSec}s"

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .comicPanel(
                    background = ArenaColors.SurfaceDark,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 18.dp,
                    borderWidth = 3.dp,
                    shadowOffset = 5.dp
                )
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .testTag("game_end_result_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = "Match Result",
                    tint = ArenaColors.ElectricGreen,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = "${outcome.title.uppercase()} • ${outcome.pgnResult}",
                        style = MaterialTheme.typography.titleLarge,
                        color = ArenaColors.ElectricGreen
                    )
                    Text(
                        text = "$winnerName • ${outcome.detail}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArenaColors.TextPrimary
                    )
                }
            }

            // Accuracy & ACPL Comparison
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EndBotSummaryBox(
                    bot = state.whiteBot,
                    side = "WHITE",
                    acc = state.whiteStats.accuracyPct,
                    acpl = state.whiteStats.acpl,
                    brilliants = state.whiteStats.brilliants,
                    greats = state.whiteStats.greats,
                    mistakes = state.whiteStats.mistakes,
                    blunders = state.whiteStats.blunders,
                    modifier = Modifier.weight(1f)
                )
                EndBotSummaryBox(
                    bot = state.blackBot,
                    side = "BLACK",
                    acc = state.blackStats.accuracyPct,
                    acpl = state.blackStats.acpl,
                    brilliants = state.blackStats.brilliants,
                    greats = state.blackStats.greats,
                    mistakes = state.blackStats.mistakes,
                    blunders = state.blackStats.blunders,
                    modifier = Modifier.weight(1f)
                )
            }

            // Match metadata
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ArenaColors.BgDeepNavy)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Moves: ${state.moveRecords.size} ply", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
                Text("Duration: $durationText", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
                Text(
                    "Eval: ${MoveAnalyzer.formatEval(state.liveEvalWhiteCp, state.liveMateWhite)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArenaColors.TacticalCyan
                )
            }

            // PGN Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ArenaColors.BgDeepNavy)
                    .padding(8.dp)
            ) {
                Text(
                    text = pgn,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = ArenaColors.TextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Primary Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRematch,
                    colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                    modifier = Modifier.weight(1f).height(46.dp).testTag("end_rematch_button")
                ) { Text("REMATCH", style = MaterialTheme.typography.labelLarge) }

                OutlinedButton(
                    onClick = onRandomMatch,
                    modifier = Modifier.weight(1f).height(46.dp).testTag("end_random_button")
                ) { Text("NEW RANDOM", style = MaterialTheme.typography.labelLarge) }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onReviewGame,
                    modifier = Modifier.weight(1f).height(44.dp).testTag("end_review_button")
                ) { Text("REVIEW GAME", style = MaterialTheme.typography.labelSmall) }

                OutlinedButton(
                    onClick = onCopyPgn,
                    modifier = Modifier.weight(1f).height(44.dp).testTag("end_copy_pgn_button")
                ) { Text("COPY PGN", style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

@Composable
private fun EndBotSummaryBox(
    bot: com.example.chess.ai.BotProfile,
    side: String,
    acc: Double,
    acpl: Double,
    brilliants: Int,
    greats: Int,
    mistakes: Int,
    blunders: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .comicPanel(
                background = ArenaColors.BgDeepNavy,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 10.dp,
                borderWidth = 2.dp,
                shadowOffset = 2.5.dp
            )
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotAvatarEmblem(bot = bot, size = 24.dp)
            Text("$side • ${bot.shortName}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextPrimary, maxLines = 1)
        }
        Text(
            "${String.format("%.1f", acc)}% est. • ${String.format("%.0f", acpl)} ACPL",
            style = MaterialTheme.typography.labelSmall,
            color = ArenaColors.ElectricGreen
        )
        Text(
            "!! $brilliants  ! $greats  ? $mistakes  ?? $blunders",
            style = MaterialTheme.typography.labelSmall,
            color = ArenaColors.TextSecondary
        )
    }
}
