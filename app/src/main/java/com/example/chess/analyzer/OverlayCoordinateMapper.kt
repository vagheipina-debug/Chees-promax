package com.example.chess.analyzer

import com.example.chess.ai.ArrowType
import com.example.chess.ai.BoardArrow

/**
 * Screen-space pixel geometry for drawing an arrow directly over a detected 8x8 chessboard.
 * Pure Kotlin (no Android UI imports) so coordinate mapping is 100% JVM unit-testable.
 */
data class OverlayArrowGeometry(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val fromSquare: Int,
    val toSquare: Int,
    val label: String,
    val isPrimary: Boolean,
    val boardLeft: Float,
    val boardTop: Float,
    val boardRight: Float,
    val boardBottom: Float
)

data class OverlayBoardRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

object OverlayCoordinateMapper {

    /**
     * Maps detected board bounds from analysis-frame space into actual screen pixel space.
     * Returns null when frame dimensions or bounds are invalid.
     */
    fun mapBoardBoundsToScreen(
        bounds: BoardBounds?,
        frameWidth: Int,
        frameHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): OverlayBoardRect? {
        if (bounds == null || frameWidth <= 0 || frameHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) {
            return null
        }
        val scaleX = screenWidth.toFloat() / frameWidth.toFloat()
        val scaleY = screenHeight.toFloat() / frameHeight.toFloat()
        val left = (bounds.left * scaleX + offsetX).coerceIn(0f, screenWidth.toFloat())
        val top = (bounds.top * scaleY + offsetY).coerceAtLeast(0f).coerceAtMost(screenHeight.toFloat())
        val right = ((bounds.right + 1) * scaleX + offsetX).coerceIn(left, screenWidth.toFloat())
        val bottom = ((bounds.bottom + 1) * scaleY + offsetY).coerceIn(top, screenHeight.toFloat())
        if (right - left < 32f || bottom - top < 32f) return null
        return OverlayBoardRect(left, top, right, bottom)
    }

    /**
     * Computes the exact center (x, y) in screen pixels for chess square [0..63]
     * (square = rank * 8 + file, rank 0 = White's 1st rank, file 0 = a-file).
     */
    fun squareCenterOnScreen(
        rect: OverlayBoardRect,
        square: Int,
        whiteOnBottom: Boolean
    ): Pair<Float, Float> {
        val clamped = square.coerceIn(0, 63)
        val rank = clamped ushr 3
        val file = clamped and 7
        val displayCol = if (whiteOnBottom) file else 7 - file
        val displayRow = if (whiteOnBottom) 7 - rank else rank
        val sqW = rect.width / 8f
        val sqH = rect.height / 8f
        return Pair(
            rect.left + (displayCol + 0.5f) * sqW,
            rect.top + (displayRow + 0.5f) * sqH
        )
    }

    /**
     * Maps chess engine arrows (typically BEST + optional ALTERNATIVE) into screen-space arrow geometry.
     */
    fun mapArrowsToScreen(
        arrows: List<BoardArrow>,
        bounds: BoardBounds?,
        frameWidth: Int,
        frameHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        whiteOnBottom: Boolean,
        maxArrows: Int = 2,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): List<OverlayArrowGeometry> {
        val rect = mapBoardBoundsToScreen(bounds, frameWidth, frameHeight, screenWidth, screenHeight, offsetX, offsetY)
            ?: return emptyList()
        return arrows
            .take(maxArrows.coerceIn(1, 3))
            .filter { it.from in 0..63 && it.to in 0..63 && it.from != it.to }
            .mapIndexed { idx, arrow ->
                val (sx, sy) = squareCenterOnScreen(rect, arrow.from, whiteOnBottom)
                val (ex, ey) = squareCenterOnScreen(rect, arrow.to, whiteOnBottom)
                OverlayArrowGeometry(
                    startX = sx,
                    startY = sy,
                    endX = ex,
                    endY = ey,
                    fromSquare = arrow.from,
                    toSquare = arrow.to,
                    label = arrow.label,
                    isPrimary = idx == 0 || arrow.type == ArrowType.BEST,
                    boardLeft = rect.left,
                    boardTop = rect.top,
                    boardRight = rect.right,
                    boardBottom = rect.bottom
                )
            }
    }
}
