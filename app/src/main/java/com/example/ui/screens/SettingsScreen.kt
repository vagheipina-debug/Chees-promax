package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.example.chess.data.ArenaSettings
import com.example.chess.data.BoardTheme
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.comicPanel
import com.example.viewmodel.ArenaUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: ArenaUiState,
    onUpdateSettings: ((ArenaSettings) -> ArenaSettings) -> Unit,
    onRunSelfTests: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = state.settings
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Board Theme Selector
        SettingsSectionCard("CHESSBOARD THEME") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BoardTheme.entries.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { theme ->
                            val selected = s.boardTheme == theme
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .comicPanel(
                                        background = if (selected) ArenaColors.SurfaceHighlight else ArenaColors.BgDeepNavy,
                                        borderColor = if (selected) ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                                        cornerRadius = 10.dp,
                                        borderWidth = 2.dp,
                                        shadowOffset = 2.dp
                                    )
                                    .clickable { onUpdateSettings { it.copy(boardTheme = theme) } }
                                    .padding(10.dp)
                                    .testTag("board_theme_${theme.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 2x2 miniature swatch
                                Column(modifier = Modifier.clip(RoundedCornerShape(4.dp))) {
                                    Row {
                                        Box(Modifier.size(12.dp).background(Color(theme.lightSquareHex)))
                                        Box(Modifier.size(12.dp).background(Color(theme.darkSquareHex)))
                                    }
                                    Row {
                                        Box(Modifier.size(12.dp).background(Color(theme.darkSquareHex)))
                                        Box(Modifier.size(12.dp).background(Color(theme.lightSquareHex)))
                                    }
                                }
                                Text(
                                    text = theme.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) ArenaColors.ElectricGreen else ArenaColors.TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Spectator Display & Independent Audio/Animation Toggles
        SettingsSectionCard("SPECTATOR DISPLAY & FEEDBACK") {
            SettingToggleRow("Synthesized Sound Effects", "Offline move clicks, captures, checks & chimes", s.soundEnabled) { v ->
                onUpdateSettings { it.copy(soundEnabled = v) }
            }
            SettingToggleRow("Piece Movement Animations", "Smooth spring sliding transitions", s.animationsEnabled) { v ->
                onUpdateSettings { it.copy(animationsEnabled = v) }
            }
            SettingToggleRow("Tactical Board Arrows", "Green Best • Yellow Tactical • Red Threat • Blue Alt", s.showTacticalArrows) { v ->
                onUpdateSettings { it.copy(showTacticalArrows = v) }
            }
            SettingToggleRow("Vertical Evaluation Bar", "Live White vs Black advantage meter", s.showEvalBar) { v ->
                onUpdateSettings { it.copy(showEvalBar = v) }
            }
            SettingToggleRow("Interactive Evaluation Graph", "Tap-to-jump match advantage curve", s.showEvalGraph) { v ->
                onUpdateSettings { it.copy(showEvalGraph = v) }
            }
            SettingToggleRow("Board Coordinates (a–h, 1–8)", "Show algebraic file & rank markers", s.showCoordinates) { v ->
                onUpdateSettings { it.copy(showCoordinates = v) }
            }
            SettingToggleRow("Claim 3-Fold & 50-Move Draws", "Bots claim FIDE draws; 5-fold & 75-move remain automatic", s.claimThreefoldAndFifty) { v ->
                onUpdateSettings { it.copy(claimThreefoldAndFifty = v) }
            }
        }

        // 3. Engine Tuning & Board Scale Sliders
        SettingsSectionCard("ENGINE TIMING & BOARD SCALE") {
            Text(
                "Engine Thinking Budget: ${s.thinkingBudgetMs} ms / move",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextPrimary
            )
            Slider(
                value = s.thinkingBudgetMs.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(thinkingBudgetMs = v.roundToInt().toLong()) } },
                valueRange = 100f..1000f,
                colors = SliderDefaults.colors(thumbColor = ArenaColors.ElectricGreen, activeTrackColor = ArenaColors.ElectricGreen)
            )

            Text(
                "Base Delay Between Moves (at 1x): ${s.baseMoveDelayMs} ms",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextPrimary
            )
            Slider(
                value = s.baseMoveDelayMs.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(baseMoveDelayMs = v.roundToInt().toLong()) } },
                valueRange = 150f..1800f,
                colors = SliderDefaults.colors(thumbColor = ArenaColors.TacticalCyan, activeTrackColor = ArenaColors.TacticalCyan)
            )

            Text(
                "Chessboard Size Scale: ${(s.boardSizeScale * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextPrimary
            )
            Slider(
                value = s.boardSizeScale,
                onValueChange = { v -> onUpdateSettings { it.copy(boardSizeScale = v) } },
                valueRange = 0.82f..1.0f,
                colors = SliderDefaults.colors(thumbColor = ArenaColors.ElectricGreen, activeTrackColor = ArenaColors.ElectricGreen)
            )
        }

        // 4. Engine Self-Test & Perft Diagnostics
        SettingsSectionCard("ENGINE SELF-TESTS & PERFT SUITE") {
            Text(
                "Verify Perft reference node counts (Initial, Kiwipete, Endgame Pins), castling through check, en passant discovered check, underpromotion, stalemate, checkmate, and all FIDE draw rules on-device.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextSecondary
            )
            Button(
                onClick = onRunSelfTests,
                enabled = !state.isRunningSelfTests,
                colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.TacticalCyan, contentColor = ArenaColors.TextOnAccent),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("run_engine_selftests_button")
            ) {
                if (state.isRunningSelfTests) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ArenaColors.TextOnAccent)
                    Spacer(Modifier.width(8.dp))
                    Text("RUNNING PERFT & RULE CHECKS...", style = MaterialTheme.typography.labelLarge)
                } else {
                    Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("RUN ENGINE SELF-TESTS", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (state.selfTestResults.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.selfTestResults.forEach { res ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArenaColors.BgDeepNavy)
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (res.passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                contentDescription = if (res.passed) "Passed" else "Failed",
                                tint = if (res.passed) ArenaColors.ElectricGreen else ArenaColors.DangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(res.name, style = MaterialTheme.typography.labelMedium, color = ArenaColors.TextPrimary)
                                Text(res.details, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // 5. Local Storage Management
        SettingsSectionCard("OFFLINE DATA MANAGEMENT") {
            OutlinedButton(
                onClick = { showResetConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ArenaColors.DangerRed),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("reset_stats_button")
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = "Reset Statistics", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("RESET ALL HISTORY & LEADERBOARD", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = ArenaColors.SurfaceDark,
            title = { Text("Reset Local Data?", color = ArenaColors.TextPrimary) },
            text = {
                Text(
                    "This clears all archived match history, bot leaderboard W/L/D stats, head-to-head records, and saved tournaments from this device.",
                    color = ArenaColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetStats()
                }) { Text("RESET", color = ArenaColors.DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("CANCEL", color = ArenaColors.TextSecondary) }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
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
        ComicSectionHeader(title = title, accent = ArenaColors.TacticalCyan)
        content()
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = ArenaColors.TextPrimary, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ArenaColors.TextOnAccent,
                checkedTrackColor = ArenaColors.ElectricGreen
            )
        )
    }
}
