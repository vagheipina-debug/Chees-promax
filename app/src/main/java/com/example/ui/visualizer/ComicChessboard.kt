package com.example.ui.visualizer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.engine.ChessPosition
import com.example.chess.engine.PieceCode
import com.example.ui.theme.BarlowCondensedFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Combined vertical animated evaluation bar + comic-styled periwinkle/off-white chessboard
 * with spring-animated piece glides, yellow/orange speed trails, capture starbursts,
 * landing ripple rings, impact micro-shake, glowing cyan/red tactical arrows,
 * pulsing check glow, and sequential yellow legal-reply walkthrough arrows + target rings.
 */
@Composable
fun ComicBoardWithEvalBar(
    position: ChessPosition,
    whiteBarFraction: Float,
    lastMoveFrom: Int?,
    lastMoveTo: Int?,
    isCapture: Boolean,
    isKnightMove: Boolean,
    isHeavyImpact: Boolean,
    checkedKingSquare: Int?,
    isCheckmate: Boolean,
    arrows: List<ComicOverlayArrow>,
    walkthroughReply: LegalReplyStep?,
    animationNonce: Int,
    evalLabel: String,
    modifier: Modifier = Modifier
) {
    // Micro-shake impulse on heavy captures, checks, sacrifices, and checkmate
    val shakeX = remember { Animatable(0f) }
    val shakeY = remember { Animatable(0f) }

    LaunchedEffect(animationNonce) {
        if (animationNonce == 0 || !isHeavyImpact) {
            shakeX.snapTo(0f)
            shakeY.snapTo(0f)
            return@LaunchedEffect
        }
        val amp = if (isCheckmate) 14f else if (isCapture) 9f else 6.5f
        val steps = if (isCheckmate) 7 else 5
        for (i in 0 until steps) {
            val decay = 1f - (i.toFloat() / steps)
            val sign = if (i % 2 == 0) 1f else -1f
            shakeX.animateTo(sign * amp * decay, tween(34))
            shakeY.animateTo(-sign * amp * 0.45f * decay, tween(28))
        }
        shakeX.animateTo(0f, spring(stiffness = Spring.StiffnessHigh))
        shakeY.animateTo(0f, spring(stiffness = Spring.StiffnessHigh))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.06f)
            .graphicsLayer {
                translationX = shakeX.value
                translationY = shakeY.value
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        ComicVerticalEvalBar(
            whiteFraction = whiteBarFraction,
            evalLabel = evalLabel,
            modifier = Modifier
                .width(16.dp)
                .fillMaxHeight()
        )
        Spacer(Modifier.width(7.dp))
        ComicBoardSurface(
            position = position,
            lastMoveFrom = lastMoveFrom,
            lastMoveTo = lastMoveTo,
            isCapture = isCapture,
            isKnightMove = isKnightMove,
            checkedKingSquare = checkedKingSquare,
            isCheckmate = isCheckmate,
            arrows = arrows,
            walkthroughReply = walkthroughReply,
            animationNonce = animationNonce,
            modifier = Modifier
                .weight(1f)
                .aspectRatio(1f)
        )
    }
}

@Composable
private fun ComicVerticalEvalBar(
    whiteFraction: Float,
    evalLabel: String,
    modifier: Modifier = Modifier
) {
    val animatedWhite by animateFloatAsState(
        targetValue = whiteFraction.coerceIn(0.05f, 0.95f),
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
        label = "comic_eval_bar"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(ComicColors.InkOutline)
            .border(2.dp, ComicColors.InkOutline, RoundedCornerShape(6.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val blackH = size.height * (1f - animatedWhite)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF191F38), Color(0xFF283052))
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, blackH)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(ComicColors.WhitePieceFill, ComicColors.WhitePieceShade)
                ),
                topLeft = Offset(0f, blackH),
                size = Size(size.width, size.height - blackH)
            )
            val midY = size.height * 0.5f
            drawLine(
                color = ComicColors.ElectricYellow.copy(alpha = 0.9f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 3f
            )
            drawLine(
                color = ComicColors.ElectricCyan,
                start = Offset(0f, blackH),
                end = Offset(size.width, blackH),
                strokeWidth = 3.5f
            )
        }
    }
}

