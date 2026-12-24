package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.ui.board.drawChessPiece
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.comicPanel
import com.example.ui.visualizer.ComicColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interactive dark-emerald analysis chessboard with:
 * - Smoothly animated directional candidate arrows (best move prominent green/gold, alternatives blue/amber/red)
 * - Highlighted source and destination squares
 * - Optional uncertain-square warning rings for computer vision manual review
 * - Practice Mode selection & legal move dots
 */
@Composable
fun ScreenAnalyzerBoard(
    position: ChessPosition,
    arrows: List<BoardArrow>,
    arrowAnimNonce: Int,
    flipped: Boolean,
    uncertainSquares: Set<Int>,
    selectedSquare: Int?,
    legalTargets: Set<Int>,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val arrowProgress = remember { Animatable(1f) }

    LaunchedEffect(arrowAnimNonce, arrows) {
        if (arrows.isEmpty()) {
            arrowProgress.snapTo(0f)
            return@LaunchedEffect
        }
        arrowProgress.snapTo(0f)
        arrowProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 480, easing = LinearEasing)
        )
    }

    val pulseTransition = rememberInfiniteTransition(label = "analyzer_best_pulse")
    val bestPulse by pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )

    val inCheckSq = if (ChessRules.isInCheck(position)) {
        if (position.sideToMove == PieceColor.WHITE) position.whiteKingSq else position.blackKingSq
    } else {
        null
    }

    val bestArrow = arrows.firstOrNull { it.type == ArrowType.BEST } ?: arrows.firstOrNull()
    val lightSq = ComicColors.SquareLight
    val darkSq = ComicColors.SquareDark

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = ArenaColors.InkOutline,
                cornerRadius = 12.dp,
                borderWidth = 3.dp,
                shadowOffset = 4.dp
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(flipped) {
                    detectTapGestures { offset ->
                        val sqSize = size.width / 8f
                        val col = (offset.x / sqSize).toInt().coerceIn(0, 7)
                        val row = (offset.y / sqSize).toInt().coerceIn(0, 7)
                        val rank = if (flipped) row else 7 - row
                        val file = if (flipped) 7 - col else col
                        onSquareTap((rank shl 3) or file)
                    }
                }
        ) {
            val sqSize = size.width / 8f

            // 1. Draw 8x8 board squares & highlights
            for (row in 0 until 8) {
                for (col in 0 until 8) {
                    val rank = if (flipped) row else 7 - row
                    val file = if (flipped) 7 - col else col
                    val sqIdx = (rank shl 3) or file
                    val isLight = (rank + file) % 2 == 1
                    val topLeft = Offset(col * sqSize, row * sqSize)

                    drawRect(
                        color = if (isLight) lightSq else darkSq,
                        topLeft = topLeft,
                        size = Size(sqSize, sqSize)
                    )

                    // Best move source & destination square highlights
                    if (bestArrow != null && (sqIdx == bestArrow.from || sqIdx == bestArrow.to)) {
                        val hColor = if (sqIdx == bestArrow.from) {
                            ArenaColors.GoldAccent.copy(alpha = 0.34f)
                        } else {
                            ArenaColors.ElectricGreen.copy(alpha = 0.42f * bestPulse)
                        }
                        drawRect(hColor, topLeft, Size(sqSize, sqSize))
                    }

                    // Selected square highlight (Practice mode)
                    if (sqIdx == selectedSquare) {
                        drawRect(ArenaColors.GoldAccent.copy(alpha = 0.48f), topLeft, Size(sqSize, sqSize))
                    }

                    // Check glow
                    if (sqIdx == inCheckSq) {
                        val c = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(ComicColors.CheckGlow.copy(alpha = 0.94f), ComicColors.CheckGlow.copy(alpha = 0.42f), Color.Transparent),
                                center = c,
                                radius = sqSize * 0.72f
                            ),
                            center = c,
                            radius = sqSize * 0.72f
                        )
                    }

                    // Uncertain CV detection dashed ring
                    if (sqIdx in uncertainSquares) {
                        drawRect(
                            color = ArenaColors.GoldAccent,
                            topLeft = Offset(topLeft.x + 3f, topLeft.y + 3f),
                            size = Size(sqSize - 6f, sqSize - 6f),
                            style = Stroke(
                                width = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            )
                        )
                    }

                    // Coordinates
                    if (col == 0) {
                        val m = textMeasurer.measure(
                            (rank + 1).toString(),
                            TextStyle(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) darkSq else lightSq
                            )
                        )
                        drawText(m, topLeft = Offset(topLeft.x + 3f, topLeft.y + 2f))
                    }
                    if (row == 7) {
                        val m = textMeasurer.measure(
                            ('a' + file).toString(),
                            TextStyle(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLight) darkSq else lightSq
                            )
                        )
                        drawText(
                            m,
                            topLeft = Offset(
                                topLeft.x + sqSize - m.size.width - 3f,
                                topLeft.y + sqSize - m.size.height - 2f
                            )
                        )
                    }
                }
            }

            // 2. Draw pieces
            for (rank in 0 until 8) {
                for (file in 0 until 8) {
                    val sqIdx = (rank shl 3) or file
                    val piece = position.board[sqIdx]
                    if (piece == PieceCode.EMPTY) continue
                    val row = if (flipped) rank else 7 - rank
                    val col = if (flipped) 7 - file else file
                    drawChessPiece(
                        pieceCode = piece,
                        topLeft = Offset(col * sqSize, row * sqSize),
                        cellSize = sqSize
                    )
                }
            }

            // 3. Draw legal move dots (Practice Mode)
            for (targetSq in legalTargets) {
                val r = targetSq ushr 3
                val f = targetSq and 7
                val row = if (flipped) r else 7 - r
                val col = if (flipped) 7 - f else f
                val center = Offset((col + 0.5f) * sqSize, (row + 0.5f) * sqSize)
                val occupied = position.board[targetSq] != PieceCode.EMPTY
                if (occupied) {
                    drawCircle(
                        color = ArenaColors.GoldAccent.copy(alpha = 0.85f),
                        radius = sqSize * 0.44f,
                        center = center,
                        style = Stroke(width = 4f)
                    )
                } else {
                    drawCircle(
                        color = ArenaColors.ElectricGreen.copy(alpha = 0.85f),
                        radius = sqSize * 0.16f,
                        center = center
                    )
                }
            }

            // 4. Draw smoothly animated candidate arrows (draw alternatives first, best move prominent on top)
            val ordered = arrows.sortedBy { if (it.type == ArrowType.BEST) 1 else 0 }
            for (arrow in ordered) {
                drawAnimatedAnalysisArrow(
                    arrow = arrow,
                    flipped = flipped,
                    sqSize = sqSize,
                    progress = arrowProgress.value,
                    pulse = bestPulse
                )
            }
        }
    }
}

