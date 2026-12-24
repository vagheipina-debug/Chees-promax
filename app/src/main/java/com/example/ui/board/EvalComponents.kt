package com.example.ui.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.ai.BotId
import com.example.chess.ai.BotProfile
import com.example.chess.ai.MoveAnalyzer
import com.example.chess.ai.MoveClassification
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel
import com.example.ui.visualizer.ComicColors
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Smoothly animated vertical evaluation bar reflecting real engine evaluation.
 */
@Composable
fun AnimatedEvalBar(
    scoreWhiteCp: Int,
    mateInMovesWhite: Int?,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val targetWhiteShare = when {
        mateInMovesWhite != null -> if (mateInMovesWhite >= 0) 0.98f else 0.02f
        else -> {
            // Smooth logistic sigmoid centered at 0cp
            val sigmoid = 1.0 / (1.0 + exp(-scoreWhiteCp / 260.0))
            sigmoid.toFloat().coerceIn(0.04f, 0.96f)
        }
    }
    val whiteShare by animateFloatAsState(
        targetValue = targetWhiteShare,
        animationSpec = tween(durationMillis = 360),
        label = "evalBarFill"
    )
    val evalText = MoveAnalyzer.formatEval(scoreWhiteCp, mateInMovesWhite)
    val whiteWinning = (mateInMovesWhite != null && mateInMovesWhite >= 0) ||
        (mateInMovesWhite == null && scoreWhiteCp >= 0)

    val topFillColor = if (flipped) ComicColors.SquareLight else ComicColors.BlackPieceShade
    val bottomFillColor = if (flipped) ComicColors.BlackPieceShade else ComicColors.SquareLight
    val topWeight = if (flipped) whiteShare else (1f - whiteShare)

    Box(
        modifier = modifier
            .width(26.dp)
            .comicPanel(
                background = bottomFillColor,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 8.dp,
                borderWidth = 2.dp,
                shadowOffset = 2.5.dp
            )
            .testTag("live_eval_bar")
            .semantics { contentDescription = "Live evaluation bar: $evalText" }
    ) {
        // Top half segment
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(topWeight)
                .background(topFillColor)
                .align(Alignment.TopCenter)
        )

        // Neutral center tick
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(ArenaColors.ElectricGreen)
                .align(Alignment.Center)
        )

        // Evaluation text positioned on the winning side
        val labelAtTop = (whiteWinning && flipped) || (!whiteWinning && !flipped)
        val labelColor = if (whiteWinning) ArenaColors.TextOnAccent else ArenaColors.TextPrimary
        Text(
            text = evalText,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.5.sp,
            color = labelColor,
            maxLines = 1,
            modifier = Modifier
                .align(if (labelAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(vertical = 4.dp)
        )
    }
}

data class EvalGraphPoint(
    val ply: Int,
    val scoreWhiteCp: Int,
    val classification: MoveClassification?,
    val isCheckmate: Boolean
)

/**
 * Interactive evaluation curve highlighting Brilliants, Mistakes, Blunders, and Checkmate.
 * Tapping any X position jumps Review Mode to that ply.
 */
@Composable
fun InteractiveEvalGraph(
    points: List<EvalGraphPoint>,
    activePly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 12.dp,
                borderWidth = 2.5.dp,
                shadowOffset = 3.dp
            )
            .padding(10.dp)
            .testTag("evaluation_graph")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EVALUATION GRAPH",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TextSecondary
            )
            Text(
                text = "Tap curve to jump ply",
                style = MaterialTheme.typography.labelSmall,
                color = ArenaColors.TacticalCyan
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ArenaColors.BgDeepNavy)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        if (points.size >= 2 && size.width > 0) {
                            val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                            val idx = (ratio * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            onSelectPly(points[idx].ply)
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Zero equality centerline
                drawLine(
                    color = ArenaColors.BorderHairline,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.5f
                )

                if (points.size < 2) return@Canvas

                fun evalToY(cp: Int): Float {
                    val clamped = cp.coerceIn(-800, 800)
                    val norm = clamped / 800f // -1..+1
                    return midY - norm * (h * 0.44f)
                }

                val stepX = w / (points.size - 1).toFloat()
                val linePath = Path()
                val fillPath = Path()

                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = evalToY(pt.scoreWhiteCp)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, midY)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo((points.size - 1) * stepX, midY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ArenaColors.TacticalCyan.copy(alpha = 0.32f),
                            Color.Transparent,
                            ArenaColors.DangerRed.copy(alpha = 0.28f)
                        )
                    )
                )

                drawPath(
                    path = linePath,
                    color = ArenaColors.TacticalCyan,
                    style = Stroke(width = 3.0f, cap = StrokeCap.Round)
                )

                // Key event dots (Brilliant, Mistake, Blunder, Checkmate)
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = evalToY(pt.scoreWhiteCp)
                    val dotColor = when {
                        pt.isCheckmate -> ArenaColors.ElectricGreen
                        pt.classification == MoveClassification.BRILLIANT -> Color(MoveClassification.BRILLIANT.colorHex)
                        pt.classification == MoveClassification.BLUNDER -> Color(MoveClassification.BLUNDER.colorHex)
                        pt.classification == MoveClassification.MISTAKE -> Color(MoveClassification.MISTAKE.colorHex)
                        else -> null
                    }
                    if (dotColor != null) {
                        drawCircle(color = ArenaColors.BgDeepNavy, radius = 5.5f, center = Offset(x, y))
                        drawCircle(color = dotColor, radius = 4.0f, center = Offset(x, y))
                    }
                    if (pt.ply == activePly) {
                        drawLine(
                            color = ArenaColors.TacticalCyan.copy(alpha = 0.85f),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 2f
                        )
                        drawCircle(color = ArenaColors.TacticalCyan, radius = 5f, center = Offset(x, y))
                    }
                }
            }
        }
    }
}

