package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.chess.ai.BotCatalog
import com.example.chess.ai.BotId
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.controller.ColorPreference
import com.example.chess.controller.DifficultyPreset
import com.example.chess.controller.HumanVsBotUiState
import com.example.chess.controller.LearningAssistanceSettings
import com.example.chess.data.ArenaSettings
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.engine.PieceType
import com.example.ui.board.AnimatedEvalBar
import com.example.ui.board.BotAvatarEmblem
import com.example.ui.board.PromotionPickerDialog
import com.example.ui.board.SharedChessboard
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.ComicSectionHeader
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel

@Composable
fun HumanVsBotScreen(
    state: HumanVsBotUiState,
    arenaSettings: ArenaSettings,
    onSelectDifficulty: (DifficultyPreset) -> Unit,
    onSelectBot: (BotId) -> Unit,
    onSelectColor: (ColorPreference) -> Unit,
    onUpdateAssistance: ((LearningAssistanceSettings) -> LearningAssistanceSettings) -> Unit,
    onStartNewGame: () -> Unit,
    onOpenSetup: () -> Unit,
    onSquareTapped: (Int) -> Unit,
    onDragMove: (Int, Int) -> Unit,
    onConfirmPromotion: (PieceType) -> Unit,
    onCancelPromotion: () -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onRestart: () -> Unit,
    onFlipBoard: () -> Unit,
    onResign: () -> Unit,
    onOfferDraw: () -> Unit,
    onAnalyzeCompleted: () -> Unit,
    onDismissEndModal: () -> Unit,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReturnLive: () -> Unit,
    onCopyPgn: () -> Unit,
    onCopyFen: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.isSetupPhase) {
        HumanVsBotSetupView(
            state = state,
            onSelectDifficulty = onSelectDifficulty,
            onSelectBot = onSelectBot,
            onSelectColor = onSelectColor,
            onUpdateAssistance = onUpdateAssistance,
            onStartNewGame = onStartNewGame,
            modifier = modifier
        )
        return
    }

    var showAssistanceDialog by remember { mutableStateOf(false) }
    var showResignConfirm by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 760.dp

        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1.08f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HumanVsBotBoardSection(
                        state = state,
                        arenaSettings = arenaSettings,
                        onSquareTapped = onSquareTapped,
                        onDragMove = onDragMove
                    )
                }
                Column(
                    modifier = Modifier.weight(0.92f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HumanVsBotSidePanels(
                        state = state,
                        onUndo = onUndo,
                        onHint = onHint,
                        onRestart = onRestart,
                        onFlipBoard = onFlipBoard,
                        onResignRequest = { showResignConfirm = true },
                        onOfferDraw = onOfferDraw,
                        onOpenAssistance = { showAssistanceDialog = true },
                        onOpenSetup = onOpenSetup,
                        onJumpReviewPly = onJumpReviewPly,
                        onReviewPrev = onReviewPrev,
                        onReviewNext = onReviewNext,
                        onReturnLive = onReturnLive,
                        onCopyPgn = onCopyPgn,
                        onCopyFen = onCopyFen
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HumanVsBotBoardSection(
                    state = state,
                    arenaSettings = arenaSettings,
                    onSquareTapped = onSquareTapped,
                    onDragMove = onDragMove
                )
                HumanVsBotSidePanels(
                    state = state,
                    onUndo = onUndo,
                    onHint = onHint,
                    onRestart = onRestart,
                    onFlipBoard = onFlipBoard,
                    onResignRequest = { showResignConfirm = true },
                    onOfferDraw = onOfferDraw,
                    onOpenAssistance = { showAssistanceDialog = true },
                    onOpenSetup = onOpenSetup,
                    onJumpReviewPly = onJumpReviewPly,
                    onReviewPrev = onReviewPrev,
                    onReviewNext = onReviewNext,
                    onReturnLive = onReturnLive,
                    onCopyPgn = onCopyPgn,
                    onCopyFen = onCopyFen
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    val promo = state.pendingPromotion
    if (promo != null) {
        PromotionPickerDialog(
            color = promo.color,
            onSelectPiece = onConfirmPromotion,
            onDismiss = onCancelPromotion
        )
    }

    if (showAssistanceDialog) {
        Dialog(onDismissRequest = { showAssistanceDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .comicPanel(
                        background = ArenaColors.SurfaceDark,
                        borderColor = ArenaColors.InkOutline,
                        cornerRadius = 16.dp,
                        borderWidth = 3.dp,
                        shadowOffset = 4.dp
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("LEARNING ASSISTANCE", style = MaterialTheme.typography.titleMedium, color = ArenaColors.TacticalCyan)
                AssistanceTogglesBlock(
                    assistance = state.assistance,
                    onUpdate = onUpdateAssistance
                )
                Button(
                    onClick = { showAssistanceDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) { Text("DONE", style = MaterialTheme.typography.labelLarge) }
            }
        }
    }

    if (showResignConfirm) {
        AlertDialog(
            onDismissRequest = { showResignConfirm = false },
            containerColor = ArenaColors.SurfaceDark,
            title = { Text("Resign Match?", color = ArenaColors.TextPrimary) },
            text = { Text("Are you sure you want to resign against ${state.selectedBot.name}?", color = ArenaColors.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showResignConfirm = false
                    onResign()
                }) { Text("RESIGN", color = ArenaColors.DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirm = false }) { Text("CANCEL", color = ArenaColors.TextSecondary) }
            }
        )
    }

    if (state.showEndModal && state.outcome.isTerminal) {
        val humanWon = state.outcome.winner == state.humanColor
        val headline = when {
            state.outcome.winner == null -> "DRAW • ${state.outcome.pgnResult}"
            humanWon -> "VICTORY! • ${state.outcome.pgnResult}"
            else -> "DEFEAT • ${state.outcome.pgnResult}"
        }
        Dialog(onDismissRequest = onDismissEndModal) {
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
                    .testTag("hvb_end_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ArenaColors.ElectricGreen, modifier = Modifier.size(28.dp))
                    Column {
                        Text(headline, style = MaterialTheme.typography.titleLarge, color = ArenaColors.ElectricGreen)
                        Text("${state.outcome.detail} • ${state.moveRecords.size} ply", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ArenaColors.BgDeepNavy)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("YOU (${state.humanColor.name})", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TacticalCyan)
                        Text("${String.format("%.1f", state.humanStats.accuracyPct)}% est. • ${String.format("%.0f", state.humanStats.acpl)} ACPL", style = MaterialTheme.typography.labelMedium, color = ArenaColors.TextPrimary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(state.selectedBot.shortName.uppercase(), style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen)
                        Text("${String.format("%.1f", state.botStats.accuracyPct)}% est. • ${String.format("%.0f", state.botStats.acpl)} ACPL", style = MaterialTheme.typography.labelMedium, color = ArenaColors.TextPrimary)
                    }
                }
                Button(
                    onClick = onAnalyzeCompleted,
                    colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.TacticalCyan, contentColor = ArenaColors.TextOnAccent),
                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("hvb_analyze_game_button")
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ANALYZE COMPLETED GAME", style = MaterialTheme.typography.labelLarge)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRestart,
                        colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) { Text("REMATCH", style = MaterialTheme.typography.labelLarge) }
                    OutlinedButton(
                        onClick = onOpenSetup,
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) { Text("NEW SETUP", style = MaterialTheme.typography.labelSmall) }
                }
                OutlinedButton(
                    onClick = onCopyPgn,
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) { Text("COPY PGN", style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

@Composable
private fun HumanVsBotSetupView(
    state: HumanVsBotUiState,
    onSelectDifficulty: (DifficultyPreset) -> Unit,
    onSelectBot: (BotId) -> Unit,
    onSelectColor: (ColorPreference) -> Unit,
    onUpdateAssistance: ((LearningAssistanceSettings) -> LearningAssistanceSettings) -> Unit,
    onStartNewGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("HUMAN VS BOT SETUP", style = MaterialTheme.typography.titleLarge, color = ArenaColors.TextPrimary)
        Text(
            "Challenge any of the five AI personalities offline. All learning aids can be toggled independently.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextSecondary
        )

        // Difficulty Presets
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
            ComicSectionHeader(title = "DIFFICULTY PRESET", accent = ArenaColors.TacticalCyan)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DifficultyPreset.entries.forEach { diff ->
                    val selected = state.selectedDifficulty == diff
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) ArenaColors.ElectricGreen.copy(alpha = 0.2f) else ArenaColors.BgDeepNavy)
                            .border(1.5.dp, if (selected) ArenaColors.ElectricGreen else ArenaColors.InkOutline, RoundedCornerShape(9.dp))
                            .clickable { onSelectDifficulty(diff) }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("hvb_diff_${diff.name.lowercase()}")
                    ) {
                        Text(
                            text = diff.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) ArenaColors.ElectricGreen else ArenaColors.TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(state.selectedDifficulty.subtitle, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
        }

        // AI Opponent Cards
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ComicSectionHeader(title = "SELECT AI OPPONENT", accent = ArenaColors.TacticalCyan)
            BotCatalog.all.forEach { bot ->
                val selected = state.selectedBot.id == bot.id
                val accent = Color(bot.accentHex)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) accent.copy(alpha = 0.14f) else ArenaColors.BgDeepNavy)
                        .border(1.5.dp, if (selected) accent else ArenaColors.InkOutline, RoundedCornerShape(10.dp))
                        .clickable { onSelectBot(bot.id) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BotAvatarEmblem(bot = bot, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(bot.name, style = MaterialTheme.typography.titleSmall, color = ArenaColors.TextPrimary)
                            Text(bot.estimatedEloLabel, style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                        Text(bot.personalityTagline, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
                    }
                    if (selected) {
                        Text("SELECTED", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Choose Side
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
            ComicSectionHeader(title = "PLAY AS", accent = ArenaColors.TacticalCyan)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorPreference.entries.forEach { pref ->
                    val selected = state.colorPreference == pref
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) ArenaColors.TacticalCyan.copy(alpha = 0.2f) else ArenaColors.BgDeepNavy)
                            .border(1.5.dp, if (selected) ArenaColors.TacticalCyan else ArenaColors.InkOutline, RoundedCornerShape(10.dp))
                            .clickable { onSelectColor(pref) }
                            .testTag("hvb_color_${pref.name.lowercase()}")
                    ) {
                        Text(
                            text = pref.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) ArenaColors.TacticalCyan else ArenaColors.TextPrimary
                        )
                    }
                }
            }
        }

        // Learning Assistance Toggles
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ComicSectionHeader(title = "OPTIONAL LEARNING ASSISTANCE", accent = ArenaColors.TacticalCyan)
            AssistanceTogglesBlock(assistance = state.assistance, onUpdate = onUpdateAssistance)
        }

        Button(
            onClick = onStartNewGame,
            colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("hvb_start_new_game_button")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("START NEW GAME", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun AssistanceTogglesBlock(
    assistance: LearningAssistanceSettings,
    onUpdate: ((LearningAssistanceSettings) -> LearningAssistanceSettings) -> Unit
) {
    AssistanceRow("Show Legal Move Destinations", assistance.showLegalMoves) { v -> onUpdate { it.copy(showLegalMoves = v) } }
    AssistanceRow("Show Engine Evaluation Bar", assistance.showEngineEval) { v -> onUpdate { it.copy(showEngineEval = v) } }
    AssistanceRow("Enable Best Move Hints", assistance.showBestMoveHint) { v -> onUpdate { it.copy(showBestMoveHint = v) } }
    AssistanceRow("Show Move Classification Badges", assistance.showMoveClassification) { v -> onUpdate { it.copy(showMoveClassification = v) } }
    AssistanceRow("Show Live Coach Commentary", assistance.showCoachCommentary) { v -> onUpdate { it.copy(showCoachCommentary = v) } }
}

@Composable
private fun AssistanceRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = ArenaColors.TextOnAccent, checkedTrackColor = ArenaColors.ElectricGreen)
        )
    }
}

@Composable
private fun HumanVsBotBoardSection(
    state: HumanVsBotUiState,
    arenaSettings: ArenaSettings,
    onSquareTapped: (Int) -> Unit,
    onDragMove: (Int, Int) -> Unit
) {
    val topColor = if (state.boardFlipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = if (state.boardFlipped) PieceColor.BLACK else PieceColor.WHITE
    val matWhite = ChessRules.materialBalanceWhiteCp(state.displayedPosition)

    PlayerStripRow(
        name = if (topColor == state.humanColor) "You" else state.selectedBot.name,
        subtitle = if (topColor == state.humanColor) "Human • ${topColor.name}" else "${state.selectedBot.estimatedEloLabel} • ${state.selectedDifficulty.label}",
        color = topColor,
        isBot = topColor != state.humanColor,
        botProfile = state.selectedBot,
        capturedPieces = if (topColor == state.humanColor) state.humanStats.capturedPieces else state.botStats.capturedPieces,
        matAdvCp = if (topColor == PieceColor.WHITE) matWhite else -matWhite,
        isActiveTurn = !state.outcome.isTerminal && state.displayedPosition.sideToMove == topColor,
        isThinking = state.isAiThinking && topColor != state.humanColor
    )

    val arrows = listOfNotNull(state.hintArrow)
    val scale = arenaSettings.boardSizeScale.coerceIn(0.82f, 1.0f)
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.fillMaxWidth(scale).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.assistance.showEngineEval) {
                AnimatedEvalBar(
                    scoreWhiteCp = state.displayedEvalWhiteCp,
                    mateInMovesWhite = state.displayedMateWhite,
                    flipped = state.boardFlipped,
                    modifier = Modifier.fillMaxHeight()
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                SharedChessboard(
                    position = state.displayedPosition,
                    lastMoveFrom = state.displayedRecord?.move?.from,
                    lastMoveTo = state.displayedRecord?.move?.to,
                    lastMoveClassification = if (state.assistance.showMoveClassification) state.displayedRecord?.classification else null,
                    arrows = arrows,
                    boardTheme = arenaSettings.boardTheme,
                    flipped = state.boardFlipped,
                    showCoordinates = arenaSettings.showCoordinates,
                    showTacticalArrows = state.assistance.showBestMoveHint && arrows.isNotEmpty(),
                    animationsEnabled = arenaSettings.animationsEnabled,
                    animationNonce = state.animationNonce,
                    interactive = state.isHumanTurn && !state.isAiThinking,
                    allowedMoveColor = state.humanColor,
                    selectedSquare = state.selectedSquare,
                    legalTargetsForSelected = state.legalTargetsForSelected,
                    showLegalMoveDots = state.assistance.showLegalMoves,
                    onSquareTapped = onSquareTapped,
                    onDragMoveAttempt = onDragMove,
                    modifier = Modifier.aspectRatio(1f)
                )
            }
        }
    }

    PlayerStripRow(
        name = if (bottomColor == state.humanColor) "You" else state.selectedBot.name,
        subtitle = if (bottomColor == state.humanColor) "Human • ${bottomColor.name}" else "${state.selectedBot.estimatedEloLabel} • ${state.selectedDifficulty.label}",
        color = bottomColor,
        isBot = bottomColor != state.humanColor,
        botProfile = state.selectedBot,
        capturedPieces = if (bottomColor == state.humanColor) state.humanStats.capturedPieces else state.botStats.capturedPieces,
        matAdvCp = if (bottomColor == PieceColor.WHITE) matWhite else -matWhite,
        isActiveTurn = !state.outcome.isTerminal && state.displayedPosition.sideToMove == bottomColor,
        isThinking = state.isAiThinking && bottomColor != state.humanColor
    )
}

@Composable
private fun PlayerStripRow(
    name: String,
    subtitle: String,
    color: PieceColor,
    isBot: Boolean,
    botProfile: com.example.chess.ai.BotProfile,
    capturedPieces: List<Int>,
    matAdvCp: Int,
    isActiveTurn: Boolean,
    isThinking: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .comicPanel(
                background = if (isActiveTurn) ArenaColors.SurfaceElevated else ArenaColors.SurfaceDark,
                borderColor = if (isActiveTurn) ArenaColors.ElectricGreen else ArenaColors.InkOutline,
                cornerRadius = 12.dp,
                borderWidth = 2.dp,
                shadowOffset = 3.dp
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isBot) {
            BotAvatarEmblem(bot = botProfile, size = 32.dp)
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(ArenaColors.TacticalCyan.copy(alpha = 0.2f))
                    .border(2.dp, ArenaColors.InkOutline, CircleShape)
            ) {
                Text("YOU", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TacticalCyan, fontWeight = FontWeight.Bold)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (color == PieceColor.WHITE) Color(0xFFF2FBFF) else Color(0xFF242D4C))
                        .border(1.5.dp, ArenaColors.InkOutline, CircleShape)
                )
                Text(name, style = MaterialTheme.typography.titleSmall, color = ArenaColors.TextPrimary)
                if (isThinking) {
                    Text("• THINKING...", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen)
                } else if (isActiveTurn) {
                    Text("• YOUR TURN", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TacticalCyan)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (capturedPieces.isNotEmpty()) {
                    val glyphs = capturedPieces.takeLast(8).joinToString("") { p ->
                        val t = PieceCode.typeOf(p)
                        if (t == null) "" else if (p > 0) t.unicodeWhite else t.unicodeBlack
                    }
                    Text(glyphs, fontSize = 11.sp, color = ArenaColors.TextSecondary)
                }
                if (matAdvCp >= 100) {
                    Text("+${matAdvCp / 100}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HumanVsBotSidePanels(
    state: HumanVsBotUiState,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onRestart: () -> Unit,
    onFlipBoard: () -> Unit,
    onResignRequest: () -> Unit,
    onOfferDraw: () -> Unit,
    onOpenAssistance: () -> Unit,
    onOpenSetup: () -> Unit,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReturnLive: () -> Unit,
    onCopyPgn: () -> Unit,
    onCopyFen: () -> Unit
) {
    // Hint or Coach Commentary Card
    if (state.hintText != null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ArenaColors.ElectricGreen.copy(alpha = 0.15f))
                .border(1.dp, ArenaColors.ElectricGreen.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Filled.Lightbulb, contentDescription = "Hint", tint = ArenaColors.ElectricGreen, modifier = Modifier.size(18.dp))
            Text(state.hintText, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextPrimary, fontWeight = FontWeight.SemiBold)
        }
    }

    if (state.assistance.showCoachCommentary) {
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val rec = state.displayedRecord
                Text(
                    text = if (rec != null && state.assistance.showMoveClassification) {
                        "${rec.classification.symbol} ${rec.classification.label.uppercase()} • ${rec.san}"
                    } else "COACH",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rec != null && state.assistance.showMoveClassification) Color(rec.classification.colorHex) else ArenaColors.TacticalCyan,
                    fontWeight = FontWeight.Bold
                )
                if (state.assistance.showEngineEval) {
                    Text(
                        "Eval ${MoveAnalyzer.formatEval(state.displayedEvalWhiteCp, state.displayedMateWhite)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.TacticalCyan
                    )
                }
            }
            Text(state.displayedCommentary, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextPrimary)
            state.opening?.let { op ->
                Text("${op.eco} • ${op.name}", style = MaterialTheme.typography.labelSmall, color = ArenaColors.GoldAccent)
            }
        }
    }

    // Human Controls Dock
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
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = onUndo,
                enabled = state.moveRecords.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("hvb_undo_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("UNDO", style = MaterialTheme.typography.labelSmall)
            }
            Button(
                onClick = onHint,
                enabled = state.isHumanTurn && !state.isAiThinking && state.assistance.showBestMoveHint,
                colors = ButtonDefaults.buttonColors(containerColor = ArenaColors.ElectricGreen, contentColor = ArenaColors.TextOnAccent),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("hvb_hint_button")
            ) {
                Icon(Icons.Filled.Lightbulb, contentDescription = "Hint", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("HINT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onRestart,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.weight(1f).height(46.dp).testTag("hvb_restart_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Restart", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("RESTART", style = MaterialTheme.typography.labelSmall)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactChipButton(Icons.Filled.Handshake, "Draw", "hvb_draw_button", onOfferDraw)
            CompactChipButton(Icons.Filled.Flag, "Resign", "hvb_resign_button", onResignRequest, tint = ArenaColors.DangerRed)
            CompactChipButton(Icons.Filled.SwapVert, "Flip", "hvb_flip_button", onFlipBoard)
            CompactChipButton(Icons.Filled.Tune, "Aids", "hvb_aids_button", onOpenAssistance)
            CompactChipButton(Icons.Filled.ContentCopy, "PGN", "hvb_pgn_button", onCopyPgn)
            CompactChipButton(Icons.Filled.ContentCopy, "FEN", "hvb_fen_button", onCopyFen)
            CompactChipButton(Icons.Filled.PlayArrow, "Setup", "hvb_setup_button", onOpenSetup)
        }
    }

    // Compact Move History & Review Strip
    CompactMoveReviewCard(
        moves = state.moveRecords,
        activePly = state.activePly,
        isReviewMode = state.isInReviewMode,
        showClassification = state.assistance.showMoveClassification,
        onJumpPly = onJumpReviewPly,
        onPrev = onReviewPrev,
        onNext = onReviewNext,
        onReturnLive = onReturnLive
    )
}