private fun DrawScope.drawAnimatedAnalysisArrow(
    arrow: BoardArrow,
    flipped: Boolean,
    sqSize: Float,
    progress: Float,
    pulse: Float
) {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.02f) return

    fun centerOf(sq: Int): Offset {
        val r = sq ushr 3
        val f = sq and 7
        val row = if (flipped) r else 7 - r
        val col = if (flipped) 7 - f else f
        return Offset((col + 0.5f) * sqSize, (row + 0.5f) * sqSize)
    }

    val from = centerOf(arrow.from)
    val to = centerOf(arrow.to)
    val dx = to.x - from.x
    val dy = to.y - from.y
    val dist = sqrt(dx * dx + dy * dy)
    if (dist < 1f) return

    val angle = atan2(dy, dx)
    val isBest = arrow.type == ArrowType.BEST
    val color = when (arrow.type) {
        ArrowType.BEST -> ArenaColors.TacticalCyan
        ArrowType.TACTICAL -> ArenaColors.ElectricGreen
        ArrowType.THREAT -> ArenaColors.DangerRed
        ArrowType.ALTERNATIVE -> ArenaColors.TacticalBlue
    }
    val alpha = if (isBest) 0.94f * pulse else 0.72f
    val shaftW = if (isBest) sqSize * 0.155f else sqSize * 0.105f
    val headLen = if (isBest) sqSize * 0.36f else sqSize * 0.27f
    val headHalfW = if (isBest) sqSize * 0.22f else sqSize * 0.16f

    val sx = from.x + cos(angle) * (sqSize * 0.16f)
    val sy = from.y + sin(angle) * (sqSize * 0.16f)
    val fullTip = Offset(to.x - cos(angle) * (sqSize * 0.06f), to.y - sin(angle) * (sqSize * 0.06f))
    val animatedTip = Offset(sx + (fullTip.x - sx) * p, sy + (fullTip.y - sy) * p)
    val shaftEnd = Offset(
        animatedTip.x - cos(angle) * (headLen * 0.65f * p),
        animatedTip.y - sin(angle) * (headLen * 0.65f * p)
    )

    if (isBest) {
        drawLine(
            color = ArenaColors.ElectricGreen.copy(alpha = 0.30f * pulse),
            start = Offset(sx, sy),
            end = shaftEnd,
            strokeWidth = shaftW * 2.0f,
            cap = StrokeCap.Round
        )
    }

    drawLine(
        color = ArenaColors.InkOutline.copy(alpha = 0.90f),
        start = Offset(sx, sy),
        end = shaftEnd,
        strokeWidth = shaftW * 1.38f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color.copy(alpha = alpha),
        start = Offset(sx, sy),
        end = shaftEnd,
        strokeWidth = shaftW,
        cap = StrokeCap.Round
    )

    val perpX = -sin(angle)
    val perpY = cos(angle)
    val base = Offset(
        animatedTip.x - cos(angle) * (headLen * p),
        animatedTip.y - sin(angle) * (headLen * p)
    )
    val head = Path().apply {
        moveTo(animatedTip.x, animatedTip.y)
        lineTo(base.x + perpX * headHalfW * p, base.y + perpY * headHalfW * p)
        lineTo(base.x - perpX * headHalfW * p, base.y - perpY * headHalfW * p)
        close()
    }
    drawPath(head, ArenaColors.InkOutline.copy(alpha = 0.90f), style = Stroke(width = 5f, join = StrokeJoin.Round))
    drawPath(head, color.copy(alpha = alpha))
}
