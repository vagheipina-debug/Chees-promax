package com.example.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deep navy-indigo comic app canvas (#12112B) with subtle halftone dots
 * and diagonal cyan/yellow/purple corner accent stripes.
 */
@Composable
fun ComicArenaBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF171538),
                        ComicColors.AppCanvas,
                        Color(0xFF0E0D24)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle halftone dot matrix
            drawHalftoneDots(
                color = Color.White.copy(alpha = 0.045f),
                spacing = 24f,
                maxRadius = 2.6f,
                fadeEdges = true
            )

            // Diagonal comic accent stripes — top-right corner
            drawCornerStripe(
                color = ComicColors.NeonPurple.copy(alpha = 0.55f),
                start = Offset(size.width * 0.62f, -40f),
                end = Offset(size.width + 40f, size.height * 0.16f),
                width = 28f
            )
            drawCornerStripe(
                color = ComicColors.ElectricCyan.copy(alpha = 0.85f),
                start = Offset(size.width * 0.72f, -40f),
                end = Offset(size.width + 40f, size.height * 0.11f),
                width = 16f
            )
            drawCornerStripe(
                color = ComicColors.ElectricYellow.copy(alpha = 0.90f),
                start = Offset(size.width * 0.81f, -40f),
                end = Offset(size.width + 40f, size.height * 0.06f),
                width = 11f
            )

            // Diagonal comic accent stripes — bottom-left corner
            drawCornerStripe(
                color = ComicColors.NeonPurple.copy(alpha = 0.50f),
                start = Offset(-40f, size.height * 0.84f),
                end = Offset(size.width * 0.42f, size.height + 40f),
                width = 26f
            )
            drawCornerStripe(
                color = ComicColors.ElectricYellow.copy(alpha = 0.85f),
                start = Offset(-40f, size.height * 0.90f),
                end = Offset(size.width * 0.30f, size.height + 40f),
                width = 13f
            )
            drawCornerStripe(
                color = ComicColors.ElectricCyan.copy(alpha = 0.80f),
                start = Offset(-40f, size.height * 0.95f),
                end = Offset(size.width * 0.19f, size.height + 40f),
                width = 10f
            )
        }
        content()
    }
}

private fun DrawScope.drawCornerStripe(
    color: Color,
    start: Offset,
    end: Offset,
    width: Float
) {
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = width
    )
}

fun DrawScope.drawHalftoneDots(
    color: Color,
    spacing: Float = 20f,
    maxRadius: Float = 3.2f,
    fadeEdges: Boolean = false
) {
    val cols = (size.width / spacing).toInt() + 2
    val rows = (size.height / spacing).toInt() + 2
    for (r in 0 until rows) {
        val y = r * spacing
        val xOffset = if (r % 2 == 1) spacing * 0.5f else 0f
        for (c in 0 until cols) {
            val x = c * spacing + xOffset
            val radius = if (fadeEdges) {
                val diagDist = ((x / size.width) + (1f - y / size.height)) * 0.5f
                (maxRadius * (0.45f + diagDist * 0.6f)).coerceAtLeast(1.1f)
            } else {
                maxRadius
            }
            drawCircle(color = color, radius = radius, center = Offset(x, y))
        }
    }
}

/**
 * Starburst comic badge used for the central "VS" emblem.
 */
fun DrawScope.drawStarburst(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    points: Int,
    fill: Color,
    outline: Color,
    outlineWidth: Float
) {
    val path = Path()
    val totalSteps = points * 2
    for (i in 0 until totalSteps) {
        val angle = (i * PI / points) - PI / 2.0
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (cos(angle) * r).toFloat()
        val y = center.y + (sin(angle) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    // Offset comic drop shadow
    val shadowPath = Path().apply {
        addPath(path, Offset(4f, 5f))
    }
    drawPath(shadowPath, color = ComicColors.InkOutline)
    drawPath(path, color = fill)
    drawPath(path, color = outline, style = Stroke(width = outlineWidth))
}

/**
 * Jagged yellow lightning bolt dividing the split-panel VS card.
 */
fun DrawScope.drawLightningDivider(
    height: Float,
    centerX: Float,
    boltWidth: Float = 26f
) {
    val pts = listOf(
        Offset(centerX + 8f, -10f),
        Offset(centerX - boltWidth * 0.45f, height * 0.28f),
        Offset(centerX + boltWidth * 0.35f, height * 0.33f),
        Offset(centerX - boltWidth * 0.65f, height * 0.62f),
        Offset(centerX + boltWidth * 0.45f, height * 0.67f),
        Offset(centerX - 10f, height + 10f)
    )
    val boltPath = Path().apply {
        moveTo(pts.first().x + 6f, pts.first().y)
        for (i in 1 until pts.size) {
            lineTo(pts[i].x + (if (i % 2 == 0) 9f else 7f), pts[i].y)
        }
        for (i in pts.lastIndex downTo 0) {
            lineTo(pts[i].x - (if (i % 2 == 0) 9f else 7f), pts[i].y)
        }
        close()
    }
    // Outer black ink stroke
    drawPath(boltPath, color = ComicColors.InkOutline, style = Stroke(width = 14f))
    // Inner electric yellow fill
    drawPath(boltPath, color = ComicColors.ElectricYellow)
    // Crisp specular edge line
    rotate(degrees = 0f) {
        for (i in 0 until pts.lastIndex) {
            drawLine(
                color = Color.White.copy(alpha = 0.7f),
                start = pts[i],
                end = pts[i + 1],
                strokeWidth = 3f
            )
        }
    }
}
