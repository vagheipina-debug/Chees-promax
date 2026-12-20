package com.example.ui.visualizer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Multi-colored yellow, cyan, and purple diagonal comic bars with horizontal speed lines
 * sweeping briskly across the 9:16 viewport during the VS splash -> board transition.
 */
@Composable
fun ComicDiagonalWipeOverlay(
    triggerNonce: Int,
    onMidpointSwap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerNonce) {
        if (triggerNonce == 0) return@LaunchedEffect
        progress.snapTo(0f)
        var swapped = false
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        ) {
            if (!swapped && value >= 0.48f) {
                swapped = true
                onMidpointSwap()
            }
        }
        if (!swapped) onMidpointSwap()
    }

    if (triggerNonce > 0 && progress.value > 0.005f && progress.value < 0.995f) {
        val p = progress.value
        Canvas(modifier = modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val travel = w * 2.5f
            val baseX = -w * 1.15f + p * travel
            val skew = h * 0.42f

            fun drawDiagonalSlab(offsetX: Float, slabWidth: Float, color: Color) {
                val path = Path().apply {
                    moveTo(baseX + offsetX + skew, -40f)
                    lineTo(baseX + offsetX + skew + slabWidth, -40f)
                    lineTo(baseX + offsetX + slabWidth, h + 40f)
                    lineTo(baseX + offsetX, h + 40f)
                    close()
                }
                drawPath(path, color)
            }

            // Sweeping comic slabs (Ink -> Purple -> Cyan -> Yellow -> Ink edge)
            drawDiagonalSlab(-w * 0.24f, w * 0.26f, ComicColors.InkOutline)
            drawDiagonalSlab(-w * 0.14f, w * 0.34f, ComicColors.NeonPurple)
            drawDiagonalSlab(w * 0.06f, w * 0.46f, ComicColors.ElectricCyan)
            drawDiagonalSlab(w * 0.28f, w * 0.56f, ComicColors.ElectricYellow)
            drawDiagonalSlab(w * 0.72f, w * 0.14f, ComicColors.InkOutline)

            // Crisp horizontal comic speed lines streaking across the sweep
            val lineAlpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
            for (i in 0 until 10) {
                val y = h * (0.08f + i * 0.09f)
                val lineLen = w * (0.28f + (i % 3) * 0.18f)
                val lx = baseX + (i % 4) * w * 0.14f
                drawLine(
                    color = Color.White.copy(alpha = 0.75f * lineAlpha),
                    start = Offset(lx, y),
                    end = Offset(lx + lineLen, y),
                    strokeWidth = if (i % 2 == 0) 5f else 2.5f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Stylized yellow/orange comic motion streaks trailing behind a gliding piece.
 */
fun DrawScope.drawPieceMotionTrail(
    from: Offset,
    to: Offset,
    progress: Float,
    sqSize: Float,
    heavyEmphasis: Boolean
) {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.02f || p >= 0.98f) return
    val dx = to.x - from.x
    val dy = to.y - from.y
    val dist = sqrt(dx * dx + dy * dy)
    if (dist < 1f) return

    val cur = Offset(from.x + dx * p, from.y + dy * p)
    val tailStartP = (p - (if (heavyEmphasis) 0.58f else 0.42f)).coerceAtLeast(0f)
    val tail = Offset(from.x + dx * tailStartP, from.y + dy * tailStartP)
    val perpX = -dy / dist
    val perpY = dx / dist
    val spread = sqSize * (if (heavyEmphasis) 0.24f else 0.16f)
    val fade = (1f - p * 0.35f).coerceIn(0f, 1f)

    // Tapered central orange comic streak
    val orangeStreak = Path().apply {
        moveTo(tail.x, tail.y)
        lineTo(cur.x + perpX * spread, cur.y + perpY * spread)
        lineTo(cur.x - perpX * spread, cur.y - perpY * spread)
        close()
    }
    drawPath(orangeStreak, color = Color(0xFFFF8C1A).copy(alpha = 0.55f * fade))

    // Twin crisp electric yellow speed lines
    for (sign in listOf(-1f, 1f)) {
        val offX = perpX * spread * 0.72f * sign
        val offY = perpY * spread * 0.72f * sign
        drawLine(
            color = ComicColors.ElectricYellow.copy(alpha = 0.92f * fade),
            start = Offset(tail.x + offX * 0.25f, tail.y + offY * 0.25f),
            end = Offset(cur.x + offX, cur.y + offY),
            strokeWidth = if (heavyEmphasis) 4.6f else 3.2f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Spiky yellow-and-white comic-book impact starburst on capture squares.
 */
fun DrawScope.drawCaptureStarburst(
    center: Offset,
    sqSize: Float,
    progress: Float
) {
    if (progress <= 0.01f || progress >= 0.99f) return
    val scale = (0.35f + progress * 0.95f)
    val alpha = (1f - progress * progress).coerceIn(0f, 1f)
    val outerR = sqSize * 0.78f * scale
    val innerR = sqSize * 0.34f * scale
    val spikes = 10

    fun buildStar(oR: Float, iR: Float): Path {
        val path = Path()
        for (i in 0 until spikes * 2) {
            val angle = (i * PI / spikes) - PI / 2.0 + 0.12
            val r = if (i % 2 == 0) oR else iR
            val x = center.x + (cos(angle) * r).toFloat()
            val y = center.y + (sin(angle) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    val outerPath = buildStar(outerR, innerR)
    val innerPath = buildStar(outerR * 0.62f, innerR * 0.56f)

    drawPath(outerPath, color = ComicColors.InkOutline.copy(alpha = 0.65f * alpha), style = Stroke(width = 6f))
    drawPath(outerPath, color = ComicColors.ElectricYellow.copy(alpha = 0.92f * alpha))
    drawPath(innerPath, color = Color.White.copy(alpha = 0.95f * alpha))
}

/**
 * Glowing yellow circular landing ripple expanding around each piece as it lands.
 */
fun DrawScope.drawLandingRippleRing(
    center: Offset,
    sqSize: Float,
    progress: Float
) {
    if (progress <= 0.01f || progress >= 0.99f) return
    val radius = sqSize * (0.28f + progress * 0.54f)
    val alpha = (1f - progress).coerceIn(0f, 1f)
    drawCircle(
        color = ComicColors.ElectricYellow.copy(alpha = 0.32f * alpha),
        radius = radius + 4f,
        center = center,
        style = Stroke(width = 10f * alpha)
    )
    drawCircle(
        color = ComicColors.ElectricYellow.copy(alpha = 0.95f * alpha),
        radius = radius,
        center = center,
        style = Stroke(width = 3.8f)
    )
}

/**
 * Bright yellow walkthrough arrow + target ring highlighting a legal reply during forced sequences.
 */
fun DrawScope.drawWalkthroughYellowArrowWithRing(
    from: Offset,
    to: Offset,
    sqSize: Float,
    pulse: Float
) {
    // Pulsing target ring on destination square
    drawCircle(
        color = ComicColors.ElectricYellow.copy(alpha = 0.25f * pulse),
        radius = sqSize * 0.48f,
        center = to
    )
    drawCircle(
        color = ComicColors.InkOutline.copy(alpha = 0.8f),
        radius = sqSize * 0.44f,
        center = to,
        style = Stroke(width = 7f)
    )
    drawCircle(
        color = ComicColors.ElectricYellow,
        radius = sqSize * 0.44f,
        center = to,
        style = Stroke(width = 3.8f)
    )

    val dx = to.x - from.x
    val dy = to.y - from.y
    val dist = sqrt(dx * dx + dy * dy)
    if (dist < 1f) return
    val angle = atan2(dy, dx)
    val sx = from.x + cos(angle) * (sqSize * 0.14f)
    val sy = from.y + sin(angle) * (sqSize * 0.14f)
    val headLen = sqSize * 0.34f
    val headHalfW = sqSize * 0.21f
    val tip = Offset(to.x - cos(angle) * (sqSize * 0.10f), to.y - sin(angle) * (sqSize * 0.10f))
    val base = Offset(tip.x - cos(angle) * headLen, tip.y - sin(angle) * headLen)

    // Ink outline + glowing yellow shaft
    drawLine(ComicColors.InkOutline.copy(alpha = 0.78f), Offset(sx, sy), base, strokeWidth = sqSize * 0.18f, cap = StrokeCap.Round)
    drawLine(ComicColors.ElectricYellow, Offset(sx, sy), base, strokeWidth = sqSize * 0.115f, cap = StrokeCap.Round)

    val perpX = -sin(angle)
    val perpY = cos(angle)
    val head = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(base.x + perpX * headHalfW, base.y + perpY * headHalfW)
        lineTo(base.x - perpX * headHalfW, base.y - perpY * headHalfW)
        close()
    }
    drawPath(head, ComicColors.InkOutline.copy(alpha = 0.85f), style = Stroke(width = 5f, join = StrokeJoin.Round))
    drawPath(head, ComicColors.ElectricYellow)
}

/**
 * Interactive bottom Reply Tree strip synced with the Animated Legal-Reply Walkthrough.
 */
@Composable
fun LegalReplyTreeBar(
    replies: List<LegalReplyStep>,
    activeIndex: Int,
    onSelectReply: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (replies.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF0C0B20))
            .border(1.5.dp, ComicColors.ElectricYellow.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "REPLIES",
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSize = 11.sp,
            color = ComicColors.ElectricYellow
        )
        replies.forEachIndexed { idx, reply ->
            val selected = idx == activeIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) ComicColors.ElectricYellow else ComicColors.PanelElevated)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) ComicColors.InkOutline else ComicColors.SoftBorder,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .clickable { onSelectReply(idx) }
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = reply.san,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = if (selected) ComicColors.TextInk else ComicColors.TextBright
                )
            }
        }
    }
}