/**
 * Custom geometric avatar emblem unique to each of the 5 AI bot personalities.
 */
@Composable
fun BotAvatarEmblem(
    bot: BotProfile,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val accent = Color(bot.accentHex)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.22f))
            .border(2.dp, ArenaColors.InkOutline, CircleShape)
            .border(3.5.dp, accent.copy(alpha = 0.65f), CircleShape)
    ) {
        Canvas(modifier = Modifier.size(size * 0.62f)) {
            val w = this.size.width
            val h = this.size.height
            when (bot.id) {
                BotId.ROOKIE -> {
                    // Geometric Pawn emblem
                    drawCircle(accent, radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.28f))
                    val p = Path().apply {
                        moveTo(w * 0.24f, h * 0.86f)
                        lineTo(w * 0.76f, h * 0.86f)
                        lineTo(w * 0.62f, h * 0.48f)
                        lineTo(w * 0.38f, h * 0.48f)
                        close()
                    }
                    drawPath(p, accent)
                }
                BotId.TACTICIAN -> {
                    // Sharp Tactical Flame / Spear
                    val p = Path().apply {
                        moveTo(w * 0.52f, h * 0.08f)
                        lineTo(w * 0.86f, h * 0.52f)
                        lineTo(w * 0.56f, h * 0.52f)
                        lineTo(w * 0.72f, h * 0.92f)
                        lineTo(w * 0.16f, h * 0.46f)
                        lineTo(w * 0.46f, h * 0.46f)
                        close()
                    }
                    drawPath(p, accent)
                }
                BotId.FORTRESS -> {
                    // Shield / Rook Battlement
                    val p = Path().apply {
                        moveTo(w * 0.16f, h * 0.18f)
                        lineTo(w * 0.84f, h * 0.18f)
                        lineTo(w * 0.84f, h * 0.56f)
                        lineTo(w * 0.50f, h * 0.90f)
                        lineTo(w * 0.16f, h * 0.56f)
                        close()
                    }
                    drawPath(p, accent, style = Stroke(width = w * 0.11f))
                    drawRect(accent, topLeft = Offset(w * 0.36f, h * 0.36f), size = androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.26f))
                }
                BotId.SPEED_DEMON -> {
                    // Twin Velocity Chevrons
                    val p = Path().apply {
                        moveTo(w * 0.14f, h * 0.22f)
                        lineTo(w * 0.52f, h * 0.50f)
                        lineTo(w * 0.14f, h * 0.78f)
                        moveTo(w * 0.48f, h * 0.22f)
                        lineTo(w * 0.86f, h * 0.50f)
                        lineTo(w * 0.48f, h * 0.78f)
                    }
                    drawPath(p, accent, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round))
                }
                BotId.GRANDMASTER -> {
                    // Radiant Crown
                    val p = Path().apply {
                        moveTo(w * 0.12f, h * 0.78f)
                        lineTo(w * 0.88f, h * 0.78f)
                        lineTo(w * 0.92f, h * 0.30f)
                        lineTo(w * 0.68f, h * 0.52f)
                        lineTo(w * 0.50f, h * 0.16f)
                        lineTo(w * 0.32f, h * 0.52f)
                        lineTo(w * 0.08f, h * 0.30f)
                        close()
                    }
                    drawPath(p, accent)
                }
                BotId.THE_DIPANSHU -> {
                    // Apex Crowned Diamond Star (3000+ Elo boss emblem)
                    val outer = Path().apply {
                        moveTo(w * 0.50f, h * 0.04f)
                        lineTo(w * 0.64f, h * 0.36f)
                        lineTo(w * 0.96f, h * 0.50f)
                        lineTo(w * 0.64f, h * 0.64f)
                        lineTo(w * 0.50f, h * 0.96f)
                        lineTo(w * 0.36f, h * 0.64f)
                        lineTo(w * 0.04f, h * 0.50f)
                        lineTo(w * 0.36f, h * 0.36f)
                        close()
                    }
                    drawPath(outer, accent)
                    drawPath(outer, ArenaColors.InkOutline, style = Stroke(width = w * 0.07f))
                    drawCircle(ArenaColors.InkOutline, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.5f))
                }
            }
        }
    }
}
