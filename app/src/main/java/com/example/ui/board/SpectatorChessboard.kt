package com.example.ui.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.ai.MoveClassification
import com.example.chess.data.BoardTheme
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Strictly spectator-only chessboard: no touch drag/drop or tap-to-move handlers exist.
 */
@Composable
fun SpectatorChessboard(
    position: ChessPosition,
    lastMoveFrom: Int?,
    lastMoveTo: Int?,
    lastMoveClassification: MoveClassification?,
    arrows: List<BoardArrow>,
    boardTheme: BoardTheme,
    flipped: Boolean,
    showCoordinates: Boolean,
    showTacticalArrows: Boolean,
    animationsEnabled: Boolean,
    animationNonce: Int,
    modifier: Modifier = Modifier
) {
    val slideProgress = remember { Animatable(1f) }
    LaunchedEffect(animationNonce, animationsEnabled) {
        if (animationsEnabled && lastMoveFrom != null && lastMoveTo != null) {
            slideProgress.snapTo(0f)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
            )
        } else {
            slideProgress.snapTo(1f)
        }
    }

    val whiteInCheck = remember(position) { ChessRules.isInCheck(position, PieceColor.WHITE) }
    val blackInCheck = remember(position) { ChessRules.isInCheck(position, PieceColor.BLACK) }
    val checkedKingSq = when {
        whiteInCheck -> position.whiteKingSq
        blackInCheck -> position.blackKingSq
        else -> -1
    }

    val lightSqColor = Color(boardTheme.lightSquareHex)
    val darkSqColor = Color(boardTheme.darkSquareHex)
    val fromColor = Color(boardTheme.lastMoveFromHex)
    val toColor = Color(boardTheme.lastMoveToHex)
    val borderColor = Color(boardTheme.borderHex).copy(alpha = 0.45f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(10.dp))
            .testTag("spectator_chessboard")
            .semantics { contentDescription = "Spectator-only chessboard display" }
    ) {
        val boardPx = with(LocalDensity.current) { maxWidth.toPx() }
        val cellPx = boardPx / 8f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = size.width / 8f

            // 1. Squares & Highlights
            for (displayRow in 0 until 8) {
                for (displayCol in 0 until 8) {
                    val rank = if (flipped) displayRow else 7 - displayRow
                    val file = if (flipped) 7 - displayCol else displayCol
                    val sq = (rank shl 3) or file
                    val isLight = ((rank + file) and 1) == 1

                    val topLeft = Offset(displayCol * cell, displayRow * cell)
                    drawRect(
                        color = if (isLight) lightSqColor else darkSqColor,
                        topLeft = topLeft,
                        size = Size(cell, cell)
                    )

                    if (sq == lastMoveFrom) {
                        drawRect(color = fromColor, topLeft = topLeft, size = Size(cell, cell))
                    } else if (sq == lastMoveTo) {
                        drawRect(color = toColor, topLeft = topLeft, size = Size(cell, cell))
                    }

                    if (sq == checkedKingSq) {
                        val center = Offset(topLeft.x + cell / 2f, topLeft.y + cell / 2f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xEEEF4444), Color(0x88DC2626), Color.Transparent),
                                center = center,
                                radius = cell * 0.72f
                            ),
                            topLeft = topLeft,
                            size = Size(cell, cell)
                        )
                    }
                }
            }

            // 2. Pieces (with smooth sliding transition for the last moved piece)
            val animT = slideProgress.value
            val animatingToSq = if (animT < 1f && lastMoveFrom != null && lastMoveTo != null) lastMoveTo else -1

            for (sq in 0 until 64) {
                val piece = position.board[sq]
                if (piece == PieceCode.EMPTY || sq == animatingToSq) continue
                val topLeft = squareTopLeft(sq, flipped, cell)
                drawChessPiece(piece, topLeft, cell)
            }

            if (animatingToSq != -1 && lastMoveFrom != null && lastMoveTo != null) {
                val piece = position.board[lastMoveTo]
                if (piece != PieceCode.EMPTY) {
                    val startOffset = squareTopLeft(lastMoveFrom, flipped, cell)
                    val endOffset = squareTopLeft(lastMoveTo, flipped, cell)
                    val cur = Offset(
                        x = startOffset.x + (endOffset.x - startOffset.x) * animT,
                        y = startOffset.y + (endOffset.y - startOffset.y) * animT
                    )
                    drawChessPiece(piece, cur, cell)
                }
            }

            // 3. Optional Tactical Board Arrows
            if (showTacticalArrows && arrows.isNotEmpty()) {
                for (arrow in arrows) {
                    drawTacticalArrow(arrow, flipped, cell)
                }
            }
        }

        // 4. Optional Board Coordinates
        if (showCoordinates) {
            val files = if (flipped) listOf("h", "g", "f", "e", "d", "c", "b", "a")
            else listOf("a", "b", "c", "d", "e", "f", "g", "h")
            val ranks = if (flipped) listOf("1", "2", "3", "4", "5", "6", "7", "8")
            else listOf("8", "7", "6", "5", "4", "3", "2", "1")

            for (i in 0 until 8) {
                val rankColor = if ((i and 1) == 0) darkSqColor else lightSqColor
                Text(
                    text = ranks[i],
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = rankColor.copy(alpha = 0.85f),
                    modifier = Modifier.offset {
                        IntOffset(x = 4, y = (i * cellPx + 2).roundToInt())
                    }
                )
                val fileColor = if (((7 + i) and 1) == 0) darkSqColor else lightSqColor
                Text(
                    text = files[i],
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = fileColor.copy(alpha = 0.85f),
                    modifier = Modifier.offset {
                        IntOffset(
                            x = ((i + 1) * cellPx - 14).roundToInt(),
                            y = (8 * cellPx - 16).roundToInt()
                        )
                    }
                )
            }
        }

        // 5. Move Classification Badge on Destination Square
        if (lastMoveTo != null && lastMoveClassification != null) {
            val destTopLeft = squareTopLeft(lastMoveTo, flipped, cellPx)
            val badgeSizeDp = (maxWidth / 8f * 0.42f).coerceIn(16.dp, 26.dp)
            val badgePx = with(LocalDensity.current) { badgeSizeDp.toPx() }
            val badgeBg = Color(lastMoveClassification.colorHex)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (destTopLeft.x + cellPx - badgePx * 0.82f).roundToInt()
                                .coerceIn(2, (boardPx - badgePx - 2).roundToInt()),
                            y = (destTopLeft.y - badgePx * 0.14f).roundToInt()
                                .coerceIn(2, (boardPx - badgePx - 2).roundToInt())
                        )
                    }
                    .size(badgeSizeDp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(badgeBg)
                    .border(1.5.dp, ArenaColors.BgDeepNavy, CircleShape)
                    .testTag("board_classification_badge")
            ) {
                Text(
                    text = lastMoveClassification.symbol,
                    color = Color(0xFF07101A),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    maxLines = 1
                )
            }
        }
    }
}

