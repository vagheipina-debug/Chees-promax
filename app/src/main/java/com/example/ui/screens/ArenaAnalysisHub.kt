package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.MoveClassification
import com.example.chess.engine.ChessRules
import com.example.ui.board.InteractiveEvalGraph
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel
import com.example.viewmodel.ArenaAnalysisTab
import com.example.viewmodel.ArenaUiState
import com.example.viewmodel.MoveRecord
import com.example.viewmodel.SideMatchStats

@Composable
fun ArenaAnalysisHub(
    state: ArenaUiState,
    onSelectTab: (ArenaAnalysisTab) -> Unit,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReviewFirst: () -> Unit,
    onReturnLive: () -> Unit,
    onSetFilter: (MoveClassification?) -> Unit,
    onCopyFen: () -> Unit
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
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Segmented Analysis Tabs + Phase Chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ArenaAnalysisTab.entries.forEach { tab ->
                val selected = state.selectedAnalysisTab == tab
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) ArenaColors.SurfaceHighlight else ArenaColors.BgDeepNavy)
                        .border(
                            1.dp,
                            if (selected) ArenaColors.ElectricGreen.copy(alpha = 0.7f) else ArenaColors.BorderHairline,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .testTag("analysis_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) ArenaColors.ElectricGreen else ArenaColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Review Mode banner when inspecting historical moves
        if (state.isInReviewMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(ArenaColors.TacticalCyan.copy(alpha = 0.14f))
                    .border(1.dp, ArenaColors.TacticalCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "REVIEW MODE • Ply ${state.activePly}/${state.moveRecords.size} (Read-only)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArenaColors.TacticalCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "RETURN TO LIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArenaColors.ElectricGreen,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable(onClick = onReturnLive)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("return_to_live_button")
                )
            }
        }

        when (state.selectedAnalysisTab) {
            ArenaAnalysisTab.MOVES -> MovesTabContent(
                state = state,
                onJumpReviewPly = onJumpReviewPly,
                onReviewPrev = onReviewPrev,
                onReviewNext = onReviewNext,
                onReviewFirst = onReviewFirst,
                onReturnLive = onReturnLive,
                onSetFilter = onSetFilter
            )
            ArenaAnalysisTab.ANALYSIS -> MultiPvTabContent(state = state, onCopyFen = onCopyFen)
            ArenaAnalysisTab.GRAPH -> GraphTabContent(state = state, onJumpReviewPly = onJumpReviewPly)
            ArenaAnalysisTab.STATS -> LiveStatsTabContent(state = state)
        }
    }
}

