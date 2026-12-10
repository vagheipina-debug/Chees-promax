package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.ai.BotProfile
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.MoveClassification
import com.example.chess.data.SpeedPreset
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.ui.board.AnimatedEvalBar
import com.example.ui.board.BotAvatarEmblem
import com.example.ui.board.SpectatorChessboard
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.ArenaAnalysisTab
import com.example.viewmodel.ArenaUiState
import com.example.viewmodel.MatchPlaybackStatus
import com.example.viewmodel.SideMatchStats
import kotlin.math.abs

@Composable
fun ArenaScreen(
    state: ArenaUiState,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStepOne: () -> Unit,
    onRestart: () -> Unit,
    onFlipBoard: () -> Unit,
    onRandomMatch: () -> Unit,
    onCopyPgn: () -> Unit,
    onCopyFen: () -> Unit,
    onSelectSpeed: (SpeedPreset) -> Unit,
    onOpenMatchupSheet: () -> Unit,
    onSelectAnalysisTab: (ArenaAnalysisTab) -> Unit,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReviewFirst: () -> Unit,
    onReturnLive: () -> Unit,
    onSetFilter: (MoveClassification?) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 760.dp

        if (isExpanded) {
            // Canonical Two-Pane Broadcast Layout for Tablets / Foldables / Landscape
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.08f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BoardHeroSection(
                        state = state,
                        onOpenMatchupSheet = onOpenMatchupSheet
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(0.92f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CoachAndOpeningBanner(state = state)
                    MatchControlsDock(
                        state = state,
                        onStartOrResume = onStartOrResume,
                        onPause = onPause,
                        onStepOne = onStepOne,
                        onRestart = onRestart,
                        onFlipBoard = onFlipBoard,
                        onRandomMatch = onRandomMatch,
                        onCopyPgn = onCopyPgn,
                        onSelectSpeed = onSelectSpeed
                    )
                    ArenaAnalysisHub(
                        state = state,
                        onSelectTab = onSelectAnalysisTab,
                        onJumpReviewPly = onJumpReviewPly,
                        onReviewPrev = onReviewPrev,
                        onReviewNext = onReviewNext,
                        onReviewFirst = onReviewFirst,
                        onReturnLive = onReturnLive,
                        onSetFilter = onSetFilter,
                        onCopyFen = onCopyFen
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        } else {
            // Mobile Board-First Vertical Priority Layout (Zero horizontal scroll)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BoardHeroSection(
                    state = state,
                    onOpenMatchupSheet = onOpenMatchupSheet
                )
                CoachAndOpeningBanner(state = state)
                MatchControlsDock(
                    state = state,
                    onStartOrResume = onStartOrResume,
                    onPause = onPause,
                    onStepOne = onStepOne,
                    onRestart = onRestart,
                    onFlipBoard = onFlipBoard,
                    onRandomMatch = onRandomMatch,
                    onCopyPgn = onCopyPgn,
                    onSelectSpeed = onSelectSpeed
                )
                ArenaAnalysisHub(
                    state = state,
                    onSelectTab = onSelectAnalysisTab,
                    onJumpReviewPly = onJumpReviewPly,
                    onReviewPrev = onReviewPrev,
                    onReviewNext = onReviewNext,
                    onReviewFirst = onReviewFirst,
                    onReturnLive = onReturnLive,
                    onSetFilter = onSetFilter,
                    onCopyFen = onCopyFen
                )
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun BoardHeroSection(
    state: ArenaUiState,
    onOpenMatchupSheet: () -> Unit
) {
    val topColor = if (state.boardFlipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = if (state.boardFlipped) PieceColor.BLACK else PieceColor.WHITE

    val topBot = if (topColor == PieceColor.WHITE) state.whiteBot else state.blackBot
    val bottomBot = if (bottomColor == PieceColor.WHITE) state.whiteBot else state.blackBot
    val topStats = if (topColor == PieceColor.WHITE) state.whiteStats else state.blackStats
    val bottomStats = if (bottomColor == PieceColor.WHITE) state.whiteStats else state.blackStats

    val activeTurn = state.displayedPosition.sideToMove
    val matWhite = state.materialBalanceWhiteCp

    // Top Bot Strip
    CompactBotProfileStrip(
        bot = topBot,
        color = topColor,
        stats = topStats,
        careerRecord = state.careerBotStats[topBot.id.name]?.let { "${it.wins}W-${it.draws}D-${it.losses}L" },
        materialAdvantageCp = if (topColor == PieceColor.WHITE) matWhite else -matWhite,
        isTurnActive = !state.outcome.isTerminal && activeTurn == topColor,
        isThinking = state.isEngineThinking && activeTurn == topColor && !state.isInReviewMode,
        onClick = onOpenMatchupSheet
    )

    // Board + Vertical Eval Bar side-by-side (Hero Centerpiece!)
    val scale = state.settings.boardSizeScale.coerceIn(0.8f, 1.0f)
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(scale)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.settings.showEvalBar) {
                AnimatedEvalBar(
                    scoreWhiteCp = state.displayedEvalWhiteCp,
                    mateInMovesWhite = state.displayedMateWhite,
                    flipped = state.boardFlipped,
                    modifier = Modifier.fillMaxHeight()
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                SpectatorChessboard(
                    position = state.displayedPosition,
                    lastMoveFrom = state.displayedMoveRecord?.move?.from,
                    lastMoveTo = state.displayedMoveRecord?.move?.to,
                    lastMoveClassification = state.displayedMoveRecord?.classification,
                    arrows = state.displayedArrows,
                    boardTheme = state.settings.boardTheme,
                    flipped = state.boardFlipped,
                    showCoordinates = state.settings.showCoordinates,
                    showTacticalArrows = state.settings.showTacticalArrows,
                    animationsEnabled = state.settings.animationsEnabled,
                    animationNonce = state.animationNonce,
                    modifier = Modifier.aspectRatio(1f)
                )
            }
        }
    }

    // Bottom Bot Strip
    CompactBotProfileStrip(
        bot = bottomBot,
        color = bottomColor,
        stats = bottomStats,
        careerRecord = state.careerBotStats[bottomBot.id.name]?.let { "${it.wins}W-${it.draws}D-${it.losses}L" },
        materialAdvantageCp = if (bottomColor == PieceColor.WHITE) matWhite else -matWhite,
        isTurnActive = !state.outcome.isTerminal && activeTurn == bottomColor,
        isThinking = state.isEngineThinking && activeTurn == bottomColor && !state.isInReviewMode,
        onClick = onOpenMatchupSheet
    )
}

@Composable
private fun CompactBotProfileStrip(
    bot: BotProfile,
    color: PieceColor,
    stats: SideMatchStats,
    careerRecord: String?,
    materialAdvantageCp: Int,
    isTurnActive: Boolean,
    isThinking: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isTurnActive) ArenaColors.ElectricGreen.copy(alpha = 0.7f) else ArenaColors.BorderHairline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ArenaColors.SurfaceDark)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag("bot_card_${color.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BotAvatarEmblem(bot = bot, size = 34.dp)

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (color == PieceColor.WHITE) Color(0xFFF8FAFC) else Color(0xFF334155))
                        .border(1.dp, ArenaColors.TextSecondary, CircleShape)
                )
                Text(
                    text = bot.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = ArenaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = bot.estimatedEloLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(bot.accentHex)
                )
                if (isThinking) {
                    Text(
                        text = "• THINKING",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.ElectricGreen
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${bot.targetDepthLabel}${careerRecord?.let { " • $it" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (stats.capturedPieces.isNotEmpty()) {
                    val capturedGlyphs = stats.capturedPieces.takeLast(8).joinToString("") { p ->
                        val t = PieceCode.typeOf(p)
                        if (t == null) "" else if (p > 0) t.unicodeWhite else t.unicodeBlack
                    }
                    Text(
                        text = capturedGlyphs,
                        fontSize = 11.sp,
                        color = ArenaColors.TextSecondary,
                        maxLines = 1
                    )
                }
                if (materialAdvantageCp >= 100) {
                    Text(
                        text = "+${materialAdvantageCp / 100}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.ElectricGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (stats.totalMoves == 0) "--%" else "${String.format("%.0f", stats.accuracyPct)}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ArenaColors.TextPrimary
            )
            Text(
                text = if (stats.totalMoves == 0) "ACPL --" else "ACPL ${String.format("%.0f", stats.acpl)}",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TextMuted
            )
        }
    }
}

@Composable
private fun CoachAndOpeningBanner(state: ArenaUiState) {
    val rec = state.displayedMoveRecord
    val badgeColor = rec?.classification?.let { Color(it.colorHex) } ?: ArenaColors.TacticalCyan

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(ArenaColors.SurfaceElevated, ArenaColors.SurfaceDark)
                )
            )
            .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("coach_commentary_banner"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (rec != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${rec.classification.symbol} ${rec.classification.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF07101A),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${rec.moveNumber}${if (rec.moverColor == PieceColor.WHITE) "." else "..."} ${rec.san}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ArenaColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "Live Coach",
                        tint = ArenaColors.ElectricGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "LIVE COACH",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.ElectricGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Eval change / telemetry chip
            val evalDisplay = MoveAnalyzer.formatEval(state.displayedEvalWhiteCp, state.displayedMateWhite)
            val cplTag = rec?.let { if (it.centipawnLoss > 0) " • -${String.format("%.1f", it.centipawnLoss / 100.0)}" else "" } ?: ""
            Text(
                text = "Eval $evalDisplay$cplTag",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TacticalCyan
            )
        }

        AnimatedContent(
            targetState = state.displayedCommentary,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "coachCommentary"
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = ArenaColors.TextPrimary
            )
        }

        // Opening Explorer ECO pill
        val opening = state.displayedOpening
        if (opening != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ArenaColors.BgDeepNavy.copy(alpha = 0.7f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("opening_explorer_chip")
            ) {
                Icon(
                    imageVector = Icons.Outlined.MenuBook,
                    contentDescription = "Opening Explorer",
                    tint = Color(0xFFD4A373),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = opening.eco,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFD4A373),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = opening.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = ArenaColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (opening.isCurrentMoveBook) {
                    Text(
                        text = "BOOK",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.ElectricGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchControlsDock(
    state: ArenaUiState,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStepOne: () -> Unit,
    onRestart: () -> Unit,
    onFlipBoard: () -> Unit,
    onRandomMatch: () -> Unit,
    onCopyPgn: () -> Unit,
    onSelectSpeed: (SpeedPreset) -> Unit
) {
    val isRunning = state.playbackStatus == MatchPlaybackStatus.RUNNING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ArenaColors.SurfaceDark)
            .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Primary playback row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { if (isRunning) onPause() else onStartOrResume() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunning) ArenaColors.WarnOrange else ArenaColors.ElectricGreen,
                    contentColor = Color(0xFF07101A)
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .height(48.dp)
                    .testTag(if (isRunning) "pause_battle_button" else "start_battle_button")
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isRunning) "Pause Battle" else "Start Battle",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = when {
                        isRunning -> "PAUSE"
                        state.outcome.isTerminal -> "REMATCH"
                        state.moveRecords.isNotEmpty() -> "RESUME"
                        else -> "START BATTLE"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = onStepOne,
                enabled = !isRunning && !state.isEngineThinking && !state.outcome.isTerminal,
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier
                    .weight(0.85f)
                    .height(48.dp)
                    .testTag("step_move_button")
            ) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Step One Move", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(3.dp))
                Text("STEP", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }

            IconButton(
                onClick = onRestart,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ArenaColors.SurfaceElevated)
                    .testTag("restart_match_button")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Restart Match", tint = ArenaColors.TextPrimary)
            }
        }

        // Secondary utility row: Flip, Random, Copy PGN + 5 Speed chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpeedPreset.entries.forEach { preset ->
                val selected = state.settings.speedPreset == preset
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) ArenaColors.ElectricGreen.copy(alpha = 0.2f) else ArenaColors.BgDeepNavy)
                        .border(
                            1.dp,
                            if (selected) ArenaColors.ElectricGreen else ArenaColors.BorderHairline,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectSpeed(preset) }
                        .padding(horizontal = 9.dp)
                        .testTag("speed_chip_${preset.label}")
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) ArenaColors.ElectricGreen else ArenaColors.TextSecondary
                    )
                }
            }

            Spacer(Modifier.width(2.dp))

            MiniActionChip(
                icon = Icons.Filled.SwapVert,
                label = "Flip",
                tag = "flip_board_button",
                onClick = onFlipBoard
            )
            MiniActionChip(
                icon = Icons.Filled.Shuffle,
                label = "Random",
                tag = "random_match_button",
                onClick = onRandomMatch
            )
            MiniActionChip(
                icon = Icons.Filled.ContentCopy,
                label = "PGN",
                tag = "copy_pgn_button",
                onClick = onCopyPgn
            )
        }
    }
}

@Composable
private fun MiniActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ArenaColors.SurfaceElevated)
            .border(1.dp, ArenaColors.BorderHairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp)
            .testTag(tag)
    ) {
        Icon(icon, contentDescription = label, tint = ArenaColors.TacticalCyan, modifier = Modifier.size(14.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextPrimary)
    }
}
