package com.example.chess.analyzer

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Dual-window system overlay service (requires explicit SYSTEM_ALERT_WINDOW grant):
 * 1) Full-screen transparent click-through arrow layer (FLAG_NOT_TOUCHABLE)
 * 2) Ultra-compact draggable top toolbar strip (positioned above the chessboard) that
 *    publishes its exact screen bounds to OverlayBridge.panelScreenRect so the CV detector
 *    ignores its own overlay pixels.
 */
class OverlayArrowService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    private var windowManager: WindowManager? = null
    private var arrowView: OverlayArrowCanvasView? = null
    private var controllerRoot: LinearLayout? = null
    private var controllerParams: WindowManager.LayoutParams? = null

    private var collapsedPill: LinearLayout? = null
    private var expandedBar: LinearLayout? = null
    private var pillDot: View? = null
    private var pillMoveText: TextView? = null
    private var pillEvalText: TextView? = null

    private var panelDot: View? = null
    private var panelMoveText: TextView? = null
    private var panelEvalText: TextView? = null
    private var panelStatusText: TextView? = null
    private var btnPauseResume: TextView? = null
    private var btnArrowToggle: TextView? = null
    private var btnBoxToggle: TextView? = null

    private var isExpanded = true
    private var currentPayload = OverlayPayload()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            removeAllOverlays()
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_HIDE) {
            OverlayBridge.updatePayload { it.copy(visible = false) }
            removeAllOverlays()
            stopSelf()
            return START_NOT_STICKY
        }

        ensureOverlaysAttached()
        startObservingPayload()

        if (intent?.hasExtra(EXTRA_BEST_MOVE) == true || intent?.hasExtra(EXTRA_EVAL) == true) {
            val move = intent.getStringExtra(EXTRA_BEST_MOVE) ?: currentPayload.bestMoveSan
            val eval = intent.getStringExtra(EXTRA_EVAL) ?: currentPayload.evalText
            OverlayBridge.updatePayload {
                it.copy(visible = true, bestMoveSan = move, evalText = eval)
            }
        } else {
            OverlayBridge.updatePayload { it.copy(visible = true) }
        }
        return START_NOT_STICKY
    }

    private fun startObservingPayload() {
        if (collectJob != null) return
        collectJob = serviceScope.launch {
            OverlayBridge.payload.collect { p ->
                currentPayload = p
                arrowView?.updatePayload(p)
                renderPanel(p)
            }
        }
    }

    private fun dp(value: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        resources.displayMetrics
    ).toInt()

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun ensureOverlaysAttached() {
        val wm = windowManager ?: (getSystemService(Context.WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }

        if (arrowView == null) {
            val canvas = OverlayArrowCanvasView(this)
            val arrowParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            try {
                wm.addView(canvas, arrowParams)
                arrowView = canvas
            } catch (_: Throwable) {
                arrowView = null
            }
        }

        if (controllerRoot == null) {
            val root = buildControllerRoot()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(8f)
                // Place cleanly inside top URL/header zone so it stays ABOVE the chessboard
                y = dp(34f)
            }
            try {
                wm.addView(root, params)
                controllerRoot = root
                controllerParams = params
                attachDragListener(collapsedPill!!, params, onTap = { setExpanded(true) })
                attachDragListener(expandedBar!!.getChildAt(0), params, onTap = null)
                root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    publishPanelBounds()
                }
                root.post { publishPanelBounds() }
            } catch (_: Throwable) {
                controllerRoot = null
                controllerParams = null
            }
        }
    }

    private fun buildControllerRoot(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // --- Collapsed floating pill ---
        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            minimumHeight = dp(40f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB0E1624"))
                cornerRadius = dp(20f).toFloat()
                setStroke(dp(1.2f), Color.parseColor("#22E584"))
            }
            visibility = if (isExpanded) View.GONE else View.VISIBLE
        }
        val pDot = makeStatusDot()
        val pMove = TextView(this).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 12f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(6f), 0, 0, 0)
            text = "--"
        }
        val pEval = TextView(this).apply {
            setTextColor(Color.parseColor("#22E584"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setPadding(dp(6f), 0, dp(6f), 0)
            text = "0.00"
        }
        val pExpand = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            text = "▾"
        }
        pill.addView(pDot)
        pill.addView(pMove)
        pill.addView(pEval)
        pill.addView(pExpand)

        pillDot = pDot
        pillMoveText = pMove
        pillEvalText = pEval
        collapsedPill = pill

        // --- Ultra-compact single-row top controller strip (never covers rank 8!) ---
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE0E1624"))
                cornerRadius = dp(14f).toFloat()
                setStroke(dp(1.2f), Color.parseColor("#334155"))
            }
            visibility = if (isExpanded) View.VISIBLE else View.GONE
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Draggable status + move handle
        val handle = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), dp(2f), dp(6f), dp(2f))
        }
        val grip = TextView(this).apply {
            setTextColor(Color.parseColor("#64748B"))
            textSize = 13f
            text = "⋮⋮"
            setPadding(0, 0, dp(4f), 0)
        }
        val hDot = makeStatusDot()
        val hMove = TextView(this).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 12f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(5f), 0, 0, 0)
            text = "--"
        }
        val hEval = TextView(this).apply {
            setTextColor(Color.parseColor("#22E584"))
            textSize = 10.5f
            typeface = Typeface.MONOSPACE
            setPadding(dp(4f), 0, dp(2f), 0)
            text = "0.0"
        }
        handle.addView(grip)
        handle.addView(hDot)
        handle.addView(hMove)
        handle.addView(hEval)

        val bPause = makeIconButton("⏸", "#FACC15", "#1E293B") {
            val action = if (currentPayload.isPaused) ScreenCaptureService.ACTION_RESUME else ScreenCaptureService.ACTION_PAUSE
            ScreenCaptureService.sendAction(this, action)
        }
        val bResync = makeIconButton("↻", "#E2E8F0", "#1E293B") {
            ScreenCaptureService.sendAction(this, ScreenCaptureService.ACTION_RESYNC)
        }
        val bArrow = makeIconButton("↗", "#22E584", "#0C291C") {
            OverlayBridge.emitCommand(OverlayActionCommand.TOGGLE_ARROW)
        }
        val bBox = makeIconButton("□", "#38BDF8", "#102536") {
            OverlayBridge.emitCommand(OverlayActionCommand.TOGGLE_BOX)
        }
        val bApp = makeIconButton("⌂", "#CBD5E1", "#1E293B") {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(openIntent)
        }
        val bStop = makeIconButton("✕", "#F87171", "#331418") {
            OverlayBridge.emitCommand(OverlayActionCommand.STOP_ALL)
            ScreenCaptureService.sendAction(this, ScreenCaptureService.ACTION_STOP)
            removeAllOverlays()
            stopSelf()
        }
        val bCollapse = makeIconButton("—", "#94A3B8", "#1E293B") {
            setExpanded(false)
        }

        row.addView(handle)
        row.addView(bPause, iconLp())
        row.addView(bResync, iconLp())
        row.addView(bArrow, iconLp())
        row.addView(bBox, iconLp())
        row.addView(bApp, iconLp())
        row.addView(bStop, iconLp())
        row.addView(bCollapse, iconLp(endMarginDp = 0f))

        // Slim secondary line (only shown when warning/invalid/paused so bar stays ultra-thin when healthy!)
        val statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 9.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(6f), dp(2f), dp(6f), dp(1f))
            visibility = View.GONE
        }

        container.addView(row)
        container.addView(statusText)

        panelDot = hDot
        panelMoveText = hMove
        panelEvalText = hEval
        panelStatusText = statusText
        btnPauseResume = bPause
        btnArrowToggle = bArrow
        btnBoxToggle = bBox
        expandedBar = container

        root.addView(pill)
        root.addView(container)
        return root
    }

    private fun makeStatusDot(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(8f), dp(8f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#22E584"))
        }
    }

    private fun makeIconButton(glyph: String, textHex: String, bgHex: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = glyph
            setTextColor(Color.parseColor(textHex))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(34f)
            minHeight = dp(34f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(9f).toFloat()
                setStroke(dp(0.8f), Color.parseColor("#334155"))
            }
            setOnClickListener { onClick() }
        }

    private fun iconLp(endMarginDp: Float = 3f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(dp(34f), dp(34f)).apply {
            marginEnd = dp(endMarginDp)
        }

    private fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        collapsedPill?.visibility = if (expanded) View.GONE else View.VISIBLE
        expandedBar?.visibility = if (expanded) View.VISIBLE else View.GONE
        val p = controllerParams ?: return
        val root = controllerRoot ?: return
        try {
            windowManager?.updateViewLayout(root, p)
            root.post { publishPanelBounds() }
        } catch (_: Throwable) {
        }
    }

    private fun publishPanelBounds() {
        val root = controllerRoot ?: run {
            OverlayBridge.panelScreenRect = null
            return
        }
        if (root.width <= 0 || root.height <= 0) return
        val loc = IntArray(2)
        root.getLocationOnScreen(loc)
        OverlayBridge.panelScreenRect = OverlayBoardRect(
            left = loc[0].toFloat(),
            top = loc[1].toFloat(),
            right = (loc[0] + root.width).toFloat(),
            bottom = (loc[1] + root.height).toFloat()
        )
    }

    private fun renderPanel(p: OverlayPayload) {
        val dotColor = when {
            p.fairPlayActive -> Color.parseColor("#FACC15")
            p.isPaused -> Color.parseColor("#FACC15")
            p.isCapturing && p.positionValid -> Color.parseColor("#22E584")
            p.isCapturing && !p.positionValid -> Color.parseColor("#F87171")
            else -> Color.parseColor("#94A3B8")
        }
        (pillDot?.background as? GradientDrawable)?.setColor(dotColor)
        (panelDot?.background as? GradientDrawable)?.setColor(dotColor)

        val moveDisplay = if (p.fairPlayActive) "GUARD" else p.bestMoveSan
        val evalDisplay = if (p.fairPlayActive) "" else p.evalText
        pillMoveText?.text = moveDisplay
        pillEvalText?.text = evalDisplay
        panelMoveText?.text = moveDisplay
        panelEvalText?.text = evalDisplay

        val showWarning = p.fairPlayActive || p.isPaused || (p.isCapturing && !p.positionValid)
        panelStatusText?.visibility = if (showWarning) View.VISIBLE else View.GONE
        if (showWarning) {
            panelStatusText?.text = when {
                p.fairPlayActive -> "Fair-Play Guard ON — arrows hidden"
                p.isPaused -> "Paused — arrows hidden"
                else -> p.statusLine
            }
        }

        btnPauseResume?.text = if (p.isPaused) "▶" else "⏸"
        btnPauseResume?.setTextColor(Color.parseColor(if (p.isPaused) "#22E584" else "#FACC15"))

        val arrowOn = p.arrowEnabled && !p.fairPlayActive
        btnArrowToggle?.setTextColor(Color.parseColor(if (arrowOn) "#22E584" else "#64748B"))
        (btnArrowToggle?.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (arrowOn) "#0C291C" else "#1E293B")
        )

        btnBoxToggle?.setTextColor(Color.parseColor(if (p.showBoardBox) "#38BDF8" else "#64748B"))
        (btnBoxToggle?.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (p.showBoardBox) "#102536" else "#1E293B")
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(handle: View, params: WindowManager.LayoutParams, onTap: (() -> Unit)?) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        handle.setOnTouchListener { _, event ->
            val root = controllerRoot ?: return@setOnTouchListener false
            val (screenW, screenH) = readScreenBounds()
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = (initialX + dx).coerceIn(0, (screenW - root.width).coerceAtLeast(0))
                    params.y = (initialY + dy).coerceIn(dp(12f), (screenH - root.height - dp(12f)).coerceAtLeast(dp(12f)))
                    try {
                        windowManager?.updateViewLayout(root, params)
                        publishPanelBounds()
                    } catch (_: Throwable) {
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap?.invoke()
                    publishPanelBounds()
                    true
                }

                else -> false
            }
        }
    }

    private fun readScreenBounds(): Pair<Int, Int> {
        val wm = windowManager ?: return 1080 to 2400
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun removeAllOverlays() {
        OverlayBridge.panelScreenRect = null
        val wm = windowManager
        arrowView?.let {
            try { wm?.removeView(it) } catch (_: Throwable) {}
        }
        arrowView = null

        controllerRoot?.let {
            try { wm?.removeView(it) } catch (_: Throwable) {}
        }
        controllerRoot = null
        controllerParams = null
    }

    override fun onDestroy() {
        collectJob?.cancel()
        collectJob = null
        serviceScope.cancel()
        removeAllOverlays()
        super.onDestroy()
    }

    companion object {
        const val ACTION_UPDATE = "com.example.chess.analyzer.OVERLAY_UPDATE"
        const val ACTION_HIDE = "com.example.chess.analyzer.OVERLAY_HIDE"
        const val EXTRA_BEST_MOVE = "extra_best_move"
        const val EXTRA_EVAL = "extra_eval"

        fun showOrUpdate(context: Context, bestMoveSan: String, evalText: String) {
            if (!Settings.canDrawOverlays(context)) return
            context.startService(
                Intent(context, OverlayArrowService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_BEST_MOVE, bestMoveSan)
                    putExtra(EXTRA_EVAL, evalText)
                }
            )
        }

        fun hide(context: Context) {
            context.startService(
                Intent(context, OverlayArrowService::class.java).apply {
                    action = ACTION_HIDE
                }
            )
        }
    }
}