@Composable
internal fun CompactChipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    tint: Color = ArenaColors.TacticalCyan
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ArenaColors.SurfaceElevated)
            .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextPrimary)
    }
}

@Composable
internal fun CompactMoveReviewCard(
    moves: List<com.example.viewmodel.MoveRecord>,
    activePly: Int,
    isReviewMode: Boolean,
    showClassification: Boolean,
    onJumpPly: (Int) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReturnLive: () -> Unit
) {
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isReviewMode) "REVIEWING PLY $activePly/${moves.size}" else "MOVES (${moves.size} ply)",
                style = MaterialTheme.typography.labelSmall,
                color = if (isReviewMode) ArenaColors.TacticalCyan else ArenaColors.TextSecondary,
                fontWeight = FontWeight.Bold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isReviewMode) {
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.ElectricGreen,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onReturnLive).padding(horizontal = 6.dp)
                    )
                }
                IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous", tint = ArenaColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next", tint = ArenaColors.TextPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (moves.isEmpty()) {
            Text("Moves will appear here in Standard Algebraic Notation.", style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextMuted)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                moves.forEach { rec ->
                    val active = rec.ply == activePly
                    val prefix = if (rec.moverColor == PieceColor.WHITE) "${rec.moveNumber}. " else ""
                    val sym = if (showClassification) " ${rec.classification.symbol}" else ""
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) ArenaColors.ElectricGreen.copy(alpha = 0.22f) else ArenaColors.BgDeepNavy)
                            .border(1.dp, if (active) ArenaColors.ElectricGreen else ArenaColors.BorderHairline, RoundedCornerShape(6.dp))
                            .clickable { onJumpPly(rec.ply) }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$prefix${rec.san}$sym",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = if (active) ArenaColors.ElectricGreen else ArenaColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}
