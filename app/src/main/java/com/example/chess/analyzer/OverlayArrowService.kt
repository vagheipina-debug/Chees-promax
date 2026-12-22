package com.example.chess.analyzer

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
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Optional, explicitly authorized non-interactive floating badge showing best move SAN & eval
 * when SYSTEM_ALERT_WINDOW permission is granted. Automatically refuses to run without consent.
 */
class OverlayArrowService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var moveLabel: TextView? = null
    private var evalLabel: TextView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_HIDE) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }

        ensureOverlayAttached()
        val move = intent?.getStringExtra(EXTRA_BEST_MOVE) ?: "--"
        val eval = intent?.getStringExtra(EXTRA_EVAL) ?: "0.00"
        moveLabel?.text = "BEST: $move"
        evalLabel?.text = eval
        return START_NOT_STICKY
    }

    private fun ensureOverlayAttached() {
        if (rootView != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#E6131B2B"))
            cornerRadius = 28f
            setStroke(3, Color.parseColor("#22E584"))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(28, 14, 28, 14)
            background = bg
        }

        val mLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            text = "BEST: --"
        }
        val eLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#22E584"))
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setPadding(18, 0, 0, 0)
            text = "0.00"
        }
        container.addView(mLabel)
        container.addView(eLabel)
        rootView = container
        moveLabel = mLabel
        evalLabel = eLabel

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
        }

        try {
            wm.addView(container, params)
        } catch (_: Throwable) {
            rootView = null
        }
    }

    private fun removeOverlay() {
        val v = rootView ?: return
        try {
            windowManager?.removeView(v)
        } catch (_: Throwable) {
        }
        rootView = null
    }

    override fun onDestroy() {
        removeOverlay()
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