@Composable
private fun ComicBoardSurface(
    position: ChessPosition,
    lastMoveFrom: Int?,
    lastMoveTo: Int?,
    isCapture: Boolean,
    isKnightMove: Boolean,
    checkedKingSquare: Int?,
    isCheckmate: Boolean,
    arrows: List<ComicOverlayArrow>,
    walkthroughReply: LegalReplyStep?,
    animationNonce: Int,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()

    // Spring-animated glide progress + impact starburst + landing ripple ring
    val glideAnim = remember { Animatable(1f) }
    val impactAnim = remember { Animatable(1f) }
    val rippleAnim = remember { Animatable(1f) }

    LaunchedEffect(animationNonce) {
        if (animationNonce == 0 || lastMoveFrom == null || lastMoveTo == null) {
            glideAnim.snapTo(1f)
            impactAnim.snapTo(1f)
            rippleAnim.snapTo(1f)
            return@LaunchedEffect
        }
        glideAnim.snapTo(0f)
        impactAnim.snapTo(1f)
        rippleAnim.snapTo(1f)
        glideAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
        )
        // Fire landing ripple (and starburst on captures!) right when piece lands
        rippleAnim.snapTo(0f)
        if (isCapture) {
            impactAnim.snapTo(0f)
        }
        delay(10L)
        if (isCapture) {
            impactAnim.animateTo(1f, tween(durationMillis = 360))
        }
        rippleAnim.animateTo(1f, tween(durationMillis = 420))
    }

    val glideProgress = glideAnim.value
    val impactProgress = impactAnim.value
    val rippleProgress = rippleAnim.value

    // Pulsing radial glow for check / checkmate & walkthrough target ring
    val infiniteTransition = rememberInfiniteTransition(label = "check_pulse")
    val checkPulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isCheckmate) 520 else 780, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "check_pulse_alpha"
    )

    val movingPieceCode = if (lastMoveTo != null && lastMoveFrom != null) {
        position.board[lastMoveTo]
    } else {
        PieceCode.EMPTY
    }

    Box(
        modifier = modifier
            .shadow(14.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = ComicColors.ElectricCyan.copy(alpha = 0.3f))
            .clip(RoundedCornerShape(10.dp))
            .background(ComicColors.InkOutline)
            .border(3.5.dp, ComicColors.InkOutline, RoundedCornerShape(10.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sqSize = size.width / 8f

            // 1. Draw 8x8 periwinkle / off-white squares + yellow highlights
            for (displayRow in 0 until 8) {
                val rank = 7 - displayRow
                for (displayCol in 0 until 8) {
                    val file = displayCol
                    val sqIdx = (rank shl 3) or file
                    val isLight = (rank + file) % 2 == 1
                    val topLeft = Offset(displayCol * sqSize, displayRow * sqSize)

                    drawRect(
                        color = if (isLight) ComicColors.SquareLight else ComicColors.SquareDark,
                        topLeft = topLeft,
                        size = Size(sqSize, sqSize)
                    )

                    if (!isLight) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.05f),
                            start = Offset(topLeft.x, topLeft.y + sqSize),
                            end = Offset(topLeft.x + sqSize, topLeft.y),
                            strokeWidth = 2f
                        )
                    }

                    if (sqIdx == lastMoveFrom || sqIdx == lastMoveTo) {
                        drawRect(
                            color = ComicColors.SquareHighlightYellow,
                            topLeft = topLeft,
                            size = Size(sqSize, sqSize)
                        )
                        drawRect(
                            color = ComicColors.SquareHighlightBorder,
                            topLeft = Offset(topLeft.x + 2f, topLeft.y + 2f),
                            size = Size(sqSize - 4f, sqSize - 4f),
                            style = Stroke(width = 3.2f)
                        )
                    }

                    if (sqIdx == checkedKingSquare) {
                        val center = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ComicColors.CheckGlow.copy(alpha = 0.95f * checkPulse),
                                    ComicColors.CheckGlow.copy(alpha = 0.45f * checkPulse),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = sqSize * 0.85f
                            ),
                            center = center,
                            radius = sqSize * 0.85f
                        )
                    }

                    if (displayCol == 0) {
                        val rankText = (rank + 1).toString()
                        val coordColor = if (isLight) ComicColors.SquareDark else ComicColors.SquareLight
                        val measured = textMeasurer.measure(
                            text = rankText,
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = coordColor.copy(alpha = 0.92f)
                            )
                        )
                        drawText(measured, topLeft = Offset(topLeft.x + 3.5f, topLeft.y + 2f))
                    }
                    if (displayRow == 7) {
                        val fileText = ('a' + file).toString()
                        val coordColor = if (isLight) ComicColors.SquareDark else ComicColors.SquareLight
                        val measured = textMeasurer.measure(
                            text = fileText,
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = coordColor.copy(alpha = 0.92f)
                            )
                        )
                        drawText(
                            measured,
                            topLeft = Offset(
                                topLeft.x + sqSize - measured.size.width - 4f,
                                topLeft.y + sqSize - measured.size.height - 2f
                            )
                        )
                    }
                }
            }

            // 2. Capture Starburst underneath the landed piece
            if (lastMoveTo != null && isCapture && impactProgress < 0.99f) {
                drawCaptureStarburst(
                    center = squareCenter(lastMoveTo, sqSize),
                    sqSize = sqSize,
                    progress = impactProgress
                )
            }

            // 3. Landing Ripple Ring around destination square
            if (lastMoveTo != null && rippleProgress < 0.99f) {
                drawLandingRippleRing(
                    center = squareCenter(lastMoveTo, sqSize),
                    sqSize = sqSize,
                    progress = rippleProgress
                )
            }

            // 4. Stationary pieces (skipping animating piece on destination square)
            for (rank in 0 until 8) {
                for (file in 0 until 8) {
                    val sqIdx = (rank shl 3) or file
                    val piece = position.board[sqIdx]
                    if (piece == PieceCode.EMPTY) continue
                    if (sqIdx == lastMoveTo && lastMoveFrom != null && glideProgress < 0.995f) continue

                    val displayCol = file
                    val displayRow = 7 - rank
                    drawComicPiece(
                        pieceCode = piece,
                        topLeft = Offset(displayCol * sqSize + sqSize * 0.04f, displayRow * sqSize + sqSize * 0.04f),
                        side = sqSize * 0.92f
                    )
                }
            }

            // 5. Tactical SVG-style arrows (cyan threats & red pins)
            for (arrow in arrows) {
                drawTacticalComicArrow(
                    from = squareCenter(arrow.fromSq, sqSize),
                    to = squareCenter(arrow.toSq, sqSize),
                    sqSize = sqSize,
                    kind = arrow.kind
                )
            }

            // 6. Animated Legal-Reply Walkthrough yellow arrow + target ring
            if (walkthroughReply != null) {
                drawWalkthroughYellowArrowWithRing(
                    from = squareCenter(walkthroughReply.fromSq, sqSize),
                    to = squareCenter(walkthroughReply.toSq, sqSize),
                    sqSize = sqSize,
                    pulse = checkPulse
                )
            }

            // 7. Piece speed trail + gliding moving piece
            if (movingPieceCode != PieceCode.EMPTY && lastMoveFrom != null && lastMoveTo != null && glideProgress < 0.995f) {
                val fromCenter = squareCenter(lastMoveFrom, sqSize)
                val toCenter = squareCenter(lastMoveTo, sqSize)
                drawPieceMotionTrail(
                    from = fromCenter,
                    to = toCenter,
                    progress = glideProgress,
                    sqSize = sqSize,
                    heavyEmphasis = isKnightMove || isCapture
                )
                val curX = fromCenter.x + (toCenter.x - fromCenter.x) * glideProgress
                val curY = fromCenter.y + (toCenter.y - fromCenter.y) * glideProgress
                val hopScale = 1f + sin(glideProgress.coerceIn(0f, 1f) * PI).toFloat() * (if (isKnightMove) 0.22f else 0.14f)
                val pieceSide = sqSize * 0.92f * hopScale
                drawComicPiece(
                    pieceCode = movingPieceCode,
                    topLeft = Offset(curX - pieceSide / 2f, curY - pieceSide / 2f),
                    side = pieceSide
                )
            }
        }
    }
}

