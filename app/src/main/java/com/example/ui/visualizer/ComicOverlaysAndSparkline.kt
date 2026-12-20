package com.example.ui.visualizer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BangersFontFamily
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlin.math.abs

/**
 * Live SVG-style evaluation sparkline graph with glowing yellow dot tracking the active ply.
 */
@Composable
fun ComicEvalSparkline(
    match: ComicMatchData,
    currentPly: Int,
    onJumpToPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalPoints = match.plies.size + 1

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0C0B20))
            .border(1.5.dp, ComicColors.SoftBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f

            // Zero equality baseline
            drawLine(
                color = ComicColors.TextMuted.copy(alpha = 0.35f),
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 1.5f
            )

            fun pointFor(plyIdx: Int): Offset {
                val x = if (totalPoints <= 1) 0f else (plyIdx.toFloat() / (totalPoints - 1)) * w
                val cp = if (plyIdx == 0) 0 else match.plies[plyIdx - 1].evalWhiteCp
                val norm = when {
                    cp >= 9000 -> 1.0f
                    cp <= -9000 -> -1.0f
                    else -> (cp.toFloat() / (abs(cp).toFloat() + 360f)).coerceIn(-0.98f, 0.98f)
                }
                val y = midY - norm * (h * 0.44f)
                return Offset(x, y)
            }

            // Full muted preview curve
            val fullPath = Path()
            for (i in 0 until totalPoints) {
                val pt = pointFor(i)
                if (i == 0) fullPath.moveTo(pt.x, pt.y) else fullPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                fullPath,
                color = ComicColors.SoftBorder.copy(alpha = 0.65f),
                style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Active played curve + subtle cyan area fill
            val clamped = currentPly.coerceIn(0, match.plies.size)
            val playedPath = Path()
            val fillPath = Path()
            val first = pointFor(0)
            playedPath.moveTo(first.x, first.y)
            fillPath.moveTo(first.x, midY)
            fillPath.lineTo(first.x, first.y)
            for (i in 1..clamped) {
                val pt = pointFor(i)
                playedPath.lineTo(pt.x, pt.y)
                fillPath.lineTo(pt.x, pt.y)
            }
            val activePt = pointFor(clamped)
            fillPath.lineTo(activePt.x, midY)
            fillPath.close()

            drawPath(
                fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ComicColors.ElectricCyan.copy(alpha = 0.35f),
                        Color.Transparent
                    )
                )
            )
            drawPath(
                playedPath,
                color = ComicColors.ElectricCyan,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Glowing yellow tracking dot at current move
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ComicColors.ElectricYellow.copy(alpha = 0.85f),
                        ComicColors.ElectricYellow.copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = activePt,
                    radius = 16f
                ),
                center = activePt,
                radius = 16f
            )
            drawCircle(
                color = ComicColors.InkOutline,
                radius = 6.5f,
                center = activePt
            )
            drawCircle(
                color = ComicColors.ElectricYellow,
                radius = 4.6f,
                center = activePt
            )
        }
    }
}

/**
 * Tilted, thick-bordered comic callout pop-up banner slamming in over the footer on key moves.
 */
@Composable
fun ComicCalloutBanner(
    callout: ComicCallout?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && callout != null,
        enter = scaleIn(
            initialScale = 0.35f,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow)
        ) + slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(120)),
        exit = scaleOut(targetScale = 0.7f, animationSpec = tween(160)) + fadeOut(tween(160)),
        modifier = modifier
    ) {
        if (callout != null) {
            Box(modifier = Modifier.rotate(callout.angleDeg)) {
                // Hard offset comic drop shadow
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 5.dp, y = 5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ComicColors.InkOutline)
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(callout.accentColor)
                        .border(4.dp, ComicColors.InkOutline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ComicColors.InkOutline.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        ComicPieceIcon(pieceCode = callout.pieceCode, size = 32.dp)
                    }
                    Text(
                        text = callout.text,
                        fontFamily = BangersFontFamily,
                        fontSize = 28.sp,
                        letterSpacing = 1.8.sp,
                        color = if (callout.accentColor == ComicColors.CoralRed) ComicColors.TextBright else ComicColors.TextInk
                    )
                }
            }
        }
    }
}

/**
 * Interactive Puzzle Pause State ("FIND MATE IN 2!") with an animated circular countdown timer ring.
 */
@Composable
fun ComicPuzzlePauseOverlay(
    puzzle: ComicPuzzlePrompt,
    remainingSeconds: Float,
    showHint: Boolean,
    onRevealHint: () -> Unit,
    onPlaySolution: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = (remainingSeconds / puzzle.countdownSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "puzzle_timer_arc"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        // Hard drop shadow
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(x = 5.dp, y = 5.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ComicColors.InkOutline)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ComicColors.PanelElevated)
                .border(3.5.dp, ComicColors.ElectricYellow, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Animated circular countdown timer ring
            Box(
                modifier = Modifier.size(60.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 7f
                    drawArc(
                        color = ComicColors.InkOutline,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeW + 3f)
                    )
                    drawArc(
                        color = ComicColors.SoftBorder,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeW)
                    )
                    drawArc(
                        color = if (remainingSeconds <= 2.5f) ComicColors.CoralRed else ComicColors.ElectricYellow,
                        startAngle = -90f,
                        sweepAngle = 360f * smoothProgress,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${remainingSeconds.toInt().coerceAtLeast(1)}",
                    fontFamily = BangersFontFamily,
                    fontSize = 26.sp,
                    color = ComicColors.ElectricYellow
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = puzzle.title,
                    fontFamily = BangersFontFamily,
                    fontSize = 22.sp,
                    letterSpacing = 1.sp,
                    color = ComicColors.ElectricYellow
                )
                Text(
                    text = if (showHint) puzzle.solutionHint else puzzle.subtitle,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp,
                    color = if (showHint) ComicColors.ElectricCyan else ComicColors.TextBright
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(ComicColors.PanelSurface)
                            .border(1.5.dp, ComicColors.ElectricCyan, RoundedCornerShape(7.dp))
                            .clickable(onClick = onRevealHint)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("puzzle_hint_button")
                    ) {
                        Text(
                            text = if (showHint) "HINT SHOWN" else "HINT",
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            fontSize = 12.sp,
                            color = ComicColors.ElectricCyan
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(ComicColors.ElectricYellow)
                            .border(1.5.dp, ComicColors.InkOutline, RoundedCornerShape(7.dp))
                            .clickable(onClick = onPlaySolution)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("puzzle_solve_button")
                    ) {
                        Text(
                            text = "SHOW MATE",
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            fontSize = 12.sp,
                            color = ComicColors.TextInk
                        )
                    }
                }
            }
        }
    }
}
