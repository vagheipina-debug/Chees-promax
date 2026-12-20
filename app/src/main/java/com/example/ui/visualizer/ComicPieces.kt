package com.example.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import com.example.chess.engine.PieceCode
import com.example.chess.engine.PieceType

/**
 * Renders bold comic-book / arcade cel-shaded chess pieces with thick dark ink outlines,
 * icy-cyan cel highlights for White pieces, and deep slate-navy highlights for Black pieces.
 */
@Composable
fun ComicPieceIcon(
    pieceCode: Int,
    modifier: Modifier = Modifier,
    size: Dp? = null
) {
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    Canvas(modifier = sizedModifier) {
        drawComicPiece(
            pieceCode = pieceCode,
            topLeft = Offset.Zero,
            side = minOf(this.size.width, this.size.height)
        )
    }
}

fun DrawScope.drawComicPiece(
    pieceCode: Int,
    topLeft: Offset,
    side: Float
) {
    val type = PieceCode.typeOf(pieceCode) ?: return
    val isWhite = PieceCode.isWhite(pieceCode)
    val baseFill = if (isWhite) ComicColors.WhitePieceFill else ComicColors.BlackPieceFill
    val shadeFill = if (isWhite) ComicColors.WhitePieceShade else ComicColors.BlackPieceShade
    val specColor = if (isWhite) ComicColors.WhitePieceSpecular else ComicColors.BlackPieceHighlight
    val accentStroke = if (isWhite) Color(0xFF0A091B) else Color(0xFF06050F)
    val outlineW = (side * 0.055f).coerceIn(2.0f, 7.5f)
    val shadowOutline = Stroke(width = outlineW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val scaleFactor = side / 100f

    withTransform({
        translate(left = topLeft.x, top = topLeft.y)
        scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero)
    }) {
        // Subtle hard drop shadow for cel-shaded arcade pop
        val shadowOffset = 2.8f
        when (type) {
            PieceType.PAWN -> drawPawnShape(baseFill, shadeFill, specColor, accentStroke, shadowOutline, shadowOffset)
            PieceType.ROOK -> drawRookShape(baseFill, shadeFill, specColor, accentStroke, shadowOutline, shadowOffset)
            PieceType.KNIGHT -> drawKnightShape(baseFill, shadeFill, specColor, accentStroke, shadowOutline, shadowOffset)
            PieceType.BISHOP -> drawBishopShape(baseFill, shadeFill, specColor, accentStroke, shadowOutline, shadowOffset)
            PieceType.QUEEN -> drawQueenShape(baseFill, shadeFill, specColor, accentStroke, shadowOutline, shadowOffset)
            PieceType.KING -> drawKingShape(baseFill, shadeFill, specColor, accentStroke, shadowOutline, shadowOffset)
        }
    }
}

