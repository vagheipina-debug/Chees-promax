package com.example.ui.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow
import com.example.chess.ai.MoveClassification
import com.example.chess.data.BoardTheme
import com.example.chess.engine.ChessMove
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.ChessRules
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceColor
import com.example.chess.engine.PieceType
import com.example.ui.theme.ArenaColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.comicPanel
import com.example.ui.visualizer.ComicColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared Chessboard renderer used across all three game modes.
 * When [interactive] is false (Bot vs Bot), ZERO tap or drag gesture handlers are attached.
 * When [interactive] is true (Human vs Bot / Friends Multiplayer), supports both
 * tap-to-move and smooth drag-and-drop with legal destination highlights.
 */
@Composable
fun SharedChessboard(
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
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    allowedMoveColor: PieceColor? = null,
    selectedSquare: Int? = null,
    legalTargetsForSelected: Set<Int> = emptySet(),
    showLegalMoveDots: Boolean = true,
    onSquareTapped: ((Int) -> Unit)? = null,
    onDragMoveAttempt: ((from: Int, to: Int) -> Unit)? = null
) {
    val slideProgress = remember { Animatable(1f) }
    LaunchedEffect(animationNonce, animationsEnabled) {
        if (animationsEnabled && lastMoveFrom != null && lastMoveTo != null) {
            slideProgress.snapTo(0f)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
            )
        } else {
            slideProgress.snapTo(1f)
        }
    }

    var draggingFromSq by remember(position, interactive) { mutableStateOf<Int?>(null) }
    var dragFingerOffset by remember(position, interactive) { mutableStateOf(Offset.Zero) }
    var dragHoverSq by remember(position, interactive) { mutableStateOf<Int?>(null) }

    val legalTargetsForDrag = remember(draggingFromSq, position, interactive, allowedMoveColor) {
        val from = draggingFromSq
        if (!interactive || from == null) emptySet()
        else ChessRules.generateLegalMoves(position)
            .filter { it.from == from }
            .map { it.to }
            .toSet()
    }

    val activeLegalTargets = if (draggingFromSq != null) legalTargetsForDrag else legalTargetsForSelected
    val activeSelectedSq = draggingFromSq ?: selectedSquare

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
    val borderColor = if (boardTheme == BoardTheme.COMIC_PERIWINKLE) ArenaColors.InkOutline else Color(boardTheme.borderHex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .comicPanel(
                background = ArenaColors.SurfaceDark,
                borderColor = borderColor,
                cornerRadius = 10.dp,
                borderWidth = 3.dp,
                shadowOffset = 4.dp
            )
            .testTag(if (interactive) "interactive_chessboard" else "spectator_chessboard")
            .semantics {
                contentDescription = if (interactive) "Interactive chessboard" else "Spectator-only chessboard display"
            }
    ) {
        val boardPx = with(LocalDensity.current) { maxWidth.toPx() }
        val cellPx = boardPx / 8f

        fun offsetToSquare(offset: Offset): Int? {
            val col = floor(offset.x / cellPx).toInt()
            val row = floor(offset.y / cellPx).toInt()
            if (col !in 0..7 || row !in 0..7) return null
            val rank = if (flipped) row else 7 - row
            val file = if (flipped) 7 - col else col
            return (rank shl 3) or file
        }

        val inputModifier = if (interactive) {
            Modifier
                .pointerInput(position, flipped, allowedMoveColor, onSquareTapped) {
                    detectTapGestures { tapOffset ->
                        val sq = offsetToSquare(tapOffset) ?: return@detectTapGestures
                        onSquareTapped?.invoke(sq)
                    }
                }
                .pointerInput(position, flipped, allowedMoveColor, onDragMoveAttempt) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val sq = offsetToSquare(startOffset) ?: return@detectDragGestures
                            val piece = position.board[sq]
                            val pieceColor = PieceCode.colorOf(piece)
                            if (piece != PieceCode.EMPTY &&
                                pieceColor == position.sideToMove &&
                                (allowedMoveColor == null || pieceColor == allowedMoveColor)
                            ) {
                                draggingFromSq = sq
                                dragFingerOffset = startOffset
                                dragHoverSq = sq
                            }
                        },
                        onDrag = { change, _ ->
                            if (draggingFromSq != null) {
                                change.consume()
                                dragFingerOffset = change.position
                                dragHoverSq = offsetToSquare(change.position)
                            }
                        },
                        onDragEnd = {
                            val from = draggingFromSq
                            val to = dragHoverSq
                            draggingFromSq = null
                            dragHoverSq = null
                            if (from != null && to != null && from != to) {
                                onDragMoveAttempt?.invoke(from, to)
                            }
                        },
                        onDragCancel = {
                            draggingFromSq = null
                            dragHoverSq = null
                        }
                    )
                }
        } else {
            Modifier
        }

        Canvas(modifier = Modifier.fillMaxSize().then(inputModifier)) {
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

                    if (interactive && sq == activeSelectedSq) {
                        drawRect(
                            color = ArenaColors.TacticalCyan.copy(alpha = 0.42f),
                            topLeft = topLeft,
                            size = Size(cell, cell)
                        )
                    }

                    if (interactive && sq == dragHoverSq && draggingFromSq != null && sq in activeLegalTargets) {
                        drawRect(
                            color = ArenaColors.ElectricGreen.copy(alpha = 0.35f),
                            topLeft = topLeft,
                            size = Size(cell, cell),
                            style = Stroke(width = 4f)
                        )
                    }

                    if (sq == checkedKingSq) {
                        val center = Offset(topLeft.x + cell / 2f, topLeft.y + cell / 2f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(ComicColors.CheckGlow.copy(alpha = 0.92f), ComicColors.CheckGlow.copy(alpha = 0.50f), Color.Transparent),
                                center = center,
                                radius = cell * 0.72f
                            ),
                            topLeft = topLeft,
                            size = Size(cell, cell)
                        )
                    }
                }
            }

            // 2. Legal destination indicators (interactive modes only, when enabled)
            if (interactive && showLegalMoveDots && activeLegalTargets.isNotEmpty()) {
                for (targetSq in activeLegalTargets) {
                    val tl = squareTopLeft(targetSq, flipped, cell)
                    val center = Offset(tl.x + cell * 0.5f, tl.y + cell * 0.5f)
                    val isCaptureTarget = position.board[targetSq] != PieceCode.EMPTY ||
                        (targetSq == position.enPassantSquare &&
                            activeSelectedSq != null &&
                            kotlin.math.abs(position.board[activeSelectedSq]) == 1)
                    if (isCaptureTarget) {
                        drawCircle(
                            color = ArenaColors.ElectricGreen.copy(alpha = 0.72f),
                            radius = cell * 0.44f,
                            center = center,
                            style = Stroke(width = cell * 0.085f)
                        )
                    } else {
                        drawCircle(
                            color = ArenaColors.ElectricGreen.copy(alpha = 0.62f),
                            radius = cell * 0.16f,
                            center = center
                        )
                    }
                }
            }

            // 3. Pieces (with sliding transition or active drag floating piece)
            val animT = slideProgress.value
            val animatingToSq = if (animT < 1f && lastMoveFrom != null && lastMoveTo != null) lastMoveTo else -1

            for (sq in 0 until 64) {
                val piece = position.board[sq]
                if (piece == PieceCode.EMPTY || sq == animatingToSq || sq == draggingFromSq) continue
                val topLeft = squareTopLeft(sq, flipped, cell)
                drawChessPiece(piece, topLeft, cell)
            }

            if (animatingToSq != -1 && lastMoveFrom != null && lastMoveTo != null && draggingFromSq == null) {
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

            // 4. Optional Tactical / Hint Arrows
            if (showTacticalArrows && arrows.isNotEmpty()) {
                for (arrow in arrows) {
                    drawTacticalArrow(arrow, flipped, cell)
                }
            }

            // 5. Floating dragged piece drawn on top of everything
            val dragFrom = draggingFromSq
            if (interactive && dragFrom != null) {
                val draggedPiece = position.board[dragFrom]
                if (draggedPiece != PieceCode.EMPTY) {
                    val liftedSize = cell * 1.16f
                    val liftedTopLeft = Offset(
                        x = dragFingerOffset.x - liftedSize * 0.5f,
                        y = dragFingerOffset.y - liftedSize * 0.62f
                    )
                    drawChessPiece(draggedPiece, liftedTopLeft, liftedSize)
                }
            }
        }

        // 6. Optional Board Coordinates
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

        // 7. Move Classification Badge on Destination Square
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
                    .border(2.dp, ArenaColors.InkOutline, CircleShape)
                    .testTag("board_classification_badge")
            ) {
                Text(
                    text = lastMoveClassification.symbol,
                    color = ArenaColors.TextOnAccent,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Strictly spectator-only wrapper for Bot vs Bot mode (cannot accept human touch input).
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
    SharedChessboard(
        position = position,
        lastMoveFrom = lastMoveFrom,
        lastMoveTo = lastMoveTo,
        lastMoveClassification = lastMoveClassification,
        arrows = arrows,
        boardTheme = boardTheme,
        flipped = flipped,
        showCoordinates = showCoordinates,
        showTacticalArrows = showTacticalArrows,
        animationsEnabled = animationsEnabled,
        animationNonce = animationNonce,
        modifier = modifier,
        interactive = false
    )
}

@Composable
fun PromotionPickerDialog(
    color: PieceColor,
    onSelectPiece: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .comicPanel(
                    background = ArenaColors.SurfaceDark,
                    borderColor = ArenaColors.InkOutline,
                    cornerRadius = 16.dp,
                    borderWidth = 3.dp,
                    shadowOffset = 5.dp
                )
                .padding(16.dp)
                .testTag("promotion_picker_dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "PROMOTE PAWN",
                style = MaterialTheme.typography.titleMedium,
                color = ArenaColors.ElectricGreen
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                options.forEach { type ->
                    val pieceCode = PieceCode.of(color, type)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .comicPanel(
                                background = ArenaColors.SurfaceElevated,
                                borderColor = ArenaColors.InkOutline,
                                cornerRadius = 12.dp,
                                borderWidth = 2.dp,
                                shadowOffset = 2.5.dp
                            )
                            .clickable { onSelectPiece(type) }
                            .padding(10.dp)
                            .testTag("promote_${type.name.lowercase()}")
                    ) {
                        Canvas(modifier = Modifier.size(46.dp)) {
                            drawChessPiece(pieceCode, Offset.Zero, size.width)
                        }
                        Text(
                            text = type.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = ArenaColors.TextPrimary
                        )
                    }
                }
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

    // Bold dark-ink comic arrow outline
    drawLine(
        color = ArenaColors.InkOutline.copy(alpha = 0.85f),
        start = shaftStart,
        end = shaftEnd,
        strokeWidth = shaftWidth * 1.42f,
        cap = StrokeCap.Round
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
    drawPath(headPath, ArenaColors.InkOutline.copy(alpha = 0.85f), style = Stroke(width = 5f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(headPath, arrowColor)
}
