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
 * 2) Draggable floating controller panel (collapsible to a compact pill) with
 *    Pause/Resume, Resync, Arrow ON/OFF, Box ON/OFF, Open App, and Stop actions.
 */
class OverlayArrowService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    private var windowManager: WindowManager? = null
    private var arrowView: OverlayArrowCanvasView? = null
    private var controllerRoot: LinearLayout? = null
    private var controllerParams: WindowManager.LayoutParams? = null

    // Panel subviews
    private var collapsedPill: LinearLayout? = null
    private var expandedPanel: LinearLayout? = null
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
                x = dp(12f)
                y = dp(96f)
            }
            try {
                wm.addView(root, params)
                controllerRoot = root
                controllerParams = params
                attachDragListener(collapsedPill!!, params, onTap = { setExpanded(true) })
                attachDragListener(expandedPanel!!.getChildAt(0), params, onTap = null)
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
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
            minimumHeight = dp(48f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB0E1624"))
                cornerRadius = dp(24f).toFloat()
                setStroke(dp(1.2f), Color.parseColor("#22E584"))
            }
            visibility = if (isExpanded) View.GONE else View.VISIBLE
        }
        val pDot = makeStatusDot()
        val pMove = TextView(this).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 13f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(8f), 0, 0, 0)
            text = "BEST: --"
        }
        val pEval = TextView(this).apply {
            setTextColor(Color.parseColor("#22E584"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(dp(8f), 0, dp(8f), 0)
            text = "0.00"
        }
        val pExpand = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 14f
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

        // --- Expanded floating controller panel ---
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(8f), dp(10f), dp(10f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE0E1624"))
                cornerRadius = dp(16f).toFloat()
                setStroke(dp(1.2f), Color.parseColor("#334155"))
            }
            visibility = if (isExpanded) View.VISIBLE else View.GONE
        }

        // Row 0: Draggable header grip + status + best move + collapse
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(40f)
            setPadding(dp(2f), 0, dp(2f), dp(4f))
        }
        val grip = TextView(this).apply {
            setTextColor(Color.parseColor("#64748B"))
            textSize = 15f
            text = "⋮⋮"
            setPadding(0, 0, dp(6f), 0)
        }
        val hDot = makeStatusDot()
        val hTitle = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6f), 0, dp(8f), 0)
            text = "ARENA"
        }
        val hMove = TextView(this).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 13f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            text = "--"
        }
        val hEval = TextView(this).apply {
            setTextColor(Color.parseColor("#22E584"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(dp(6f), 0, dp(8f), 0)
            text = "0.00"
        }
        val btnCollapse = makeMiniHeaderButton("—") {
            setExpanded(false)
        }
        header.addView(grip)
        header.addView(hDot)
        header.addView(hTitle)
        header.addView(hMove)
        header.addView(hEval)
        header.addView(btnCollapse)

        // Row 1: Compact live status line
        val statusText = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10.5f
            setPadding(dp(4f), 0, dp(4f), dp(6f))
            text = "Ready — share screen to track"
        }

        // Row 2: Action buttons row 1 (Pause/Resume, Resync, Arrow)
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val bPause = makeActionChip("Pause", "#FACC15", "#1E293B") {
            val action = if (currentPayload.isPaused) ScreenCaptureService.ACTION_RESUME else ScreenCaptureService.ACTION_PAUSE
            ScreenCaptureService.sendAction(this, action)
        }
        val bResync = makeActionChip("Resync", "#E2E8F0", "#1E293B") {
            ScreenCaptureService.sendAction(this, ScreenCaptureService.ACTION_RESYNC)
        }
        val bArrow = makeActionChip("Arrow", "#22E584", "#0C291C") {
            OverlayBridge.emitCommand(OverlayActionCommand.TOGGLE_ARROW)
        }
        row1.addView(bPause, chipLayoutParams(endMarginDp = 5f))
        row1.addView(bResync, chipLayoutParams(endMarginDp = 5f))
        row1.addView(bArrow, chipLayoutParams(endMarginDp = 0f))

        // Row 3: Action buttons row 2 (Box, App, Stop)
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5f), 0, 0)
        }
        val bBox = makeActionChip("Box", "#94A3B8", "#1E293B") {
            OverlayBridge.emitCommand(OverlayActionCommand.TOGGLE_BOX)
        }
        val bApp = makeActionChip("App", "#38BDF8", "#102536") {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(openIntent)
        }
        val bStop = makeActionChip("Stop", "#F87171", "#331418") {
            OverlayBridge.emitCommand(OverlayActionCommand.STOP_ALL)
            ScreenCaptureService.sendAction(this, ScreenCaptureService.ACTION_STOP)
            removeAllOverlays()
            stopSelf()
        }
        row2.addView(bBox, chipLayoutParams(endMarginDp = 5f))
        row2.addView(bApp, chipLayoutParams(endMarginDp = 5f))
        row2.addView(bStop, chipLayoutParams(endMarginDp = 0f))

        panel.addView(header)
        panel.addView(statusText)
        panel.addView(row1)
        panel.addView(row2)

        panelDot = hDot
        panelMoveText = hMove
        panelEvalText = hEval
        panelStatusText = statusText
        btnPauseResume = bPause
        btnArrowToggle = bArrow
        btnBoxToggle = bBox
        expandedPanel = panel

        root.addView(pill)
        root.addView(panel)
        return root
    }

    private fun makeStatusDot(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(9f), dp(9f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#22E584"))
        }
    }

    private fun makeMiniHeaderButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#CBD5E1"))
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minWidth = dp(40f)
        minHeight = dp(40f)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#1E293B"))
            cornerRadius = dp(10f).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun makeActionChip(label: String, textHex: String, bgHex: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(58f)
            minHeight = dp(40f)
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10f).toFloat()
                setStroke(dp(1f), Color.parseColor("#334155"))
            }
            setOnClickListener { onClick() }
        }

    private fun chipLayoutParams(endMarginDp: Float): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(endMarginDp)
        }

    private fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        collapsedPill?.visibility = if (expanded) View.GONE else View.VISIBLE
        expandedPanel?.visibility = if (expanded) View.VISIBLE else View.GONE
        val p = controllerParams ?: return
        val root = controllerRoot ?: return
        try {
            windowManager?.updateViewLayout(root, p)
        } catch (_: Throwable) {
        }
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

        val moveDisplay = if (p.fairPlayActive) "HIDDEN" else p.bestMoveSan
        val evalDisplay = if (p.fairPlayActive) "GUARD" else p.evalText
        pillMoveText?.text = if (p.fairPlayActive) "GUARD ON" else "BEST: $moveDisplay"
        pillEvalText?.text = if (p.fairPlayActive) "" else evalDisplay
        panelMoveText?.text = moveDisplay
        panelEvalText?.text = evalDisplay
        panelStatusText?.text = when {
            p.fairPlayActive -> "Fair-Play Guard ON — arrows & eval hidden"
            p.isPaused -> "Capture paused — arrows hidden"
            else -> p.statusLine
        }

        btnPauseResume?.text = if (p.isPaused) "Resume" else "Pause"
        btnPauseResume?.setTextColor(Color.parseColor(if (p.isPaused) "#22E584" else "#FACC15"))

        val arrowOn = p.arrowEnabled && !p.fairPlayActive
        btnArrowToggle?.text = if (arrowOn) "Arrow ON" else "Arrow OFF"
        btnArrowToggle?.setTextColor(Color.parseColor(if (arrowOn) "#22E584" else "#94A3B8"))
        (btnArrowToggle?.background as? GradientDrawable)?.setColor(
            Color.parseColor(if (arrowOn) "#0C291C" else "#1E293B")
        )

        btnBoxToggle?.text = if (p.showBoardBox) "Box ON" else "Box OFF"
        btnBoxToggle?.setTextColor(Color.parseColor(if (p.showBoardBox) "#38BDF8" else "#94A3B8"))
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
                    params.y = (initialY + dy).coerceIn(dp(20f), (screenH - root.height - dp(20f)).coerceAtLeast(dp(20f)))
                    try {
                        windowManager?.updateViewLayout(root, params)
                    } catch (_: Throwable) {
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap?.invoke()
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
