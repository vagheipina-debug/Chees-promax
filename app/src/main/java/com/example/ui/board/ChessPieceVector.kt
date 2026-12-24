package com.example.ui.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs

/**
 * Draws crisp, high-contrast Staunton vector chess pieces scaled cleanly into [topLeft]..[cellSize].
 */
fun DrawScope.drawChessPiece(
    pieceCode: Int,
    topLeft: Offset,
    cellSize: Float
) {
    if (pieceCode == 0) return
    val isWhite = pieceCode > 0
    val absType = abs(pieceCode)

    val fill = if (isWhite) Color(0xFFF2FBFF) else Color(0xFF242D4C)
    val stroke = if (isWhite) Color(0xFF0B0A1A) else Color(0xFF0B0A1A)
    val accent = if (isWhite) Color(0xFF9BE7F7) else Color(0xFF5D76A8)
    val shadow = Color(0x660B0A1A)

    val s = cellSize
    val x0 = topLeft.x
    val y0 = topLeft.y
    val strokeWidth = (s * 0.052f).coerceAtLeast(1.8f)

    fun pt(nx: Float, ny: Float) = Offset(x0 + nx * s, y0 + ny * s)

    // Soft ground contact shadow
    drawOval(
        color = shadow,
        topLeft = pt(0.18f, 0.81f),
        size = Size(s * 0.64f, s * 0.11f)
    )

    when (absType) {
        1 -> { // PAWN
            val body = Path().apply {
                moveTo(x0 + 0.24f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.76f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.72f * s, y0 + 0.74f * s)
                quadraticTo(x0 + 0.59f * s, y0 + 0.64f * s, x0 + 0.57f * s, y0 + 0.48f * s)
                lineTo(x0 + 0.43f * s, y0 + 0.48f * s)
                quadraticTo(x0 + 0.41f * s, y0 + 0.64f * s, x0 + 0.28f * s, y0 + 0.74f * s)
                close()
            }
            drawPath(body, fill, style = Fill)
            drawPath(body, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))

            // Collar
            drawRoundRect(
                color = fill,
                topLeft = pt(0.36f, 0.44f),
                size = Size(s * 0.28f, s * 0.08f),
                cornerRadius = CornerRadius(s * 0.04f, s * 0.04f)
            )
            drawRoundRect(
                color = stroke,
                topLeft = pt(0.36f, 0.44f),
                size = Size(s * 0.28f, s * 0.08f),
                cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
                style = Stroke(strokeWidth)
            )

            // Head
            drawCircle(fill, radius = s * 0.145f, center = pt(0.50f, 0.31f))
            drawCircle(stroke, radius = s * 0.145f, center = pt(0.50f, 0.31f), style = Stroke(strokeWidth))
            drawLine(accent, pt(0.32f, 0.77f), pt(0.68f, 0.77f), strokeWidth * 0.85f, cap = StrokeCap.Round)
        }

        2 -> { // KNIGHT
            val knight = Path().apply {
                moveTo(x0 + 0.22f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.78f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.74f * s, y0 + 0.74f * s)
                cubicTo(
                    x0 + 0.78f * s, y0 + 0.48f * s,
                    x0 + 0.72f * s, y0 + 0.23f * s,
                    x0 + 0.50f * s, y0 + 0.18f * s
                )
                lineTo(x0 + 0.44f * s, y0 + 0.11f * s)
                lineTo(x0 + 0.39f * s, y0 + 0.20f * s)
                cubicTo(
                    x0 + 0.27f * s, y0 + 0.26f * s,
                    x0 + 0.20f * s, y0 + 0.39f * s,
                    x0 + 0.23f * s, y0 + 0.48f * s
                )
                lineTo(x0 + 0.31f * s, y0 + 0.52f * s)
                lineTo(x0 + 0.44f * s, y0 + 0.44f * s)
                cubicTo(
                    x0 + 0.42f * s, y0 + 0.57f * s,
                    x0 + 0.30f * s, y0 + 0.65f * s,
                    x0 + 0.26f * s, y0 + 0.74f * s
                )
                close()
            }
            drawPath(knight, fill, style = Fill)
            drawPath(knight, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
            // Eye & mane accent
            drawCircle(stroke, radius = s * 0.032f, center = pt(0.39f, 0.31f))
            val mane = Path().apply {
                moveTo(x0 + 0.56f * s, y0 + 0.25f * s)
                quadraticTo(x0 + 0.68f * s, y0 + 0.45f * s, x0 + 0.64f * s, y0 + 0.69f * s)
            }
            drawPath(mane, accent, style = Stroke(strokeWidth * 0.9f, cap = StrokeCap.Round))
            drawLine(accent, pt(0.28f, 0.78f), pt(0.72f, 0.78f), strokeWidth * 0.8f, cap = StrokeCap.Round)
        }

        3 -> { // BISHOP
            val body = Path().apply {
                moveTo(x0 + 0.21f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.79f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.72f * s, y0 + 0.73f * s)
                quadraticTo(x0 + 0.63f * s, y0 + 0.64f * s, x0 + 0.62f * s, y0 + 0.50f * s)
                cubicTo(
                    x0 + 0.70f * s, y0 + 0.38f * s,
                    x0 + 0.64f * s, y0 + 0.23f * s,
                    x0 + 0.50f * s, y0 + 0.18f * s
                )
                cubicTo(
                    x0 + 0.36f * s, y0 + 0.23f * s,
                    x0 + 0.30f * s, y0 + 0.38f * s,
                    x0 + 0.38f * s, y0 + 0.50f * s
                )
                quadraticTo(x0 + 0.37f * s, y0 + 0.64f * s, x0 + 0.28f * s, y0 + 0.73f * s)
                close()
            }
            drawPath(body, fill, style = Fill)
            drawPath(body, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
            // Mitre finial
            drawCircle(fill, radius = s * 0.062f, center = pt(0.50f, 0.14f))
            drawCircle(stroke, radius = s * 0.062f, center = pt(0.50f, 0.14f), style = Stroke(strokeWidth))
            // Diagonal mitre slash & collar
            drawLine(stroke, pt(0.45f, 0.39f), pt(0.58f, 0.27f), strokeWidth, cap = StrokeCap.Round)
            drawLine(accent, pt(0.37f, 0.53f), pt(0.63f, 0.53f), strokeWidth * 0.9f, cap = StrokeCap.Round)
            drawLine(accent, pt(0.28f, 0.77f), pt(0.72f, 0.77f), strokeWidth * 0.85f, cap = StrokeCap.Round)
        }

        4 -> { // ROOK
            val rook = Path().apply {
                moveTo(x0 + 0.20f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.80f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.75f * s, y0 + 0.73f * s)
                lineTo(x0 + 0.66f * s, y0 + 0.66f * s)
                lineTo(x0 + 0.65f * s, y0 + 0.36f * s)
                lineTo(x0 + 0.74f * s, y0 + 0.30f * s)
                lineTo(x0 + 0.74f * s, y0 + 0.16f * s)
                lineTo(x0 + 0.62f * s, y0 + 0.16f * s)
                lineTo(x0 + 0.62f * s, y0 + 0.24f * s)
                lineTo(x0 + 0.56f * s, y0 + 0.24f * s)
                lineTo(x0 + 0.56f * s, y0 + 0.16f * s)
                lineTo(x0 + 0.44f * s, y0 + 0.16f * s)
                lineTo(x0 + 0.44f * s, y0 + 0.24f * s)
                lineTo(x0 + 0.38f * s, y0 + 0.24f * s)
                lineTo(x0 + 0.38f * s, y0 + 0.16f * s)
                lineTo(x0 + 0.26f * s, y0 + 0.16f * s)
                lineTo(x0 + 0.26f * s, y0 + 0.30f * s)
                lineTo(x0 + 0.35f * s, y0 + 0.36f * s)
                lineTo(x0 + 0.34f * s, y0 + 0.66f * s)
                lineTo(x0 + 0.25f * s, y0 + 0.73f * s)
                close()
            }
            drawPath(rook, fill, style = Fill)
            drawPath(rook, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
            drawLine(accent, pt(0.34f, 0.36f), pt(0.66f, 0.36f), strokeWidth * 0.85f)
            drawLine(accent, pt(0.32f, 0.68f), pt(0.68f, 0.68f), strokeWidth * 0.85f)
            drawLine(accent, pt(0.26f, 0.77f), pt(0.74f, 0.77f), strokeWidth * 0.85f)
        }

        5 -> { // QUEEN
            val crown = Path().apply {
                moveTo(x0 + 0.22f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.78f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.73f * s, y0 + 0.71f * s)
                lineTo(x0 + 0.84f * s, y0 + 0.29f * s)
                lineTo(x0 + 0.65f * s, y0 + 0.50f * s)
                lineTo(x0 + 0.67f * s, y0 + 0.22f * s)
                lineTo(x0 + 0.54f * s, y0 + 0.46f * s)
                lineTo(x0 + 0.50f * s, y0 + 0.18f * s)
                lineTo(x0 + 0.46f * s, y0 + 0.46f * s)
                lineTo(x0 + 0.33f * s, y0 + 0.22f * s)
                lineTo(x0 + 0.35f * s, y0 + 0.50f * s)
                lineTo(x0 + 0.16f * s, y0 + 0.29f * s)
                lineTo(x0 + 0.27f * s, y0 + 0.71f * s)
                close()
            }
            drawPath(crown, fill, style = Fill)
            drawPath(crown, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
            // Crown pearls
            val pearls = listOf(
                pt(0.16f, 0.26f), pt(0.33f, 0.19f), pt(0.50f, 0.15f),
                pt(0.67f, 0.19f), pt(0.84f, 0.26f)
            )
            for (p in pearls) {
                drawCircle(fill, radius = s * 0.043f, center = p)
                drawCircle(stroke, radius = s * 0.043f, center = p, style = Stroke(strokeWidth * 0.85f))
            }
            drawLine(accent, pt(0.28f, 0.72f), pt(0.72f, 0.72f), strokeWidth * 0.85f, cap = StrokeCap.Round)
            drawLine(accent, pt(0.26f, 0.78f), pt(0.74f, 0.78f), strokeWidth * 0.85f, cap = StrokeCap.Round)
        }

        6 -> { // KING
            // Cross finial
            drawLine(stroke, pt(0.50f, 0.10f), pt(0.50f, 0.28f), strokeWidth * 1.45f, cap = StrokeCap.Round)
            drawLine(stroke, pt(0.42f, 0.17f), pt(0.58f, 0.17f), strokeWidth * 1.45f, cap = StrokeCap.Round)

            val kingBody = Path().apply {
                moveTo(x0 + 0.22f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.78f * s, y0 + 0.84f * s)
                lineTo(x0 + 0.74f * s, y0 + 0.70f * s)
                cubicTo(
                    x0 + 0.86f * s, y0 + 0.52f * s,
                    x0 + 0.82f * s, y0 + 0.30f * s,
                    x0 + 0.63f * s, y0 + 0.33f * s
                )
                quadraticTo(x0 + 0.55f * s, y0 + 0.35f * s, x0 + 0.50f * s, y0 + 0.42f * s)
                quadraticTo(x0 + 0.45f * s, y0 + 0.35f * s, x0 + 0.37f * s, y0 + 0.33f * s)
                cubicTo(
                    x0 + 0.18f * s, y0 + 0.30f * s,
                    x0 + 0.14f * s, y0 + 0.52f * s,
                    x0 + 0.26f * s, y0 + 0.70f * s
                )
                close()
            }
            drawPath(kingBody, fill, style = Fill)
            drawPath(kingBody, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
            // Center vertical seam + base bands
            drawLine(accent, pt(0.50f, 0.41f), pt(0.50f, 0.69f), strokeWidth * 0.9f, cap = StrokeCap.Round)
            drawLine(accent, pt(0.28f, 0.70f), pt(0.72f, 0.70f), strokeWidth * 0.9f, cap = StrokeCap.Round)
            drawLine(accent, pt(0.26f, 0.77f), pt(0.74f, 0.77f), strokeWidth * 0.9f, cap = StrokeCap.Round)
        }
    }
}
