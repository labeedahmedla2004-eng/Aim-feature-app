package com.example.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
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
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.device.DeviceControlManager
import com.example.games.RealTimePracticeManager
import com.example.recorder.RecordedVideoStore
import com.example.recorder.ScreenRecorderMonitorState
import com.example.recorder.ScreenRecorderService
import com.example.telemetry.FpsMeter
import com.example.telemetry.PingMonitor
import com.example.telemetry.PingQuality
import com.example.telemetry.PingSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * User-controlled WindowManager monitoring HUD overlay.
 * - Minimized state: displays ONLY the circular app icon bubble (tap to expand, drag to move).
 * - Expanded state: displays customizable live telemetry (FPS/Hz, RAM, Battery/Temp, Network,
 *   Screen Cast status, Uptime) and real quick device controls (Brightness, Media Volume, DND,
 *   optional pass-through center crosshair).
 */
class FloatingOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    private var rootContainer: FrameLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var minimizedIconView: FrameLayout? = null
    private var minimizedImageView: ImageView? = null
    private var expandedPanel: LinearLayout? = null

    private var reticleView: PassThroughReticleView? = null
    private var reticleParams: WindowManager.LayoutParams? = null

    private var isClosing = false
    private var lastAppliedWidthPx: Int = Int.MIN_VALUE

    // Expanded panel text views
    private var titleText: TextView? = null
    private var timerText: TextView? = null
    private var fpsText: TextView? = null
    private var ramText: TextView? = null
    private var batteryText: TextView? = null
    private var networkText: TextView? = null
    private var pingText: TextView? = null
    private var recorderText: TextView? = null
    private var practiceText: TextView? = null
    private var quickControlsRow: LinearLayout? = null
    private var brightnessLabel: TextView? = null
    private var brightnessSeekBar: SeekBar? = null
    private var volumeLabel: TextView? = null
    private var volumeSeekBar: SeekBar? = null
    private var opacityLabel: TextView? = null
    private var opacitySeekBar: SeekBar? = null
    private var dndChip: TextView? = null
    private var reticleChip: TextView? = null
    private var shapeChip: TextView? = null
    private var recStartStopChip: TextView? = null
    private var recPauseChip: TextView? = null
    private var minimizedRingDrawable: GradientDrawable? = null
    private var expandedBgDrawable: GradientDrawable? = null

    private var isDraggingBrightness = false
    private var isDraggingVolume = false
    private var isDraggingOpacity = false

    // Customizable HUD preferences
    private var showFps = true
    private var showBattery = true
    private var showRam = true
    private var showNetwork = true
    private var showPing = true
    private var bubbleIcon = OverlayBubbleIcon.PULSE
    private var showTimer = true
    private var showQuickControls = true
    private var showRecorderTelemetry = true
    private var showCenterReticle = false
    private var compactMode = false
    private var hudOpacity = 0.92f
    private var accentColor = Color.rgb(0, 229, 255)
    private var isMinimized = false

    private var lastPingSnapshot = PingSnapshot()
    private var startMillis = System.currentTimeMillis()
    private var currentCrosshairConfig = CrosshairConfig()

    private val isLowRam: Boolean by lazy {
        DeviceControlManager.isLowRamDevice(applicationContext)
    }
    private val metricsIntervalMs: Long by lazy {
        if (isLowRam) 1800L else 1200L
    }
    private var lastRenderedPingLabel: String? = null

    private val pingMonitor by lazy {
        PingMonitor(
            probeIntervalMs = if (isLowRam) PingMonitor.LOW_END_PROBE_INTERVAL_MS else PingMonitor.DEFAULT_PROBE_INTERVAL_MS
        ) { snapshot ->
            lastPingSnapshot = snapshot
            updatePingReadout()
        }
    }

    private val fpsMeter by lazy {
        FpsMeter(context = this, windowMillis = if (isLowRam) 900L else 650L) { t ->
            fpsText?.apply {
                val dropTag = if (t.droppedFrames > 0) " • ${t.droppedFrames} drop" else ""
                text = if (compactMode) {
                    String.format("%dHz • %d FPS%s", t.displayRefreshHz, t.measuredFps, dropTag)
                } else {
                    String.format(
                        "FPS: %d / %dHz (%.1fms)%s",
                        t.measuredFps,
                        t.displayRefreshHz,
                        t.avgFrameTimeMs,
                        dropTag
                    )
                }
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
    private val monitorTickRunnable = object : Runnable {
        override fun run() {
            refreshLiveDeviceMetrics()
            handler.postDelayed(this, metricsIntervalMs)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OverlayRuntimeState.isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                stopOverlayAndService()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                if (rootContainer != null && Settings.canDrawOverlays(this)) {
                    loadConfigAndApply(applyStartMinimized = false)
                }
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MINIMIZE -> {
                if (rootContainer != null) {
                    setMinimizedState(!isMinimized)
                }
                return START_NOT_STICKY
            }
            ACTION_MINIMIZE -> {
                if (rootContainer != null && !isMinimized) {
                    setMinimizedState(true)
                }
                return START_NOT_STICKY
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForegroundNotification()
        loadConfigAndApply(applyStartMinimized = rootContainer == null)
        return START_NOT_STICKY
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
            .setContentTitle("VanguardPulse HUD Active")
            .setContentText("Tap icon bubble to expand telemetry & quick controls.")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop HUD", stopIntent)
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

    private fun loadConfigAndApply(applyStartMinimized: Boolean) {
        serviceScope.launch {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val prefs = prefsRepo.preferencesFlow.first()

            showFps = prefs.overlayShowFps
            showBattery = prefs.overlayShowBattery
            showRam = prefs.overlayShowRam
            showNetwork = prefs.overlayShowNetwork
            showPing = prefs.overlayShowPing
            bubbleIcon = OverlayBubbleIcon.fromKey(prefs.overlayBubbleIcon)
            showTimer = prefs.overlayShowTimer
            showQuickControls = prefs.overlayShowQuickControls
            showRecorderTelemetry = prefs.overlayShowCastTelemetry
            showCenterReticle = prefs.overlayShowCenterReticle
            compactMode = prefs.overlayCompactMode
            hudOpacity = prefs.overlayOpacity.coerceIn(0.30f, 1.0f)
            accentColor = prefs.overlayAccentColorArgb.toInt()
            currentCrosshairConfig = prefs.crosshairConfig

            if (rootContainer == null) {
                isMinimized = if (applyStartMinimized) prefs.overlayStartMinimized else false
                createOverlayWindows()
                startMillis = System.currentTimeMillis()
                handler.removeCallbacks(monitorTickRunnable)
                handler.post(monitorTickRunnable)
            } else {
                applyAppearanceAndVisibility()
            }

            if (showFps && !isMinimized) fpsMeter.start() else fpsMeter.stop()
            if (showPing && (!isLowRam || !isMinimized)) pingMonitor.start() else pingMonitor.stop()
            updatePingReadout()
            refreshLiveDeviceMetrics()
            syncCenterReticleOverlay()
            prefsRepo.setOverlayActive(true)
        }
    }

    private fun createOverlayWindows() {
        val density = resources.displayMetrics.density

        val container = FrameLayout(this)

        // 1. Minimized View: Custom icon bubble
        val bubbleSize = (54 * density).toInt()
        val bubbleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(245, 10, 15, 24))
            setStroke((2.2f * density).toInt(), accentColor)
        }
        minimizedRingDrawable = bubbleBg

        val iconView = ImageView(this@FloatingOverlayService).apply {
            setImageResource(bubbleIcon.drawableRes)
            imageTintList = ColorStateList.valueOf(accentColor)
            contentDescription = "Expand VanguardPulse HUD"
            scaleType = ImageView.ScaleType.FIT_CENTER
            val iconPad = (12 * density).toInt()
            setPadding(iconPad, iconPad, iconPad, iconPad)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        minimizedImageView = iconView

        val bubble = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(bubbleSize, bubbleSize)
            background = bubbleBg
            elevation = 10f * density
            addView(iconView)
        }

        // 2. Expanded View: Customizable Monitoring & Quick Control Panel
        val padH = (12 * density).toInt()
        val padV = (10 * density).toInt()
        val panelBg = GradientDrawable().apply {
            val alphaInt = computeBgAlpha(hudOpacity)
            setColor(Color.argb(alphaInt, 12, 18, 28))
            cornerRadius = 16f * density
            setStroke((1.5f * density).toInt(), Color.argb(200, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
        }
        expandedBgDrawable = panelBg

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
            background = panelBg
        }

        // Header Row with App Icon, Title, Open App, Minimize to Icon, Close
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val headerIcon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            layoutParams = LinearLayout.LayoutParams((20 * density).toInt(), (20 * density).toInt()).apply {
                marginEnd = (6 * density).toInt()
            }
        }

        val tTitle = TextView(this).apply {
            text = "VanguardPulse HUD"
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val openBtn = makeHeaderActionButton(" ↗ ", Color.rgb(148, 163, 184), density) {
            val openIntent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(openIntent)
        }
        val minBtn = makeHeaderActionButton(" — ", Color.rgb(226, 232, 240), density) {
            setMinimizedState(true)
        }
        val closeBtn = makeHeaderActionButton(" ✕ ", Color.rgb(255, 100, 120), density) {
            stopOverlayAndService()
        }

        header.addView(headerIcon)
        header.addView(tTitle)
        header.addView(openBtn)
        header.addView(minBtn)
        header.addView(closeBtn)

        // Telemetry Labels
        val fView = makeMetricText("FPS: Measuring...", Color.rgb(0, 230, 118), density, bold = true)
        val rView = makeMetricText("RAM: --", Color.rgb(226, 232, 240), density)
        val bView = makeMetricText("BAT: --", Color.rgb(255, 193, 7), density)
        val nView = makeMetricText("NET: --", Color.rgb(56, 189, 248), density)
        val pgView = makeMetricText("PING: -- ms", Color.rgb(148, 163, 184), density, bold = true)
        val rRecView = makeMetricText("REC: Ready", Color.rgb(148, 163, 184), density).apply {
            setOnClickListener {
                if (ScreenRecorderMonitorState.state.value.isRecording) {
                    ScreenRecorderService.stop(this@FloatingOverlayService)
                }
            }
        }
        val uView = makeMetricText("UPTIME: 00:00", Color.rgb(148, 163, 184), density)
        val pView = makeMetricText("", Color.rgb(0, 229, 255), density, bold = true).apply {
            visibility = View.GONE
        }

        // Quick Controls Section inside Expanded HUD (Sliders for Brightness, Volume, & Transparency)
        val controlsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (8 * density).toInt(), 0, 0)
        }

        val initialSnap = DeviceControlManager.readSnapshot(this)

        // Brightness Slider Row
        val bLabel = makeMetricText("Bright --%", Color.rgb(226, 232, 240), density)
        val bSeek = makeHudSeekBar(
            maxVal = 245,
            initialProgress = (initialSnap.brightness - 10).coerceIn(0, 245),
            tintColor = accentColor,
            density = density
        )
        bSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val target = (10 + progress).coerceIn(10, 255)
                val pct = ((target / 255f) * 100f).roundToInt()
                if (Settings.System.canWrite(this@FloatingOverlayService)) {
                    DeviceControlManager.setBrightness(this@FloatingOverlayService, target)
                    bLabel.text = "Bright $pct%"
                } else {
                    bLabel.text = "Access req."
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isDraggingBrightness = true
                if (!Settings.System.canWrite(this@FloatingOverlayService)) {
                    DeviceControlManager.openWriteSettingsPermission(this@FloatingOverlayService)
                }
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isDraggingBrightness = false
                refreshLiveDeviceMetrics()
            }
        })
        val brtRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
        }
        bLabel.layoutParams = LinearLayout.LayoutParams((86 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        bSeek.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        brtRow.addView(bLabel)
        brtRow.addView(bSeek)

        // Volume Slider Row
        val vLabel = makeMetricText("Volume --", Color.rgb(226, 232, 240), density)
        val vSeek = makeHudSeekBar(
            maxVal = initialSnap.mediaMaxVolume.coerceAtLeast(1),
            initialProgress = initialSnap.mediaVolume.coerceIn(0, initialSnap.mediaMaxVolume.coerceAtLeast(1)),
            tintColor = Color.rgb(0, 230, 118),
            density = density
        )
        vSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val actual = DeviceControlManager.setMediaVolume(this@FloatingOverlayService, progress)
                vLabel.text = "Volume $actual/${seekBar?.max ?: initialSnap.mediaMaxVolume}"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isDraggingVolume = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isDraggingVolume = false
                refreshLiveDeviceMetrics()
            }
        })
        val volRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
        }
        vLabel.layoutParams = LinearLayout.LayoutParams((86 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        vSeek.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        volRow.addView(vLabel)
        volRow.addView(vSeek)

        // HUD Opacity Slider Row (30% - 100%)
        val oLabel = makeMetricText("Opacity ${(hudOpacity * 100).roundToInt()}%", Color.rgb(226, 232, 240), density)
        val oSeek = makeHudSeekBar(
            maxVal = 70,
            initialProgress = ((hudOpacity * 100f).roundToInt() - 30).coerceIn(0, 70),
            tintColor = Color.rgb(255, 179, 0),
            density = density
        )
        oSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val pct = (30 + progress).coerceIn(30, 100)
                hudOpacity = pct / 100f
                oLabel.text = "Opacity $pct%"
                applyPanelTransparencyDrawable()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isDraggingOpacity = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isDraggingOpacity = false
                val savedOpacity = hudOpacity
                serviceScope.launch {
                    UserPreferencesRepository(applicationContext).setOverlayOpacity(savedOpacity)
                }
            }
        })
        val opaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (2 * density).toInt(), 0, (4 * density).toInt())
        }
        oLabel.layoutParams = LinearLayout.LayoutParams((86 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        oSeek.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        opaRow.addView(oLabel)
        opaRow.addView(oSeek)

        // DND + Crosshair Toggle + Shape Cycle Row
        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * density).toInt(), 0, 0)
        }
        val dBtn = makeStepPill("DND: OFF", density) {
            val snap = DeviceControlManager.readSnapshot(this)
            if (!snap.canManageDnd) {
                DeviceControlManager.openDndPolicyPermission(this)
            } else {
                DeviceControlManager.setDndEnabled(this, !snap.dndEnabled)
                refreshLiveDeviceMetrics()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (4 * density).toInt()
            }
        }
        val rBtn = makeStepPill("◎ OFF", density) {
            showCenterReticle = !showCenterReticle
            syncCenterReticleOverlay()
            serviceScope.launch {
                UserPreferencesRepository(applicationContext).updateMonitorHudConfig(
                    showFps = showFps,
                    showBattery = showBattery,
                    showRam = showRam,
                    showNetwork = showNetwork,
                    showTimer = showTimer,
                    showQuickControls = showQuickControls,
                    showCastTelemetry = showRecorderTelemetry,
                    showCenterReticle = showCenterReticle,
                    startMinimized = isMinimized,
                    compactMode = compactMode,
                    opacity = hudOpacity,
                    accentColorArgb = accentColor.toLong() and 0xFFFFFFFFL
                )
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f).apply {
                marginEnd = (4 * density).toInt()
            }
        }
        val sBtn = makeStepPill("✦ CROSS", density) {
            val entries = CrosshairStyle.entries
            val nextStyle = entries[(entries.indexOf(currentCrosshairConfig.style) + 1) % entries.size]
            currentCrosshairConfig = currentCrosshairConfig.copy(style = nextStyle)
            if (!showCenterReticle) {
                showCenterReticle = true
            }
            syncCenterReticleOverlay()
            refreshLiveDeviceMetrics()
            serviceScope.launch {
                val repo = UserPreferencesRepository(applicationContext)
                repo.setCrosshairStyle(nextStyle)
                repo.updateMonitorHudConfig(
                    showFps = showFps,
                    showBattery = showBattery,
                    showRam = showRam,
                    showNetwork = showNetwork,
                    showTimer = showTimer,
                    showQuickControls = showQuickControls,
                    showCastTelemetry = showRecorderTelemetry,
                    showCenterReticle = showCenterReticle,
                    startMinimized = isMinimized,
                    compactMode = compactMode,
                    opacity = hudOpacity,
                    accentColorArgb = accentColor.toLong() and 0xFFFFFFFFL
                )
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        toggleRow.addView(dBtn)
        toggleRow.addView(rBtn)
        toggleRow.addView(sBtn)

        // Screen Recorder Control Row (Start / Stop + Pause / Resume)
        val recControlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (5 * density).toInt(), 0, 0)
        }
        val recBtn = makeStepPill("● REC", density) {
            val st = ScreenRecorderMonitorState.state.value
            when {
                st.isRecording -> ScreenRecorderService.stop(this)
                st.isCountdown -> ScreenRecorderService.cancelCountdown(this)
                else -> {
                    val triggerIntent = Intent(this, MainActivity::class.java).apply {
                        action = MainActivity.ACTION_TRIGGER_RECORD
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    startActivity(triggerIntent)
                }
            }
            refreshLiveDeviceMetrics()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                marginEnd = (4 * density).toInt()
            }
        }
        val pauseBtn = makeStepPill("PAUSE", density) {
            val st = ScreenRecorderMonitorState.state.value
            if (st.isRecording) {
                if (st.isPaused) ScreenRecorderService.resume(this) else ScreenRecorderService.pause(this)
                refreshLiveDeviceMetrics()
            }
        }.apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        recControlRow.addView(recBtn)
        recControlRow.addView(pauseBtn)

        controlsBox.addView(brtRow)
        controlsBox.addView(volRow)
        controlsBox.addView(opaRow)
        controlsBox.addView(toggleRow)
        controlsBox.addView(recControlRow)

        panel.addView(header)
        panel.addView(fView)
        panel.addView(rView)
        panel.addView(bView)
        panel.addView(nView)
        panel.addView(pgView)
        panel.addView(rRecView)
        panel.addView(uView)
        panel.addView(pView)
        panel.addView(controlsBox)

        container.addView(bubble)
        container.addView(panel)

        rootContainer = container
        minimizedIconView = bubble
        expandedPanel = panel
        titleText = tTitle
        fpsText = fView
        ramText = rView
        batteryText = bView
        networkText = nView
        pingText = pgView
        recorderText = rRecView
        timerText = uView
        practiceText = pView
        quickControlsRow = controlsBox
        brightnessLabel = bLabel
        brightnessSeekBar = bSeek
        volumeLabel = vLabel
        volumeSeekBar = vSeek
        opacityLabel = oLabel
        opacitySeekBar = oSeek
        dndChip = dBtn
        reticleChip = rBtn
        shapeChip = sBtn
        recStartStopChip = recBtn
        recPauseChip = pauseBtn

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val expandedWidth = if (compactMode) (238 * density).toInt() else (284 * density).toInt()
        val params = WindowManager.LayoutParams(
            if (isMinimized) WindowManager.LayoutParams.WRAP_CONTENT else expandedWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (18 * density).toInt()
            y = (110 * density).toInt()
        }

        hudParams = params
        attachDragTouchBehavior(container, params, density, minimizeOnOutside = true)
        attachDragTouchBehavior(
            target = bubble,
            params = params,
            density = density,
            onTap = { setMinimizedState(false) }
        )

        container.alpha = 0f
        container.scaleX = 0.84f
        container.scaleY = 0.84f
        windowManager.addView(container, params)
        applyAppearanceAndVisibility()
        container.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(220L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun attachDragTouchBehavior(
        target: View,
        params: WindowManager.LayoutParams,
        density: Float,
        minimizeOnOutside: Boolean = false,
        onTap: (() -> Unit)? = null
    ) {
        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var moved = false
        val slopPx = 8f * density

        target.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                if (minimizeOnOutside && !isMinimized) {
                    setMinimizedState(true)
                }
                return@setOnTouchListener false
            }

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchStartX
                    val dy = event.rawY - touchStartY
                    if (abs(dx) > slopPx || abs(dy) > slopPx) {
                        moved = true
                    }
                    params.x = initialX + dx.toInt()
                    params.y = initialY + dy.toInt()
                    rootContainer?.let { runCatching { windowManager.updateViewLayout(it, params) } }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!moved && event.action == MotionEvent.ACTION_UP) {
                        onTap?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun updatePingReadout() {
        val nextLabel = "PING: ${lastPingSnapshot.label}"
        if (nextLabel == lastRenderedPingLabel) return
        lastRenderedPingLabel = nextLabel
        pingText?.apply {
            text = nextLabel
            val color = when (lastPingSnapshot.quality) {
                PingQuality.EXCELLENT -> Color.rgb(0, 230, 118)
                PingQuality.MODERATE -> Color.rgb(255, 179, 0)
                PingQuality.HIGH, PingQuality.OFFLINE -> Color.rgb(255, 59, 92)
            }
            setTextColor(color)
        }
    }

    private fun setMinimizedState(minimize: Boolean) {
        if (isMinimized == minimize) return
        isMinimized = minimize
        applyAppearanceAndVisibility()
        val targetView: View? = if (isMinimized) minimizedIconView else expandedPanel
        targetView?.apply {
            animate().cancel()
            alpha = 0f
            scaleX = 0.86f
            scaleY = 0.86f
            animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(if (isLowRam) 130L else 190L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
        if (showFps && !isMinimized) fpsMeter.start() else fpsMeter.stop()
        if (showPing && (!isLowRam || !isMinimized)) pingMonitor.start() else pingMonitor.stop()
    }

    private fun computeBgAlpha(opacity: Float): Int {
        val clamped = opacity.coerceIn(0.30f, 1.0f)
        val norm = (clamped - 0.30f) / 0.70f
        return (20f + norm * 235f).roundToInt().coerceIn(20, 255)
    }

    private fun applyPanelTransparencyDrawable() {
        val density = resources.displayMetrics.density
        expandedBgDrawable?.apply {
            val alphaInt = computeBgAlpha(hudOpacity)
            val strokeAlpha = (90 + (hudOpacity * 130)).roundToInt().coerceIn(80, 220)
            setColor(Color.argb(alphaInt, 12, 18, 28))
            setStroke(
                (1.5f * density).toInt(),
                Color.argb(strokeAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
            )
        }
    }

    private fun applyAppearanceAndVisibility() {
        val density = resources.displayMetrics.density
        minimizedIconView?.visibility = if (isMinimized) View.VISIBLE else View.GONE
        expandedPanel?.visibility = if (isMinimized) View.GONE else View.VISIBLE

        minimizedImageView?.apply {
            setImageResource(bubbleIcon.drawableRes)
            imageTintList = ColorStateList.valueOf(accentColor)
        }
        minimizedRingDrawable?.setStroke((2.2f * density).toInt(), accentColor)
        titleText?.setTextColor(accentColor)
        applyPanelTransparencyDrawable()

        brightnessSeekBar?.apply {
            thumbTintList = ColorStateList.valueOf(accentColor)
            progressTintList = ColorStateList.valueOf(accentColor)
        }

        if (!isDraggingOpacity) {
            val pct = (hudOpacity.coerceIn(0.30f, 1.0f) * 100f).roundToInt()
            opacityLabel?.text = "Opacity $pct%"
            opacitySeekBar?.progress = (pct - 30).coerceIn(0, 70)
        }

        fpsText?.visibility = if (showFps) View.VISIBLE else View.GONE
        ramText?.visibility = if (showRam) View.VISIBLE else View.GONE
        batteryText?.visibility = if (showBattery) View.VISIBLE else View.GONE
        networkText?.visibility = if (showNetwork) View.VISIBLE else View.GONE
        pingText?.visibility = if (showPing) View.VISIBLE else View.GONE
        recorderText?.visibility = if (showRecorderTelemetry) View.VISIBLE else View.GONE
        timerText?.visibility = if (showTimer) View.VISIBLE else View.GONE
        quickControlsRow?.visibility = if (showQuickControls) View.VISIBLE else View.GONE

        hudParams?.let { p ->
            val expandedWidth = if (compactMode) (252 * density).toInt() else (296 * density).toInt()
            val targetWidth = if (isMinimized) WindowManager.LayoutParams.WRAP_CONTENT else expandedWidth
            if (p.width != targetWidth || lastAppliedWidthPx != targetWidth) {
                p.width = targetWidth
                lastAppliedWidthPx = targetWidth
                rootContainer?.let { root ->
                    runCatching { windowManager.updateViewLayout(root, p) }
                }
            }
        }
    }

    private fun refreshLiveDeviceMetrics() {
        serviceScope.launch {
            val snap = withContext(Dispatchers.IO) {
                DeviceControlManager.readSnapshot(applicationContext)
            }
            applyLiveDeviceMetrics(snap)
        }
    }

    private fun applyLiveDeviceMetrics(snap: com.example.device.DeviceSnapshot) {
        val rec = ScreenRecorderMonitorState.state.value

        val elapsedSec = ((System.currentTimeMillis() - startMillis) / 1000L).toInt()
        val mins = elapsedSec / 60
        val secs = elapsedSec % 60
        timerText?.text = String.format("UPTIME: %02d:%02d", mins, secs)

        val usedRamMb = (snap.totalRamMb - snap.freeRamMb).coerceAtLeast(0L)
        ramText?.text = if (compactMode) {
            "RAM: ${snap.freeRamPercent}% free (${snap.freeRamMb}MB)"
        } else {
            "RAM: ${usedRamMb}/${snap.totalRamMb} MB (${snap.freeRamPercent}% free)"
        }

        val chargeTag = if (snap.isCharging) " • Charging" else ""
        batteryText?.text = String.format("BAT: %d%% • %.1f°C%s", snap.batteryPercent, snap.batteryTempC, chargeTag)

        networkText?.text = "NET: ${snap.networkLabel} • ${snap.displayRefreshHz}Hz"

        when {
            rec.isCountdown -> {
                recorderText?.text = "● Starting in ${rec.countdownSeconds}s..."
                recorderText?.setTextColor(Color.rgb(255, 179, 0))
                recStartStopChip?.text = "CANCEL (${rec.countdownSeconds})"
                recStartStopChip?.setTextColor(Color.rgb(255, 179, 0))
                recPauseChip?.visibility = View.GONE
            }
            rec.isRecording && rec.isPaused -> {
                val recTime = RecordedVideoStore.formatDuration(rec.elapsedSeconds * 1000L)
                recorderText?.text = "❚❚ PAUSED $recTime • ${rec.width}×${rec.height}"
                recorderText?.setTextColor(Color.rgb(255, 179, 0))
                recStartStopChip?.text = "■ STOP"
                recStartStopChip?.setTextColor(Color.rgb(255, 59, 92))
                recPauseChip?.visibility = View.VISIBLE
                recPauseChip?.text = "▶ RESUME"
                recPauseChip?.setTextColor(Color.rgb(0, 230, 118))
            }
            rec.isRecording -> {
                val recTime = RecordedVideoStore.formatDuration(rec.elapsedSeconds * 1000L)
                recorderText?.text = "● REC $recTime • ${rec.width}×${rec.height}"
                recorderText?.setTextColor(Color.rgb(255, 59, 92))
                recStartStopChip?.text = "■ STOP"
                recStartStopChip?.setTextColor(Color.rgb(255, 59, 92))
                recPauseChip?.visibility = View.VISIBLE
                recPauseChip?.text = "❚❚ PAUSE"
                recPauseChip?.setTextColor(Color.rgb(255, 179, 0))
            }
            else -> {
                recorderText?.text = "REC: Ready"
                recorderText?.setTextColor(Color.rgb(148, 163, 184))
                recStartStopChip?.text = "● REC"
                recStartStopChip?.setTextColor(accentColor)
                recPauseChip?.visibility = View.GONE
            }
        }

        val brtPct = ((snap.brightness / 255f) * 100f).roundToInt()
        if (!isDraggingBrightness) {
            brightnessLabel?.text = if (snap.canWriteSettings) "Bright $brtPct%" else "Access req."
            brightnessSeekBar?.progress = (snap.brightness - 10).coerceIn(0, 245)
        }
        if (!isDraggingVolume) {
            volumeLabel?.text = "Volume ${snap.mediaVolume}/${snap.mediaMaxVolume}"
            volumeSeekBar?.max = snap.mediaMaxVolume.coerceAtLeast(1)
            volumeSeekBar?.progress = snap.mediaVolume.coerceIn(0, snap.mediaMaxVolume.coerceAtLeast(1))
        }
        if (!isDraggingOpacity) {
            val pct = (hudOpacity.coerceIn(0.30f, 1.0f) * 100f).roundToInt()
            opacityLabel?.text = "Opacity $pct%"
            opacitySeekBar?.progress = (pct - 30).coerceIn(0, 70)
        }

        dndChip?.apply {
            text = when {
                !snap.canManageDnd -> "DND: PERM"
                snap.dndEnabled -> "DND: ON"
                else -> "DND: OFF"
            }
            setTextColor(if (snap.dndEnabled) Color.rgb(255, 193, 7) else Color.rgb(203, 213, 225))
        }

        reticleChip?.apply {
            text = if (showCenterReticle) "◎ ON" else "◎ OFF"
            setTextColor(if (showCenterReticle) Color.rgb(0, 230, 118) else Color.rgb(148, 163, 184))
        }

        shapeChip?.apply {
            val shortStyle = when (currentCrosshairConfig.style) {
                CrosshairStyle.DOT_RING -> "RING"
                CrosshairStyle.CLASSIC_CROSS -> "CROSS"
                CrosshairStyle.T_BAR -> "T-BAR"
                CrosshairStyle.CHEVRON_TACTICAL -> "CHEV"
                CrosshairStyle.PRECISION_DOT -> "DOT"
            }
            text = "✦ $shortStyle"
            val rgb = currentCrosshairConfig.colorArgb.toInt() and 0x00FFFFFF
            setTextColor((0xFF shl 24) or rgb)
        }

        val practice = RealTimePracticeManager.sessionState.value
        if (practice.isActive) {
            val nowMs = System.currentTimeMillis()
            val remainingSec = ((practice.endsAtMs - nowMs).coerceAtLeast(0L) / 1000L).toInt()
            if (remainingSec <= 0) {
                RealTimePracticeManager.stopLivePractice()
                practiceText?.visibility = View.GONE
            } else {
                val cueIdx = ((nowMs - practice.startedAtMs).coerceAtLeast(0L) / 12_000L).toInt() %
                    practice.routine.hudCues.size
                val remMin = remainingSec / 60
                val remSec = remainingSec % 60
                practiceText?.visibility = View.VISIBLE
                practiceText?.text = String.format(
                    "LIVE %s (%02d:%02d)\n%s",
                    practice.routine.shortLabel.uppercase(),
                    remMin,
                    remSec,
                    practice.routine.hudCues[cueIdx]
                )
                practiceText?.setTextColor(accentColor)
            }
        } else {
            practiceText?.visibility = View.GONE
        }

        // Update minimized icon border ring: red while recording, green during live practice, accent otherwise
        val density = resources.displayMetrics.density
        minimizedRingDrawable?.setStroke(
            (2.2f * density).toInt(),
            when {
                rec.isRecording -> Color.rgb(255, 59, 92)
                practice.isActive -> Color.rgb(0, 230, 118)
                else -> accentColor
            }
        )
        updatePingReadout()
    }

    private fun makeHudSeekBar(
        maxVal: Int,
        initialProgress: Int,
        tintColor: Int,
        density: Float
    ): SeekBar {
        return SeekBar(this).apply {
            max = maxVal.coerceAtLeast(1)
            progress = initialProgress.coerceIn(0, max)
            thumbTintList = ColorStateList.valueOf(tintColor)
            progressTintList = ColorStateList.valueOf(tintColor)
            progressBackgroundTintList = ColorStateList.valueOf(Color.argb(120, 148, 163, 184))
            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
        }
    }

    private fun makeHeaderActionButton(
        label: String,
        color: Int,
        density: Float,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding((6 * density).toInt(), (4 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
            setOnClickListener { onClick() }
        }
    }

    private fun makeMetricText(
        initial: String,
        color: Int,
        density: Float,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = initial
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, (3 * density).toInt(), 0, 0)
        }
    }

    private fun makeStepPill(
        label: String,
        density: Float,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(241, 245, 249))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding((8 * density).toInt(), (5 * density).toInt(), (8 * density).toInt(), (5 * density).toInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(180, 30, 41, 59))
                cornerRadius = 8f * density
                setStroke((1f * density).toInt(), Color.argb(140, 100, 116, 139))
            }
            setOnClickListener { onClick() }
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
            reticleChip?.text = "◎ OFF"
            reticleChip?.setTextColor(Color.rgb(148, 163, 184))
            return
        }

        reticleChip?.text = "◎ ON"
        reticleChip?.setTextColor(Color.rgb(0, 230, 118))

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

    private fun stopOverlayAndService() {
        if (isClosing) return
        isClosing = true
        OverlayRuntimeState.isRunning = false
        OverlayRuntimeState.lastClosedAtMs = System.currentTimeMillis()
        val root = rootContainer
        if (root != null) {
            root.animate().cancel()
            root.animate()
                .alpha(0f)
                .scaleX(0.84f)
                .scaleY(0.84f)
                .setDuration(180L)
                .setInterpolator(AccelerateInterpolator())
                .withEndAction {
                    serviceScope.launch {
                        UserPreferencesRepository(applicationContext).setOverlayActive(false)
                        stopSelf()
                    }
                }
                .start()
        } else {
            serviceScope.launch {
                UserPreferencesRepository(applicationContext).setOverlayActive(false)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        OverlayRuntimeState.isRunning = false
        OverlayRuntimeState.lastClosedAtMs = System.currentTimeMillis()
        fpsMeter.stop()
        pingMonitor.stop()
        handler.removeCallbacks(monitorTickRunnable)
        rootContainer?.let {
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
        rootContainer = null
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
        const val ACTION_TOGGLE_MINIMIZE = "com.example.overlay.ACTION_TOGGLE_MINIMIZE"
        const val ACTION_MINIMIZE = "com.example.overlay.ACTION_MINIMIZE"

        fun start(context: Context) {
            OverlayRuntimeState.isRunning = true
            val intent = Intent(context, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun refreshIfRunning(context: Context) {
            if (!Settings.canDrawOverlays(context) || !OverlayRuntimeState.isRunning) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_REFRESH
            }
            runCatching { context.startService(intent) }
        }

        fun minimize(context: Context) {
            if (!Settings.canDrawOverlays(context) || !OverlayRuntimeState.isRunning) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_MINIMIZE
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}

/**
 * Lightweight in-memory runtime flag shared between [FloatingOverlayService] and
 * game launch watcher so the watcher knows immediately if the user closed the HUD.
 */
object OverlayRuntimeState {
    @Volatile
    var isRunning: Boolean = false

    @Volatile
    var lastClosedAtMs: Long = 0L
}

private class SpacerView(context: Context, widthPx: Int) : View(context) {
    init {
        layoutParams = LinearLayout.LayoutParams(widthPx, 1)
    }
}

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
