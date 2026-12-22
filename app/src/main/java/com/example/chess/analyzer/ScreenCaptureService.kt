package com.example.chess.analyzer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import com.example.MainActivity
import com.example.R

/**
 * Foreground MediaProjection service for offline screen chessboard detection.
 * - Requires explicit Android user consent from MediaProjectionManager.createScreenCaptureIntent().
 * - Processes frames locally in memory and immediately recycles bitmaps (zero disk/network storage).
 * - Supports Start, Pause, Resume, Stop and gracefully handles OS stop/revocation callbacks.
 */
class ScreenCaptureService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null

    @Volatile
    private var isPaused = false
    private var lastProcessedMs = 0L
    private var lastFingerprint: Long? = null
    private var frameCount = 0L
    private var lastRawDetection: DetectedBoardResult? = null
    private var realScreenWidth = 1080
    private var realScreenHeight = 2400
    private val stabilityTracker = BoardStabilityTracker(requiredStableFrames = 2, confirmationTimeoutMs = 3_500L)

    private val timeoutCheckRunnable = object : Runnable {
        override fun run() {
            if (!isPaused && mediaProjection != null) {
                val now = System.currentTimeMillis()
                val timedOut = stabilityTracker.checkTimeout(now)
                if (timedOut != null) {
                    ScreenCaptureBridge.update { cur ->
                        cur.copy(
                            isStable = true,
                            pendingChangeFrames = 0,
                            trackingStatus = TrackingStatus.RESYNC_REQUIRED,
                            errorMessage = "Frame stream paused — switch back to shared app or tap Resync.",
                            lastUpdatedMs = now
                        )
                    }
                } else if (lastProcessedMs > 0L && (now - lastProcessedMs) > 6_000L && lastRawDetection != null) {
                    // Single-app sharing freezes VirtualDisplay while user views Chess Arena
                    ScreenCaptureBridge.update { cur ->
                        if (cur.trackingStatus == TrackingStatus.WAITING_STABLE) {
                            cur.copy(
                                isStable = true,
                                pendingChangeFrames = 0,
                                trackingStatus = TrackingStatus.RESYNC_REQUIRED,
                                errorMessage = "Shared app paused in background — return to it to update."
                            )
                        } else cur
                    }
                }
            }
            workerHandler?.postDelayed(this, 1_200L)
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by user or system")
            ScreenCaptureBridge.update {
                it.copy(
                    status = CaptureServiceStatus.INTERRUPTED,
                    errorMessage = "Screen sharing ended by system or user."
                )
            }
            cleanupResources()
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                @Suppress("DEPRECATION")
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_DATA)
                }
                if (data == null || resultCode == 0) {
                    ScreenCaptureBridge.update {
                        it.copy(
                            status = CaptureServiceStatus.ERROR,
                            errorMessage = "Screen capture permission token was missing."
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteToForeground()
                startProjection(resultCode, data)
            }

            ACTION_PAUSE -> {
                isPaused = true
                ScreenCaptureBridge.update { it.copy(status = CaptureServiceStatus.PAUSED) }
            }

            ACTION_RESUME -> {
                isPaused = false
                ScreenCaptureBridge.update { it.copy(status = CaptureServiceStatus.CAPTURING) }
            }

            ACTION_RESYNC -> {
                lastFingerprint = null
                stabilityTracker.reset()
                val cached = lastRawDetection
                if (cached != null && cached.detected) {
                    ScreenCaptureBridge.update {
                        it.copy(
                            lastDetection = cached,
                            isStable = true,
                            pendingChangeFrames = 0,
                            trackingStatus = TrackingStatus.CONFIRMED,
                            errorMessage = if (cached.validation?.isValid == false) {
                                cached.statusMessage
                            } else {
                                "Resynced from latest frame — open shared app to stream new moves."
                            },
                            lastUpdatedMs = System.currentTimeMillis()
                        )
                    }
                } else {
                    ScreenCaptureBridge.update {
                        it.copy(
                            isStable = true,
                            pendingChangeFrames = 0,
                            trackingStatus = TrackingStatus.RESYNC_REQUIRED,
                            errorMessage = "Waiting for next frame from shared app…",
                            lastUpdatedMs = System.currentTimeMillis()
                        )
                    }
                }
            }

            ACTION_STOP -> {
                cleanupResources()
                ScreenCaptureBridge.update {
                    it.copy(
                        status = CaptureServiceStatus.IDLE,
                        trackingStatus = TrackingStatus.IDLE,
                        errorMessage = null,
                        isStable = true,
                        pendingChangeFrames = 0
                    )
                }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Chess Arena Screen Analyzer")
            .setContentText("Local offline board recognition active. Nothing is uploaded.")
            .setContentIntent(openAppIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Stop",
                    stopIntent
                ).build()
            )
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startProjection(resultCode: Int, data: Intent) {
        cleanupResources()
        isPaused = false
        lastFingerprint = null
        lastRawDetection = null
        stabilityTracker.reset()
        frameCount = 0L

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            mpm.getMediaProjection(resultCode, data)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to obtain MediaProjection", t)
            null
        }
        if (projection == null) {
            ScreenCaptureBridge.update {
                it.copy(
                    status = CaptureServiceStatus.ERROR,
                    errorMessage = "Could not start MediaProjection session."
                )
            }
            stopSelf()
            return
        }

        mediaProjection = projection
        workerThread = HandlerThread("ChessVisionCapture").apply { start() }
        workerHandler = Handler(workerThread!!.looper)
        projection.registerCallback(projectionCallback, workerHandler)

        val dm = DisplayMetrics()
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        realScreenWidth = dm.widthPixels.coerceAtLeast(1)
        realScreenHeight = dm.heightPixels.coerceAtLeast(1)

        // Downscale capture resolution to ~540px wide for fast CPU-friendly offline CV
        val scale = (540f / realScreenWidth.toFloat()).coerceAtMost(1f)
        val capW = (realScreenWidth * scale).toInt().coerceAtLeast(240)
        val capH = (realScreenHeight * scale).toInt().coerceAtLeast(320)
        val densityDpi = dm.densityDpi

        val reader = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ r ->
            processIncomingFrame(r)
        }, workerHandler)

        virtualDisplay = projection.createVirtualDisplay(
            "ChessArenaAnalyzerDisplay",
            capW,
            capH,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            workerHandler
        )

        ScreenCaptureBridge.update {
            it.copy(
                status = CaptureServiceStatus.CAPTURING,
                trackingStatus = TrackingStatus.ACTIVE,
                errorMessage = null,
                lastUpdatedMs = System.currentTimeMillis()
            )
        }
        workerHandler?.postDelayed(timeoutCheckRunnable, 1_200L)
    }

    private fun processIncomingFrame(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Throwable) {
            null
        } ?: return

        try {
            val now = System.currentTimeMillis()
            // Battery-saving throttle: process at most ~1 frame every 950ms and skip while paused
            if (isPaused || (now - lastProcessedMs) < FRAME_THROTTLE_MS) {
                return
            }
            // Don't scan Chess Bot Arena's own preview board & arrows when user switches back
            if (ScreenCaptureBridge.isSelfAppForeground) {
                return
            }
            lastProcessedMs = now

            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val rawBmp = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            rawBmp.copyPixelsFromBuffer(buffer)
            val cropped = if (rawPaddingOrNeedsCrop(rawBmp.width, image.width)) {
                Bitmap.createBitmap(rawBmp, 0, 0, image.width, image.height).also { rawBmp.recycle() }
            } else {
                rawBmp
            }

            // Convert the floating controller panel's screen rect to cropped-bitmap coordinates
            val maskRect = OverlayBridge.panelScreenRect?.let { pr ->
                val sx = cropped.width.toFloat() / realScreenWidth.coerceAtLeast(1)
                val sy = cropped.height.toFloat() / realScreenHeight.coerceAtLeast(1)
                val pad = 4
                BoardBounds(
                    left = (pr.left * sx).toInt().coerceIn(0, cropped.width - 1) - pad,
                    top = (pr.top * sy).toInt().coerceIn(0, cropped.height - 1) - pad,
                    right = (pr.right * sx).toInt().coerceIn(0, cropped.width - 1) + pad,
                    bottom = (pr.bottom * sy).toInt().coerceIn(0, cropped.height - 1) + pad
                )
            }

            val detection = ChessboardVisionDetector.analyzeBitmap(
                bitmap = cropped,
                lastFingerprint = null, // Always compute fingerprint so stability tracker sees consecutive matches
                maskedRect = maskRect
            )
            if (!cropped.isRecycled) cropped.recycle()

            frameCount++
            if (detection.detected) {
                lastRawDetection = detection
            }
            val decision = if (detection.detected) {
                stabilityTracker.observe(detection.positionFingerprint, now)
            } else {
                BoardStabilityTracker.StabilityDecision(
                    shouldCommit = false,
                    isStable = false,
                    pendingFrames = 0,
                    timedOut = false,
                    trackingStatus = TrackingStatus.RESYNC_REQUIRED,
                    confirmedFingerprint = lastFingerprint
                )
            }
            if (decision.shouldCommit && detection.positionFingerprint != 0L) {
                lastFingerprint = detection.positionFingerprint
            }

            ScreenCaptureBridge.update { cur ->
                val effectiveDetection = when {
                    !detection.detected -> detection
                    decision.shouldCommit || cur.lastDetection == null -> detection
                    else -> cur.lastDetection
                }
                cur.copy(
                    status = if (isPaused) CaptureServiceStatus.PAUSED else CaptureServiceStatus.CAPTURING,
                    frameCount = frameCount,
                    lastDetection = effectiveDetection,
                    isStable = decision.isStable,
                    pendingChangeFrames = decision.pendingFrames,
                    trackingStatus = decision.trackingStatus,
                    errorMessage = if (decision.timedOut) "Position confirmed after timeout." else null,
                    lastUpdatedMs = now
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Frame processing failed", t)
        } finally {
            image.close()
        }
    }

    private fun rawPaddingOrNeedsCrop(rawW: Int, imgW: Int): Boolean = rawW != imgW

    private fun cleanupResources() {
        try {
            workerHandler?.removeCallbacks(timeoutCheckRunnable)
        } catch (_: Throwable) {
        }
        try {
            virtualDisplay?.release()
        } catch (_: Throwable) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Throwable) {
        }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Throwable) {
        }
        mediaProjection = null

        try {
            workerThread?.quitSafely()
        } catch (_: Throwable) {
        }
        workerThread = null
        workerHandler = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Screen Chess Analyzer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays live offline screen-sharing status for chessboard detection."
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        cleanupResources()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "chess_arena_screen_analyzer"
        private const val NOTIFICATION_ID = 4401
        private const val FRAME_THROTTLE_MS = 950L

        const val ACTION_START = "com.example.chess.analyzer.ACTION_START"
        const val ACTION_PAUSE = "com.example.chess.analyzer.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.chess.analyzer.ACTION_RESUME"
        const val ACTION_RESYNC = "com.example.chess.analyzer.ACTION_RESYNC"
        const val ACTION_STOP = "com.example.chess.analyzer.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_data"

        fun sendAction(context: Context, action: String) {
            context.startService(Intent(context, ScreenCaptureService::class.java).apply { this.action = action })
        }
    }
}