@Composable
private fun MovesTabContent(
    state: ArenaUiState,
    onJumpReviewPly: (Int) -> Unit,
    onReviewPrev: () -> Unit,
    onReviewNext: () -> Unit,
    onReviewFirst: () -> Unit,
    onReturnLive: () -> Unit,
    onSetFilter: (MoveClassification?) -> Unit
) {
    // Header meta + review nav arrows
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Ply ${state.activePly}/${state.moveRecords.size}",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TextSecondary
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ArenaColors.SurfaceElevated)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = state.currentGamePhase.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ArenaColors.ElectricGreen
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onReviewFirst, modifier = Modifier.size(36.dp).testTag("review_first")) {
                Icon(Icons.Filled.FirstPage, contentDescription = "First move", tint = ArenaColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onReviewPrev, modifier = Modifier.size(36.dp).testTag("review_prev")) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous move", tint = ArenaColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onReviewNext, modifier = Modifier.size(36.dp).testTag("review_next")) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next move", tint = ArenaColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onReturnLive, modifier = Modifier.size(36.dp).testTag("review_last")) {
                Icon(Icons.Filled.LastPage, contentDescription = "Latest move", tint = ArenaColors.ElectricGreen, modifier = Modifier.size(18.dp))
            }
        }
    }

    // Classification Filter Chips
    val filterOptions = listOf(
        null to "All",
        MoveClassification.BRILLIANT to "!!",
        MoveClassification.GREAT to "!",
        MoveClassification.BEST to "★",
        MoveClassification.INACCURACY to "?!",
        MoveClassification.MISTAKE to "?",
        MoveClassification.BLUNDER to "??"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        filterOptions.forEach { (cls, label) ->
            val selected = state.classificationFilter == cls
            val accent = cls?.let { Color(it.colorHex) } ?: ArenaColors.ElectricGreen
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) accent.copy(alpha = 0.22f) else ArenaColors.BgDeepNavy)
                    .border(1.dp, if (selected) accent else ArenaColors.BorderHairline, RoundedCornerShape(6.dp))
                    .clickable { onSetFilter(cls) }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("filter_${cls?.name?.lowercase() ?: "all"}")
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) accent else ArenaColors.TextSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (state.moveRecords.isEmpty()) {
        Text(
            text = "No moves played yet. Tap Start Battle or Step to watch the bots compete.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextMuted,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        return
    }

    // Two-column White/Black SAN list
    val pairs = state.moveRecords.chunked(2)
    val filter = state.classificationFilter
    val filteredPairs = if (filter == null) pairs else pairs.filter { row -> row.any { it.classification == filter } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ArenaColors.BgDeepNavy)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (filteredPairs.isEmpty()) {
            Text(
                text = "No moves match the ${filter?.label} filter.",
                style = MaterialTheme.typography.bodySmall,
                color = ArenaColors.TextMuted,
                modifier = Modifier.padding(8.dp)
            )
        } else {
            filteredPairs.takeLast(24).forEach { pair ->
                val whiteMove = pair.getOrNull(0)
                val blackMove = pair.getOrNull(1)
                val moveNum = whiteMove?.moveNumber ?: 1

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$moveNum.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ArenaColors.TextMuted,
                        modifier = Modifier.width(26.dp)
                    )
                    if (whiteMove != null) {
                        MoveSanCell(
                            record = whiteMove,
                            isActive = state.activePly == whiteMove.ply,
                            onClick = { onJumpReviewPly(whiteMove.ply) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (blackMove != null) {
                        MoveSanCell(
                            record = blackMove,
                            isActive = state.activePly == blackMove.ply,
                            onClick = { onJumpReviewPly(blackMove.ply) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveSanCell(
    record: MoveRecord,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clsColor = Color(record.classification.colorHex)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isActive) ArenaColors.ElectricGreen.copy(alpha = 0.22f) else ArenaColors.SurfaceDark)
            .border(
                1.dp,
                if (isActive) ArenaColors.ElectricGreen else Color.Transparent,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = record.san,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            color = ArenaColors.TextPrimary,
            maxLines = 1
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(clsColor)
        ) {
            Text(
                text = record.classification.symbol,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = ArenaColors.TextOnAccent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MultiPvTabContent(state: ArenaUiState, onCopyFen: () -> Unit) {
    val telemetry = state.displayedTelemetry
    // Depth / Nodes / NPS Telemetry Bar
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ArenaColors.BgDeepNavy)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TelemetryChip("DEPTH", "${telemetry.depthReached}")
        TelemetryChip("NODES", formatCompactNumber(telemetry.nodesSearched))
        TelemetryChip("SPEED", "${formatCompactNumber(telemetry.nodesPerSecond)} n/s")
        TelemetryChip("TIME", "${telemetry.elapsedMs}ms")
    }

    // Multi-PV Top 3 Candidate Lines
    Text(
        text = "MULTI-PV TOP 3 ENGINE CANDIDATES",
        style = MaterialTheme.typography.labelSmall,
        color = ArenaColors.TextSecondary
    )
    if (state.displayedPvLines.isEmpty()) {
        Text(
            text = "Top 3 candidate lines and tactical arrows appear as soon as the first move is analyzed.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextMuted
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            state.displayedPvLines.forEach { pv ->
                val evalLabel = MoveAnalyzer.formatEval(pv.scoreWhiteCp, pv.mateInMoves)
                val deltaLabel = if (pv.rank == 1) "BEST" else String.format("%.2f", pv.deltaFromBestCp / 100.0)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(ArenaColors.BgDeepNavy)
                        .border(
                            1.dp,
                            if (pv.rank == 1) ArenaColors.ElectricGreen.copy(alpha = 0.45f) else ArenaColors.BorderHairline,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "#${pv.rank}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pv.rank == 1) ArenaColors.ElectricGreen else ArenaColors.TacticalCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = evalLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = ArenaColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(46.dp)
                    )
                    Text(
                        text = pv.pvSan.joinToString(" "),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = ArenaColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = deltaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pv.rank == 1) ArenaColors.ElectricGreen else ArenaColors.TextMuted
                    )
                }
            }
        }
    }

    // FEN Display & Copy
    val fen = ChessRules.toFen(state.displayedPosition)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(ArenaColors.BgDeepNavy)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("CURRENT FEN", style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted)
            Text(
                text = fen,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = ArenaColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onCopyFen, modifier = Modifier.size(40.dp).testTag("copy_fen_button")) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy FEN", tint = ArenaColors.TacticalCyan, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TelemetryChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextMuted, fontSize = 9.sp)
        Text(value, style = MaterialTheme.typography.labelMedium, color = ArenaColors.TextPrimary, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GraphTabContent(state: ArenaUiState, onJumpReviewPly: (Int) -> Unit) {
    if (!state.settings.showEvalGraph) {
        Text(
            text = "Evaluation graph is hidden in Settings. Enable it to inspect advantage swings.",
            style = MaterialTheme.typography.bodySmall,
            color = ArenaColors.TextMuted
        )
        return
    }
    InteractiveEvalGraph(
        points = state.evalGraphPoints,
        activePly = state.activePly,
        onSelectPly = onJumpReviewPly
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        GraphLegendDot("Brilliant", Color(MoveClassification.BRILLIANT.colorHex))
        GraphLegendDot("Mistake", Color(MoveClassification.MISTAKE.colorHex))
        GraphLegendDot("Blunder", Color(MoveClassification.BLUNDER.colorHex))
        GraphLegendDot("Mate", ArenaColors.ElectricGreen)
    }
}

@Composable
private fun GraphLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArenaColors.TextSecondary)
    }
}

@Composable
private fun LiveStatsTabContent(state: ArenaUiState) {
    val matDelta = state.materialBalanceWhiteCp / 100.0
    val matText = when {
        matDelta > 0 -> "White +${String.format("%.1f", matDelta)}"
        matDelta < 0 -> "Black +${String.format("%.1f", -matDelta)}"
        else -> "Material Equal (0.0)"
    }
    Text(
        text = "LIVE MATCH METRICS • $matText",
        style = MaterialTheme.typography.labelSmall,
        color = ArenaColors.TacticalCyan
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SideStatsCard("WHITE", state.whiteBot.shortName, state.whiteStats, Modifier.weight(1f))
        SideStatsCard("BLACK", state.blackBot.shortName, state.blackStats, Modifier.weight(1f))
    }
    Text(
        text = "Accuracy % is a custom estimate derived from Average Centipawn Loss (ACPL) against the consistent baseline analyzer.",
        style = MaterialTheme.typography.bodySmall,
        color = ArenaColors.TextMuted
    )
}

@Composable
private fun SideStatsCard(
    sideLabel: String,
    botName: String,
    stats: SideMatchStats,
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
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("$sideLabel • $botName", style = MaterialTheme.typography.labelSmall, color = ArenaColors.ElectricGreen, maxLines = 1)
        StatLine("Est. Accuracy", if (stats.totalMoves == 0) "--" else "${String.format("%.1f", stats.accuracyPct)}%", ArenaColors.TextPrimary)
        StatLine("Avg CPL (ACPL)", if (stats.totalMoves == 0) "--" else String.format("%.1f", stats.acpl), ArenaColors.TacticalCyan)
        StatLine("Moves", "${stats.totalMoves}", ArenaColors.TextSecondary)
        StatLine("Brilliant (!!)", "${stats.brilliants}", Color(MoveClassification.BRILLIANT.colorHex))
        StatLine("Great (!)", "${stats.greats}", Color(MoveClassification.GREAT.colorHex))
        StatLine("Best (★)", "${stats.bests}", Color(MoveClassification.BEST.colorHex))
        StatLine("Inaccuracy (?!)", "${stats.inaccuracies}", Color(MoveClassification.INACCURACY.colorHex))
        StatLine("Mistake (?)", "${stats.mistakes}", Color(MoveClassification.MISTAKE.colorHex))
        StatLine("Blunder (??)", "${stats.blunders}", Color(MoveClassification.BLUNDER.colorHex))
    }
}

@Composable
private fun StatLine(label: String, value: String, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ArenaColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.labelSmall, color = valueColor, fontWeight = FontWeight.Bold)
    }
}

private fun formatCompactNumber(n: Long): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fk", n / 1_000.0)
    else -> n.toString()
}