private fun DrawScope.drawBasePedestal(
    baseFill: Color,
    shadeFill: Color,
    ink: Color,
    stroke: Stroke,
    widthTop: Float = 56f,
    widthBottom: Float = 66f,
    topY: Float = 76f
) {
    val pedestal = Path().apply {
        moveTo(50f - widthTop / 2f, topY)
        lineTo(50f + widthTop / 2f, topY)
        lineTo(50f + widthBottom / 2f, 89f)
        lineTo(50f - widthBottom / 2f, 89f)
        close()
    }
    drawPath(pedestal, color = Color(0x550B0A1A))
    drawRoundRect(
        color = baseFill,
        topLeft = Offset(50f - widthBottom / 2f, 82f),
        size = Size(widthBottom, 8.5f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    // Right cel-shade band on pedestal
    drawRoundRect(
        color = shadeFill,
        topLeft = Offset(54f, 82f),
        size = Size(widthBottom / 2f - 4f, 8.5f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    drawRoundRect(
        color = ink,
        topLeft = Offset(50f - widthBottom / 2f, 82f),
        size = Size(widthBottom, 8.5f),
        cornerRadius = CornerRadius(4f, 4f),
        style = stroke
    )
}

private fun DrawScope.drawPawnShape(
    fill: Color,
    shade: Color,
    spec: Color,
    ink: Color,
    stroke: Stroke,
    off: Float
) {
    val body = Path().apply {
        moveTo(30f, 82f)
        quadraticTo(33f, 60f, 41f, 46f)
        lineTo(59f, 46f)
        quadraticTo(67f, 60f, 70f, 82f)
        close()
    }
    // Offset shadow
    withTransform({ translate(off, off) }) {
        drawPath(body, Color(0x45000000))
        drawCircle(Color(0x45000000), radius = 15.5f, center = Offset(50f, 30f))
    }
    drawPath(body, fill)
    val shadeBody = Path().apply {
        moveTo(50f, 46f)
        lineTo(59f, 46f)
        quadraticTo(67f, 60f, 70f, 82f)
        lineTo(50f, 82f)
        close()
    }
    drawPath(shadeBody, shade)
    drawPath(body, ink, style = stroke)

    // Collar ring
    drawRoundRect(fill, Offset(34f, 42f), Size(32f, 8f), CornerRadius(4f, 4f))
    drawRoundRect(shade, Offset(50f, 42f), Size(16f, 8f), CornerRadius(4f, 4f))
    drawRoundRect(ink, Offset(34f, 42f), Size(32f, 8f), CornerRadius(4f, 4f), style = stroke)

    // Head sphere
    drawCircle(fill, radius = 15.5f, center = Offset(50f, 29f))
    drawArc(
        color = shade,
        startAngle = -35f,
        sweepAngle = 165f,
        useCenter = false,
        topLeft = Offset(34.5f, 13.5f),
        size = Size(31f, 31f),
        style = Stroke(width = 7f, cap = StrokeCap.Round)
    )
    drawCircle(spec, radius = 4.2f, center = Offset(44f, 23f))
    drawCircle(ink, radius = 15.5f, center = Offset(50f, 29f), style = stroke)

    drawBasePedestal(fill, shade, ink, stroke, widthTop = 44f, widthBottom = 56f)
}

private fun DrawScope.drawRookShape(
    fill: Color,
    shade: Color,
    spec: Color,
    ink: Color,
    stroke: Stroke,
    off: Float
) {
    val rook = Path().apply {
        moveTo(22f, 18f)
        lineTo(35f, 18f)
        lineTo(35f, 28f)
        lineTo(43.5f, 28f)
        lineTo(43.5f, 18f)
        lineTo(56.5f, 18f)
        lineTo(56.5f, 28f)
        lineTo(65f, 28f)
        lineTo(65f, 18f)
        lineTo(78f, 18f)
        lineTo(78f, 37f)
        lineTo(66f, 44f)
        lineTo(70f, 82f)
        lineTo(30f, 82f)
        lineTo(34f, 44f)
        lineTo(22f, 37f)
        close()
    }
    withTransform({ translate(off, off) }) {
        drawPath(rook, Color(0x45000000))
    }
    drawPath(rook, fill)
    val shadePath = Path().apply {
        moveTo(52f, 18f)
        lineTo(56.5f, 18f)
        lineTo(56.5f, 28f)
        lineTo(65f, 28f)
        lineTo(65f, 18f)
        lineTo(78f, 18f)
        lineTo(78f, 37f)
        lineTo(66f, 44f)
        lineTo(70f, 82f)
        lineTo(52f, 82f)
        close()
    }
    drawPath(shadePath, shade)
    // Specular streak
    drawLine(spec, Offset(38f, 47f), Offset(35f, 75f), strokeWidth = 4.5f, cap = StrokeCap.Round)
    drawPath(rook, ink, style = stroke)

    // Masonry notch line
    drawLine(ink, Offset(31f, 43f), Offset(69f, 43f), strokeWidth = stroke.width * 0.85f)
    drawBasePedestal(fill, shade, ink, stroke, widthTop = 50f, widthBottom = 62f)
}

private fun DrawScope.drawKnightShape(
    fill: Color,
    shade: Color,
    spec: Color,
    ink: Color,
    stroke: Stroke,
    off: Float
) {
    val horse = Path().apply {
        moveTo(28f, 82f)
        cubicTo(30f, 62f, 46f, 52f, 42f, 44f)
        cubicTo(37f, 48f, 26f, 51f, 20f, 46f)
        cubicTo(15f, 41f, 21f, 31f, 28f, 25f)
        lineTo(35f, 14f)
        lineTo(43f, 20f)
        cubicTo(60f, 18f, 74f, 30f, 76f, 50f)
        cubicTo(77f, 64f, 74f, 74f, 72f, 82f)
        close()
    }
    withTransform({ translate(off, off) }) {
        drawPath(horse, Color(0x45000000))
    }
    drawPath(horse, fill)
    val maneShade = Path().apply {
        moveTo(52f, 19f)
        cubicTo(64f, 21f, 74f, 34f, 76f, 50f)
        cubicTo(77f, 64f, 74f, 74f, 72f, 82f)
        lineTo(54f, 82f)
        cubicTo(59f, 64f, 60f, 38f, 48f, 22f)
        close()
    }
    drawPath(maneShade, shade)
    // Specular highlight along snout & forehead
    drawLine(spec, Offset(29f, 31f), Offset(37f, 21f), strokeWidth = 4.2f, cap = StrokeCap.Round)
    drawPath(horse, ink, style = stroke)

    // Bold comic eye & nostril
    drawCircle(ink, radius = 3.2f, center = Offset(37f, 31f))
    drawCircle(if (fill == ComicColors.WhitePieceFill) ComicColors.ElectricCyan else Color.White, radius = 1.2f, center = Offset(36f, 30f))
    drawCircle(ink, radius = 2.0f, center = Offset(24.5f, 42.5f))

    drawBasePedestal(fill, shade, ink, stroke, widthTop = 48f, widthBottom = 60f)
}

private fun DrawScope.drawBishopShape(
    fill: Color,
    shade: Color,
    spec: Color,
    ink: Color,
    stroke: Stroke,
    off: Float
) {
    val mitre = Path().apply {
        moveTo(31f, 82f)
        lineTo(36f, 56f)
        cubicTo(28f, 44f, 31f, 24f, 50f, 17f)
        cubicTo(69f, 24f, 72f, 44f, 64f, 56f)
        lineTo(69f, 82f)
        close()
    }
    withTransform({ translate(off, off) }) {
        drawPath(mitre, Color(0x45000000))
        drawCircle(Color(0x45000000), radius = 6f, center = Offset(50f, 12.5f))
    }
    drawPath(mitre, fill)
    val rightShade = Path().apply {
        moveTo(50f, 17f)
        cubicTo(69f, 24f, 72f, 44f, 64f, 56f)
        lineTo(69f, 82f)
        lineTo(50f, 82f)
        close()
    }
    drawPath(rightShade, shade)
    drawLine(spec, Offset(40f, 28f), Offset(37f, 42f), strokeWidth = 4.2f, cap = StrokeCap.Round)
    drawPath(mitre, ink, style = stroke)

    // Classic diagonal mitre slit
    drawLine(ink, Offset(52f, 26f), Offset(62f, 38f), strokeWidth = stroke.width * 0.85f, cap = StrokeCap.Round)

    // Top finial orb
    drawCircle(fill, radius = 6f, center = Offset(50f, 12.5f))
    drawCircle(ink, radius = 6f, center = Offset(50f, 12.5f), style = stroke)

    // Collar band
    drawRoundRect(fill, Offset(34f, 53f), Size(32f, 7.5f), CornerRadius(3.5f, 3.5f))
    drawRoundRect(ink, Offset(34f, 53f), Size(32f, 7.5f), CornerRadius(3.5f, 3.5f), style = stroke)

    drawBasePedestal(fill, shade, ink, stroke, widthTop = 46f, widthBottom = 58f)
}

private fun DrawScope.drawQueenShape(
    fill: Color,
    shade: Color,
    spec: Color,
    ink: Color,
    stroke: Stroke,
    off: Float
) {
    val crown = Path().apply {
        moveTo(28f, 82f)
        lineTo(19f, 31f)
        lineTo(35f, 49f)
        lineTo(39f, 21f)
        lineTo(50f, 46f)
        lineTo(61f, 21f)
        lineTo(65f, 49f)
        lineTo(81f, 31f)
        lineTo(72f, 82f)
        close()
    }
    withTransform({ translate(off, off) }) {
        drawPath(crown, Color(0x45000000))
    }
    drawPath(crown, fill)
    val rightShade = Path().apply {
        moveTo(50f, 46f)
        lineTo(61f, 21f)
        lineTo(65f, 49f)
        lineTo(81f, 31f)
        lineTo(72f, 82f)
        lineTo(50f, 82f)
        close()
    }
    drawPath(rightShade, shade)
    drawLine(spec, Offset(28f, 54f), Offset(32f, 72f), strokeWidth = 4.2f, cap = StrokeCap.Round)
    drawPath(crown, ink, style = stroke)

    // Crown jewels on tips
    val tips = listOf(Offset(19f, 29f), Offset(39f, 18.5f), Offset(61f, 18.5f), Offset(81f, 29f))
    for (t in tips) {
        drawCircle(if (fill == ComicColors.WhitePieceFill) ComicColors.ElectricYellow else ComicColors.ElectricCyan, radius = 5.2f, center = t)
        drawCircle(ink, radius = 5.2f, center = t, style = stroke)
    }

    drawLine(ink, Offset(29f, 70f), Offset(71f, 70f), strokeWidth = stroke.width * 0.8f)
    drawBasePedestal(fill, shade, ink, stroke, widthTop = 50f, widthBottom = 64f)
}

private fun DrawScope.drawKingShape(
    fill: Color,
    shade: Color,
    spec: Color,
    ink: Color,
    stroke: Stroke,
    off: Float
) {
    // Crown cross at top
    val crossV = Path().apply {
        moveTo(46f, 6f); lineTo(54f, 6f); lineTo(54f, 26f); lineTo(46f, 26f); close()
    }
    val crossH = Path().apply {
        moveTo(40f, 12f); lineTo(60f, 12f); lineTo(60f, 19.5f); lineTo(40f, 19.5f); close()
    }
    val crown = Path().apply {
        moveTo(29f, 82f)
        cubicTo(15f, 56f, 17f, 34f, 33f, 29f)
        cubicTo(42f, 26f, 47f, 32f, 50f, 37f)
        cubicTo(53f, 32f, 58f, 26f, 67f, 29f)
        cubicTo(83f, 34f, 85f, 56f, 71f, 82f)
        close()
    }
    withTransform({ translate(off, off) }) {
        drawPath(crown, Color(0x45000000))
        drawPath(crossV, Color(0x45000000))
        drawPath(crossH, Color(0x45000000))
    }

    drawPath(crossV, ComicColors.ElectricYellow)
    drawPath(crossH, ComicColors.ElectricYellow)
    drawPath(crossV, ink, style = stroke)
    drawPath(crossH, ink, style = stroke)

    drawPath(crown, fill)
    val rightShade = Path().apply {
        moveTo(50f, 37f)
        cubicTo(53f, 32f, 58f, 26f, 67f, 29f)
        cubicTo(83f, 34f, 85f, 56f, 71f, 82f)
        lineTo(50f, 82f)
        close()
    }
    drawPath(rightShade, shade)
    drawLine(spec, Offset(29f, 39f), Offset(27f, 54f), strokeWidth = 4.2f, cap = StrokeCap.Round)
    drawPath(crown, ink, style = stroke)

    // Center divider ridge
    drawLine(ink, Offset(50f, 37f), Offset(50f, 74f), strokeWidth = stroke.width * 0.7f)
    drawLine(ink, Offset(29f, 72f), Offset(71f, 72f), strokeWidth = stroke.width * 0.8f)

    drawBasePedestal(fill, shade, ink, stroke, widthTop = 50f, widthBottom = 64f)
}
