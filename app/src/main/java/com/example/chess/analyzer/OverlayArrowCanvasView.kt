package com.example.chess.analyzer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.DisplayMetrics
import android.view.View
import android.view.WindowManager
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Transparent full-screen View attached with FLAG_NOT_TOUCHABLE so touches pass through
 * to the underlying chess app while rendering the calibrated board box and best-move arrow.
 */
class OverlayArrowCanvasView(context: Context) : View(context) {

    private var payload: OverlayPayload = OverlayPayload()
    private val locationOnScreen = IntArray(2)

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#9922E584")
        pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
    }

    private val cornerTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#DD22E584")
    }

    private val outlineShaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#CC0A0F14")
    }

    private val shaftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val headOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#CC0A0F14")
    }

    private val startDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E60D1522")
    }

    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FACC15")
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 30f
        textAlign = Paint.Align.CENTER
    }

    private val headPath = Path()
    private val badgeRect = RectF()

    fun updatePayload(next: OverlayPayload) {
        payload = next
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = payload
        // Strictly hide everything when invisible, paused, or Fair-Play Guard is ON
        if (!p.visible || p.fairPlayActive || p.isPaused) return
        val bounds = p.boardBounds ?: return
        if (p.frameWidth <= 0 || p.frameHeight <= 0) return

        val (screenW, screenH) = readRealScreenSize()
        getLocationOnScreen(locationOnScreen)
        val offX = -locationOnScreen[0].toFloat()
        val offY = -locationOnScreen[1].toFloat()

        val boardRect = OverlayCoordinateMapper.mapBoardBoundsToScreen(
            bounds = bounds,
            frameWidth = p.frameWidth,
            frameHeight = p.frameHeight,
            screenWidth = screenW,
            screenHeight = screenH,
            offsetX = offX,
            offsetY = offY
        ) ?: return

        val alphaInt = (p.arrowOpacity.coerceIn(0.35f, 1.0f) * 255f).toInt()

        // Always show calibration outline when Box ON so user can verify board lock
        // (emerald = valid position, amber = board found but piece validation uncertain)
        if (p.showBoardBox) {
            val boxColor = if (p.positionValid) Color.parseColor("#22E584") else Color.parseColor("#FACC15")
            borderPaint.color = boxColor
            borderPaint.alpha = (alphaInt * 0.72f).toInt()
            cornerTickPaint.color = boxColor
            cornerTickPaint.alpha = (alphaInt * 0.92f).toInt()
            canvas.drawRect(boardRect.left, boardRect.top, boardRect.right, boardRect.bottom, borderPaint)
            drawCornerTicks(canvas, boardRect)
        }

        // Arrows strictly require a valid position and Arrow ON
        if (!p.positionValid || !p.arrowEnabled || p.arrows.isEmpty()) return

        val mappedArrows = OverlayCoordinateMapper.mapArrowsToScreen(
            arrows = p.arrows,
            bounds = bounds,
            frameWidth = p.frameWidth,
            frameHeight = p.frameHeight,
            screenWidth = screenW,
            screenHeight = screenH,
            whiteOnBottom = p.whiteOnBottom,
            maxArrows = 2,
            offsetX = offX,
            offsetY = offY
        )

        mappedArrows.asReversed().forEach { geom ->
            drawArrow(canvas, geom, alphaInt)
        }
    }

    private fun drawCornerTicks(canvas: Canvas, r: OverlayBoardRect) {
        val len = (r.width * 0.08f).coerceIn(18f, 44f)
        canvas.drawLine(r.left, r.top, r.left + len, r.top, cornerTickPaint)
        canvas.drawLine(r.left, r.top, r.left, r.top + len, cornerTickPaint)
        canvas.drawLine(r.right, r.top, r.right - len, r.top, cornerTickPaint)
        canvas.drawLine(r.right, r.top, r.right, r.top + len, cornerTickPaint)
        canvas.drawLine(r.left, r.bottom, r.left + len, r.bottom, cornerTickPaint)
        canvas.drawLine(r.left, r.bottom, r.left, r.bottom - len, cornerTickPaint)
        canvas.drawLine(r.right, r.bottom, r.right - len, r.bottom, cornerTickPaint)
        canvas.drawLine(r.right, r.bottom, r.right, r.bottom - len, cornerTickPaint)
    }

    private fun drawArrow(canvas: Canvas, geom: OverlayArrowGeometry, alphaInt: Int) {
        val dx = geom.endX - geom.startX
        val dy = geom.endY - geom.startY
        val dist = hypot(dx, dy)
        if (dist < 18f) return

        val cell = (geom.boardRight - geom.boardLeft) / 8f
        val shaftW = if (geom.isPrimary) (cell * 0.19f).coerceIn(10f, 26f) else (cell * 0.12f).coerceIn(7f, 16f)
        val headLen = (shaftW * 2.5f).coerceIn(26f, 56f)
        val headHalfW = headLen * 0.62f

        val angle = atan2(dy, dx)
        val ux = cos(angle)
        val uy = sin(angle)

        val lineEndX = geom.endX - ux * (headLen * 0.72f)
        val lineEndY = geom.endY - uy * (headLen * 0.72f)

        val fillColor = if (geom.isPrimary) Color.parseColor("#22E584") else Color.parseColor("#38BDF8")
        val effectiveAlpha = if (geom.isPrimary) alphaInt else (alphaInt * 0.62f).toInt()

        outlineShaftPaint.strokeWidth = shaftW + 6f
        outlineShaftPaint.alpha = (effectiveAlpha * 0.85f).toInt()
        canvas.drawLine(geom.startX, geom.startY, lineEndX, lineEndY, outlineShaftPaint)

        shaftPaint.color = fillColor
        shaftPaint.strokeWidth = shaftW
        shaftPaint.alpha = effectiveAlpha
        canvas.drawLine(geom.startX, geom.startY, lineEndX, lineEndY, shaftPaint)

        startDotPaint.color = fillColor
        startDotPaint.alpha = effectiveAlpha
        canvas.drawCircle(geom.startX, geom.startY, shaftW * 0.75f, outlineShaftPaint.apply {
            style = Paint.Style.FILL
            alpha = (effectiveAlpha * 0.85f).toInt()
        })
        outlineShaftPaint.style = Paint.Style.STROKE
        canvas.drawCircle(geom.startX, geom.startY, shaftW * 0.56f, startDotPaint)

        val baseCx = geom.endX - ux * headLen
        val baseCy = geom.endY - uy * headLen
        val perpX = -uy
        val perpY = ux
        headPath.reset()
        headPath.moveTo(geom.endX, geom.endY)
        headPath.lineTo(baseCx + perpX * headHalfW, baseCy + perpY * headHalfW)
        headPath.lineTo(baseCx - perpX * headHalfW, baseCy - perpY * headHalfW)
        headPath.close()

        headOutlinePaint.alpha = (effectiveAlpha * 0.85f).toInt()
        canvas.drawPath(headPath, headOutlinePaint)
        headPaint.color = fillColor
        headPaint.alpha = effectiveAlpha
        canvas.drawPath(headPath, headPaint)

        if (geom.isPrimary && geom.label.isNotBlank()) {
            badgeTextPaint.textSize = (cell * 0.25f).coerceIn(22f, 34f)
            badgeTextPaint.alpha = effectiveAlpha
            val labelText = geom.label.take(8)
            val tw = badgeTextPaint.measureText(labelText)
            val padH = 14f
            val padV = 8f
            val pillW = tw + padH * 2f
            val pillH = badgeTextPaint.textSize + padV * 2f
            val midX = (geom.startX + geom.endX) * 0.5f
            val midY = (geom.startY + geom.endY) * 0.5f - (shaftW * 1.1f)
            val clampedX = midX.coerceIn(pillW * 0.5f + 8f, (width - pillW * 0.5f - 8f).coerceAtLeast(pillW * 0.5f + 8f))
            val clampedY = midY.coerceIn(pillH * 0.5f + 8f, (height - pillH * 0.5f - 8f).coerceAtLeast(pillH * 0.5f + 8f))

            badgeRect.set(
                clampedX - pillW * 0.5f,
                clampedY - pillH * 0.5f,
                clampedX + pillW * 0.5f,
                clampedY + pillH * 0.5f
            )
            badgeBgPaint.alpha = (effectiveAlpha * 0.92f).toInt()
            badgeStrokePaint.color = fillColor
            badgeStrokePaint.alpha = effectiveAlpha
            canvas.drawRoundRect(badgeRect, pillH * 0.5f, pillH * 0.5f, badgeBgPaint)
            canvas.drawRoundRect(badgeRect, pillH * 0.5f, pillH * 0.5f, badgeStrokePaint)
            val baseline = badgeRect.centerY() - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
            canvas.drawText(labelText, badgeRect.centerX(), baseline, badgeTextPaint)
        }
    }

    private fun readRealScreenSize(): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width().coerceAtLeast(1) to b.height().coerceAtLeast(1)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
    }
}