private fun squareTopLeft(sq: Int, flipped: Boolean, cell: Float): Offset {
    val rank = sq ushr 3
    val file = sq and 7
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank
    return Offset(col * cell, row * cell)
}

private fun DrawScope.drawTacticalArrow(arrow: BoardArrow, flipped: Boolean, cell: Float) {
    val startTl = squareTopLeft(arrow.from, flipped, cell)
    val endTl = squareTopLeft(arrow.to, flipped, cell)
    val start = Offset(startTl.x + cell * 0.5f, startTl.y + cell * 0.5f)
    val end = Offset(endTl.x + cell * 0.5f, endTl.y + cell * 0.5f)

    val dx = end.x - start.x
    val dy = end.y - start.y
    val angle = atan2(dy, dx)
    val headLen = cell * 0.34f
    val headHalfWidth = cell * 0.21f
    val shaftWidth = cell * 0.13f

    val arrowColor = when (arrow.type) {
        ArrowType.BEST -> ArenaColors.ArrowBestGreen
        ArrowType.TACTICAL -> ArenaColors.ArrowTacticalYellow
        ArrowType.THREAT -> ArenaColors.ArrowThreatRed
        ArrowType.ALTERNATIVE -> ArenaColors.ArrowAltBlue
    }

    val shaftEnd = Offset(
        x = end.x - cos(angle) * (headLen * 0.85f),
        y = end.y - sin(angle) * (headLen * 0.85f)
    )
    val shaftStart = Offset(
        x = start.x + cos(angle) * (cell * 0.16f),
        y = start.y + sin(angle) * (cell * 0.16f)
    )

    drawLine(
        color = arrowColor,
        start = shaftStart,
        end = shaftEnd,
        strokeWidth = shaftWidth,
        cap = StrokeCap.Round
    )

    val tip = end
    val leftWing = Offset(
        x = end.x - cos(angle) * headLen - sin(angle) * headHalfWidth,
        y = end.y - sin(angle) * headLen + cos(angle) * headHalfWidth
    )
    val rightWing = Offset(
        x = end.x - cos(angle) * headLen + sin(angle) * headHalfWidth,
        y = end.y - sin(angle) * headLen - cos(angle) * headHalfWidth
    )
    val headPath = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(headPath, arrowColor)
}
