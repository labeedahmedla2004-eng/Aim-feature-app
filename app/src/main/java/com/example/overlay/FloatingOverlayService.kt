package com.example.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VanguardDatabase
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.telemetry.FpsMeter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Harmless, user-triggered WindowManager gaming-mode training HUD overlay.
 * Displays:
 *  1) Draggable floating training HUD (timer, local stats, crosshair placement & practice cues)
 *  2) Optional pass-through centered custom crosshair visual reference (FLAG_NOT_TOUCHABLE)
 * Strictly isolated: never reads, inspects, or modifies any other app or game.
 */
class FloatingOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    private var hudView: View? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var reticleView: PassThroughReticleView? = null
    private var reticleParams: WindowManager.LayoutParams? = null

    private var timerText: TextView? = null
    private var fpsText: TextView? = null
    private var statsText: TextView? = null
    private var crosshairCueText: TextView? = null
    private var practiceCueText: TextView? = null
    private var reticleToggleChip: TextView? = null
    private var bodyContainer: LinearLayout? = null

    private var showTimer = true
    private var showStats = true
    private var showCrosshairCue = true
    private var showPracticeCue = true
    private var showCenterReticle = true
    private var showFps = true
    private var isCollapsed = false
    private var startMillis = System.currentTimeMillis()
    private var currentCrosshairConfig = CrosshairConfig()

    private val fpsMeter by lazy {
        FpsMeter(context = this, windowMillis = 600L) { t ->
            fpsText?.apply {
                val dropTag = if (t.droppedFrames > 0) " • ${t.droppedFrames} drop" else ""
                val ramTag = if (t.freeRamPercent > 0) " • RAM ${t.freeRamPercent}%" else ""
                text = String.format(
                    "%dHz • %d FPS (%.1fms)%s%s",
                    t.displayRefreshHz,
                    t.measuredFps,
                    t.avgFrameTimeMs,
                    dropTag,
                    ramTag
                )
                val color = when {
                    t.droppedFrames >= 3 || t.measuredFps < 38 -> Color.rgb(255, 59, 92)
                    t.droppedFrames > 0 || t.measuredFps < (t.displayRefreshHz * 0.85f) -> Color.rgb(255, 145, 0)
                    else -> Color.rgb(0, 230, 118)
                }
                setTextColor(color)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val crosshairCues = listOf(
        "Crosshair: Keep at head-height corners",
        "Crosshair: Pre-aim common peek edges",
        "Crosshair: Avoid looking at the floor",
        "Crosshair: Lead moving angles smoothly"
    )
    private val practiceCues = listOf(
        "Cue: Breathe & relax grip tension",
        "Cue: Burst 4–5 shots, reset bloom",
        "Cue: Confirm center dot before tap",
        "Cue: Smooth glide > frantic flicks"
    )

    private val tickRunnable = object : Runnable {
        override fun run() {
            val elapsedSec = ((System.currentTimeMillis() - startMillis) / 1000L).toInt()
            val mins = elapsedSec / 60
            val secs = elapsedSec % 60
            timerText?.text = String.format("HUD TIMER  %02d:%02d", mins, secs)

            val cueIdx = (elapsedSec / 8) % crosshairCues.size
            crosshairCueText?.text = crosshairCues[cueIdx]
            practiceCueText?.text = practiceCues[cueIdx]

            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopOverlayAndService()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                if (hudView != null && Settings.canDrawOverlays(this)) {
                    loadInitialConfigAndShow()
                }
                return START_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundNotification()
        loadInitialConfigAndShow()
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, FloatingOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Vanguard Display HUD Active")
            .setContentText("Visual crosshair & training cues overlay active. Tap to open app.")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Hide Overlay", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun loadInitialConfigAndShow() {
        serviceScope.launch {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val prefs = prefsRepo.preferencesFlow.first()
            showTimer = prefs.overlayShowTimer
            showStats = prefs.overlayShowStats
            showCrosshairCue = prefs.overlayShowCrosshairCue
            showPracticeCue = prefs.overlayShowPracticeCue
            showCenterReticle = prefs.overlayShowCenterReticle
            showFps = prefs.overlayShowFps
            currentCrosshairConfig = prefs.crosshairConfig

            val recentSessions = VanguardDatabase.getInstance(applicationContext)
                .vanguardDao()
                .observeRecentSessions(5)
                .first()

            val statsSummary = if (recentSessions.isEmpty()) {
                "Stats: Ready for 1st drill • Streak ${prefs.currentStreakDays}d"
            } else {
                val avgAcc = recentSessions.map { it.accuracyPercent }.average().toInt()
                val avgReact = recentSessions.map { it.avgReactionMs }.filter { it > 0 }.let {
                    if (it.isEmpty()) 0 else it.average().toInt()
                }
                if (avgReact > 0) {
                    "Stats: ${avgAcc}% Acc • ${avgReact}ms • ${prefs.currentStreakDays}d Streak"
                } else {
                    "Stats: ${avgAcc}% Acc • ${prefs.sessionsCompletedToday}/${prefs.dailyGoalSessions} Today"
                }
            }

            if (hudView == null) {
                createHudOverlayView(statsSummary)
                startMillis = System.currentTimeMillis()
                handler.removeCallbacks(tickRunnable)
                handler.post(tickRunnable)
            } else {
                statsText?.text = statsSummary
                applyVisibilityFlags()
            }

            if (showFps) fpsMeter.start() else fpsMeter.stop()
            syncCenterReticleOverlay()
            prefsRepo.setOverlayActive(true)
        }
    }

    private fun syncCenterReticleOverlay() {
        if (!showCenterReticle) {
            reticleView?.let {
                try {
                    windowManager.removeView(it)
                } catch (_: IllegalArgumentException) {
                }
            }
            reticleView = null
            reticleParams = null
            reticleToggleChip?.text = " ◎ OFF "
            reticleToggleChip?.setTextColor(Color.rgb(148, 163, 184))
            return
        }

        reticleToggleChip?.text = " ◎ ON "
        reticleToggleChip?.setTextColor(Color.rgb(0, 230, 118))

        val existing = reticleView
        if (existing != null) {
            existing.updateConfig(currentCrosshairConfig)
            return
        }

        val density = resources.displayMetrics.density
        val sizePx = (72 * density).toInt()
        val view = PassThroughReticleView(this, currentCrosshairConfig)
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        reticleView = view
        reticleParams = params
        windowManager.addView(view, params)
    }

    private fun createHudOverlayView(initialStats: String) {
        val density = resources.displayMetrics.density
        val padH = (12 * density).toInt()
        val padV = (10 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 14, 20, 30))
                cornerRadius = 14f * density
                setStroke((1.5f * density).toInt(), Color.argb(180, 0, 229, 255))
            }
        }

        // Draggable Header Row
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(this).apply {
            text = "VANGUARD HUD"
            setTextColor(Color.rgb(0, 229, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val reticleBtn = TextView(this).apply {
            text = if (showCenterReticle) " ◎ ON " else " ◎ OFF "
            setTextColor(if (showCenterReticle) Color.rgb(0, 230, 118) else Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
            setOnClickListener {
                showCenterReticle = !showCenterReticle
                syncCenterReticleOverlay()
                serviceScope.launch {
                    UserPreferencesRepository(applicationContext).updateOverlayFields(
                        showTimer = showTimer,
                        showStats = showStats,
                        showCrosshairCue = showCrosshairCue,
                        showPracticeCue = showPracticeCue,
                        showCenterReticle = showCenterReticle,
                        showFps = showFps
                    )
                }
            }
        }

        val collapseBtn = TextView(this).apply {
            text = " — "
            setTextColor(Color.rgb(148, 163, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
            setOnClickListener {
                isCollapsed = !isCollapsed
                bodyContainer?.visibility = if (isCollapsed) View.GONE else View.VISIBLE
                text = if (isCollapsed) " + " else " — "
            }
        }

        val closeBtn = TextView(this).apply {
            text = " ✕ "
            setTextColor(Color.rgb(255, 145, 0))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding((6 * density).toInt(), (2 * density).toInt(), (4 * density).toInt(), (2 * density).toInt())
            setOnClickListener { stopOverlayAndService() }
        }

        header.addView(titleView)
        header.addView(reticleBtn)
        header.addView(collapseBtn)
        header.addView(closeBtn)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (6 * density).toInt(), 0, 0)
        }

        val tView = TextView(this).apply {
            text = "HUD TIMER  00:00"
            setTextColor(Color.rgb(241, 245, 249))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
        }

        val fView = TextView(this).apply {
            text = "Measuring Display Hz & Frame Pace..."
            setTextColor(Color.rgb(0, 230, 118))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, (3 * density).toInt(), 0, 0)
        }

        val sView = TextView(this).apply {
            text = initialStats
            setTextColor(Color.rgb(0, 230, 118))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, (3 * density).toInt(), 0, 0)
        }

        val cView = TextView(this).apply {
            text = crosshairCues[0]
            setTextColor(Color.rgb(0, 229, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, (4 * density).toInt(), 0, 0)
        }

        val pView = TextView(this).apply {
            text = practiceCues[0]
            setTextColor(Color.rgb(255, 145, 0))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, (2 * density).toInt(), 0, 0)
        }

        body.addView(tView)
        body.addView(fView)
        body.addView(sView)
        body.addView(cView)
        body.addView(pView)

        root.addView(header)
        root.addView(body)

        timerText = tView
        fpsText = fView
        statsText = sView
        crosshairCueText = cView
        practiceCueText = pView
        reticleToggleChip = reticleBtn
        bodyContainer = body
        applyVisibilityFlags()

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            (270 * density).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (20 * density).toInt()
            y = (96 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f

        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchStartX).toInt()
                    params.y = initialY + (event.rawY - touchStartY).toInt()
                    windowManager.updateViewLayout(root, params)
                    true
                }
                else -> false
            }
        }

        hudView = root
        hudParams = params
        windowManager.addView(root, params)
    }

    private fun applyVisibilityFlags() {
        timerText?.visibility = if (showTimer) View.VISIBLE else View.GONE
        fpsText?.visibility = if (showFps) View.VISIBLE else View.GONE
        statsText?.visibility = if (showStats) View.VISIBLE else View.GONE
        crosshairCueText?.visibility = if (showCrosshairCue) View.VISIBLE else View.GONE
        practiceCueText?.visibility = if (showPracticeCue) View.VISIBLE else View.GONE
    }

    private fun stopOverlayAndService() {
        serviceScope.launch {
            UserPreferencesRepository(applicationContext).setOverlayActive(false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        fpsMeter.stop()
        handler.removeCallbacks(tickRunnable)
        hudView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        reticleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        hudView = null
        reticleView = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.overlay_notification_channel_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "vanguard_overlay_channel"
        const val NOTIFICATION_ID = 4001
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val ACTION_REFRESH = "com.example.overlay.ACTION_REFRESH"

        fun start(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun refreshIfRunning(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_REFRESH
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}

/**
 * Pass-through static visual crosshair view rendered at display center using the user's CrosshairConfig.
 */
private class PassThroughReticleView(
    context: Context,
    private var config: CrosshairConfig
) : View(context) {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val outlineFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun updateConfig(newConfig: CrosshairConfig) {
        config = newConfig
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f

        val alpha = (config.opacity.coerceIn(0.25f, 1f) * 255).toInt()
        val rgb = config.colorArgb.toInt() and 0x00FFFFFF
        val activeColor = (alpha shl 24) or rgb
        val outlineAlpha = (alpha * 0.85f).toInt()
        val outlineColor = outlineAlpha shl 24

        val thicknessPx = config.thicknessDp * density
        val outlineWidthPx = thicknessPx + 2.4f * density
        val gapPx = config.gapDp * density
        val lengthPx = config.lengthDp * density
        val dotRadiusPx = (config.centerDotSizeDp * 0.5f) * density

        strokePaint.color = activeColor
        strokePaint.strokeWidth = thicknessPx
        outlinePaint.color = outlineColor
        outlinePaint.strokeWidth = outlineWidthPx
        fillPaint.color = activeColor
        outlineFillPaint.color = outlineColor

        fun drawArm(x1: Float, y1: Float, x2: Float, y2: Float) {
            if (config.outlineEnabled) {
                canvas.drawLine(x1, y1, x2, y2, outlinePaint)
            }
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }

        when (config.style) {
            CrosshairStyle.DOT_RING -> {
                val r = (gapPx + lengthPx * 0.65f).coerceAtLeast(6f * density)
                if (config.outlineEnabled) canvas.drawCircle(cx, cy, r, outlinePaint)
                canvas.drawCircle(cx, cy, r, strokePaint)
            }
            CrosshairStyle.CLASSIC_CROSS -> {
                drawArm(cx - gapPx - lengthPx, cy, cx - gapPx, cy)
                drawArm(cx + gapPx, cy, cx + gapPx + lengthPx, cy)
                drawArm(cx, cy - gapPx - lengthPx, cx, cy - gapPx)
                drawArm(cx, cy + gapPx, cx, cy + gapPx + lengthPx)
            }
            CrosshairStyle.T_BAR -> {
                drawArm(cx - gapPx - lengthPx, cy, cx - gapPx, cy)
                drawArm(cx + gapPx, cy, cx + gapPx + lengthPx, cy)
                drawArm(cx, cy + gapPx, cx, cy + gapPx + lengthPx)
            }
            CrosshairStyle.CHEVRON_TACTICAL -> {
                val spread = gapPx + lengthPx * 0.85f
                val path = Path().apply {
                    moveTo(cx - spread, cy + spread * 0.72f)
                    lineTo(cx, cy - spread * 0.45f)
                    lineTo(cx + spread, cy + spread * 0.72f)
                }
                if (config.outlineEnabled) canvas.drawPath(path, outlinePaint)
                canvas.drawPath(path, strokePaint)
            }
            CrosshairStyle.PRECISION_DOT -> {
                if (config.gapDp > 4f) {
                    val r = gapPx + 2f * density
                    drawArm(cx - r - 3f * density, cy, cx - r, cy)
                    drawArm(cx + r, cy, cx + r + 3f * density, cy)
                }
            }
        }

        if (config.centerDotEnabled || config.style == CrosshairStyle.PRECISION_DOT) {
            if (config.outlineEnabled) {
                canvas.drawCircle(cx, cy, dotRadiusPx + 1.2f * density, outlineFillPaint)
            }
            canvas.drawCircle(cx, cy, dotRadiusPx, fillPaint)
        }
    }
}