private fun squareCenter(sq: Int, sqSize: Float): Offset {
    val file = sq and 7
    val rank = sq ushr 3
    return Offset((file + 0.5f) * sqSize, (7 - rank + 0.5f) * sqSize)
}

private fun DrawScope.drawTacticalComicArrow(
    from: Offset,
    to: Offset,
    sqSize: Float,
    kind: OverlayArrowKind
) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
    if (dist < 1f) return

    val angle = atan2(dy, dx)
    val startOffset = sqSize * 0.18f
    val headLen = sqSize * 0.34f
    val headHalfW = sqSize * 0.21f
    val shaftWidth = sqSize * 0.12f

    val sx = from.x + cos(angle) * startOffset
    val sy = from.y + sin(angle) * startOffset
    val ex = to.x - cos(angle) * (headLen * 0.68f)
    val ey = to.y - sin(angle) * (headLen * 0.68f)

    val coreColor = if (kind == OverlayArrowKind.CYAN_THREAT) ComicColors.ArrowCyan else ComicColors.ArrowRed
    val glowColor = coreColor.copy(alpha = 0.38f)

    drawLine(glowColor, Offset(sx, sy), Offset(ex, ey), strokeWidth = shaftWidth * 2.3f, cap = StrokeCap.Round)
    drawLine(ComicColors.InkOutline.copy(alpha = 0.65f), Offset(sx, sy), Offset(ex, ey), strokeWidth = shaftWidth * 1.35f, cap = StrokeCap.Round)
    drawLine(coreColor.copy(alpha = 0.90f), Offset(sx, sy), Offset(ex, ey), strokeWidth = shaftWidth, cap = StrokeCap.Round)

    val perpX = -sin(angle)
    val perpY = cos(angle)
    val tip = Offset(to.x - cos(angle) * (sqSize * 0.05f), to.y - sin(angle) * (sqSize * 0.05f))
    val baseCenter = Offset(tip.x - cos(angle) * headLen, tip.y - sin(angle) * headLen)
    val headPath = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(baseCenter.x + perpX * headHalfW, baseCenter.y + perpY * headHalfW)
        lineTo(baseCenter.x - perpX * headHalfW, baseCenter.y - perpY * headHalfW)
        close()
    }
    drawPath(headPath, color = ComicColors.InkOutline.copy(alpha = 0.7f), style = Stroke(width = 5f, join = StrokeJoin.Round))
    drawPath(headPath, color = coreColor.copy(alpha = 0.95f))
}
