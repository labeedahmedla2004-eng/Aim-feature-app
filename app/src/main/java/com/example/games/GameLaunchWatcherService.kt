package com.example.games

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.GameProfileEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VanguardDatabase
import com.example.device.DeviceControlManager
import com.example.overlay.FloatingOverlayService
import com.example.overlay.OverlayRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GameWatcherStatus(
    val isRunning: Boolean = false,
    val watchedGamesCount: Int = 0,
    val activeGameTitle: String? = null,
    val activeGamePackage: String? = null
)

object GameWatcherState {
    private val _state = MutableStateFlow(GameWatcherStatus())
    val state: StateFlow<GameWatcherStatus> = _state.asStateFlow()

    internal fun update(transform: (GameWatcherStatus) -> GameWatcherStatus) {
        _state.update(transform)
    }

    internal fun reset() {
        _state.value = GameWatcherStatus()
    }
}

/**
 * Lightweight foreground watcher powered by UsageStatsManager (Usage Access).
 * Automatically shows the Floating HUD when a user opens an added game from its
 * official home-screen icon, and auto-hides that auto-started HUD when leaving the game.
 */
class GameLaunchWatcherService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val prefsRepo by lazy { UserPreferencesRepository(applicationContext) }
    private val dao by lazy { VanguardDatabase.getInstance(applicationContext).vanguardDao() }

    private var trackedGamesByPkg: Map<String, GameProfileEntity> = emptyMap()
    private var lastForegroundPkg: String? = null
    private var activeTrackedPkg: String? = null
    private var gameInBackground = false
    private var autoStartedHud = false
    private var serviceStartMs = 0L
    private var lastQueryEndMs = 0L
    private var isCheckingForeground = false
    private val pollIntervalMs: Long by lazy {
        if (DeviceControlManager.isLowRamDevice(applicationContext)) LOW_END_POLL_INTERVAL_MS else POLL_INTERVAL_MS
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            mainHandler.postDelayed(this, pollIntervalMs)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        serviceStartMs = System.currentTimeMillis()
        lastQueryEndMs = serviceStartMs

        serviceScope.launch {
            dao.observeGameProfiles().collect { profiles ->
                trackedGamesByPkg = profiles
                    .filter { it.enableHudOnLaunch }
                    .associateBy { it.packageName }
                GameWatcherState.update {
                    it.copy(
                        isRunning = true,
                        watchedGamesCount = trackedGamesByPkg.size
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopWatcher()
            return START_NOT_STICKY
        }
        if (intent.action == ACTION_STOP) {
            stopWatcher()
            return START_NOT_STICKY
        }

        if (!DeviceControlManager.hasUsageStatsPermission(this)) {
            stopWatcher()
            return START_NOT_STICKY
        }

        startWatcherForeground()
        GameWatcherState.update { it.copy(isRunning = true, watchedGamesCount = trackedGamesByPkg.size) }
        mainHandler.removeCallbacks(pollRunnable)
        mainHandler.post(pollRunnable)
        return START_NOT_STICKY
    }

    private data class UsageBatchResult(
        val latestForegroundPkg: String? = null,
        val destroyedPackages: Set<String> = emptySet()
    )

    private fun checkForegroundApp() {
        if (isCheckingForeground) return
        if (!DeviceControlManager.hasUsageStatsPermission(this)) {
            stopWatcher()
            return
        }

        val now = System.currentTimeMillis()
        val windowStart = (lastQueryEndMs - 500L).coerceAtLeast(serviceStartMs)
        lastQueryEndMs = now
        isCheckingForeground = true

        serviceScope.launch {
            val batch = try {
                withContext(Dispatchers.IO) {
                    queryLatestGameEvents(windowStart, now)
                }
            } finally {
                isCheckingForeground = false
            }

            if (batch.latestForegroundPkg != null) {
                lastForegroundPkg = batch.latestForegroundPkg
            }

            val currentPkg = lastForegroundPkg
            val matchedGame = if (currentPkg != null) trackedGamesByPkg[currentPkg] else null

            if (matchedGame != null) {
                if (activeTrackedPkg != matchedGame.packageName) {
                    activeTrackedPkg = matchedGame.packageName
                    gameInBackground = false
                    onTrackedGameEntered(matchedGame)
                } else if (gameInBackground) {
                    gameInBackground = false
                    ensureHudRunningForActiveGame(minimizeAfterStart = false)
                }
            } else if (activeTrackedPkg != null) {
                // Game went to background (e.g. Home / Recents): keep HUD service alive as a minimized bubble.
                if (!gameInBackground) {
                    gameInBackground = true
                    FloatingOverlayService.minimize(this@GameLaunchWatcherService)
                }
            }

            // If user closed the HUD with X while a tracked game session is active, auto-restart after 2 seconds.
            if (activeTrackedPkg != null &&
                !OverlayRuntimeState.isRunning &&
                now - OverlayRuntimeState.lastClosedAtMs >= AUTO_RESTART_DELAY_MS
            ) {
                ensureHudRunningForActiveGame(minimizeAfterStart = gameInBackground)
            }
        }
    }

    private fun ensureHudRunningForActiveGame(minimizeAfterStart: Boolean) {
        if (!Settings.canDrawOverlays(this)) return
        autoStartedHud = true
        FloatingOverlayService.start(this)
        if (minimizeAfterStart) {
            mainHandler.postDelayed({
                if (gameInBackground && activeTrackedPkg != null && OverlayRuntimeState.isRunning) {
                    FloatingOverlayService.minimize(this)
                }
            }, 350L)
        }
        serviceScope.launch {
            prefsRepo.setOverlayActive(true)
        }
    }

    private fun queryLatestGameEvents(startMs: Long, endMs: Long): UsageBatchResult {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return UsageBatchResult()
        val events = runCatching { usm.queryEvents(startMs, endMs) }.getOrNull() ?: return UsageBatchResult()
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName
            if (pkg.isNullOrBlank()) continue

            val isForegroundEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isForegroundEvent && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latestPkg = pkg
            }
        }
        return UsageBatchResult(latestForegroundPkg = latestPkg)
    }

    private fun onTrackedGameEntered(game: GameProfileEntity) {
        GameWatcherState.update {
            it.copy(
                activeGameTitle = game.title,
                activeGamePackage = game.packageName
            )
        }
        serviceScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            val hudWasAlreadyActive = prefs.overlayActive
            val updatedCrosshair = prefs.crosshairConfig.copy(
                style = game.crosshairStyleEnum(),
                colorArgb = game.crosshairColorArgb
            )
            prefsRepo.setCrosshairConfig(updatedCrosshair)
            prefsRepo.updateMonitorHudConfig(
                showFps = prefs.overlayShowFps,
                showBattery = prefs.overlayShowBattery,
                showRam = prefs.overlayShowRam,
                showNetwork = prefs.overlayShowNetwork,
                showTimer = prefs.overlayShowTimer,
                showQuickControls = prefs.overlayShowQuickControls,
                showCastTelemetry = prefs.overlayShowCastTelemetry,
                showCenterReticle = game.enableCenterReticle,
                startMinimized = prefs.overlayStartMinimized,
                compactMode = prefs.overlayCompactMode,
                opacity = prefs.overlayOpacity,
                accentColorArgb = prefs.overlayAccentColorArgb
            )

            if (game.applyGameBoost) {
                if (Settings.System.canWrite(this@GameLaunchWatcherService)) {
                    DeviceControlManager.setBrightness(this@GameLaunchWatcherService, game.brightnessLevel)
                    DeviceControlManager.setScreenTimeoutMs(this@GameLaunchWatcherService, 600_000)
                }
                if (game.dndOnLaunch) {
                    DeviceControlManager.setDndEnabled(this@GameLaunchWatcherService, true)
                }
            }

            if (Settings.canDrawOverlays(this@GameLaunchWatcherService)) {
                autoStartedHud = !hudWasAlreadyActive || autoStartedHud
                FloatingOverlayService.start(this@GameLaunchWatcherService)
                FloatingOverlayService.refreshIfRunning(this@GameLaunchWatcherService)
                prefsRepo.setOverlayActive(true)
            }
        }
    }

    private fun onTrackedGameExited() {
        activeTrackedPkg = null
        gameInBackground = false
        autoStartedHud = false
        GameWatcherState.update {
            it.copy(
                isRunning = true,
                watchedGamesCount = trackedGamesByPkg.size,
                activeGameTitle = null,
                activeGamePackage = null
            )
        }
        FloatingOverlayService.stop(this)
        serviceScope.launch {
            prefsRepo.setOverlayActive(false)
        }
    }

    private fun stopWatcher() {
        mainHandler.removeCallbacks(pollRunnable)
        if (autoStartedHud) {
            autoStartedHud = false
            FloatingOverlayService.stop(this)
            serviceScope.launch {
                prefsRepo.setOverlayActive(false)
            }
        }
        GameWatcherState.reset()
        stopSelf()
    }

    private fun startWatcherForeground() {
        val openIntent = PendingIntent.getActivity(
            this,
            301,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            302,
            Intent(this, GameLaunchWatcherService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("VanguardPulse Auto-Overlay")
            .setContentText("Monitoring your added games for automatic HUD launch.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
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

    override fun onDestroy() {
        mainHandler.removeCallbacks(pollRunnable)
        GameWatcherState.reset()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Game Auto-Overlay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows the Floating HUD automatically when an added game opens."
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "vanguard_game_watcher_channel"
        const val NOTIFICATION_ID = 4003
        const val POLL_INTERVAL_MS = 1_400L
        const val LOW_END_POLL_INTERVAL_MS = 2_200L
        const val AUTO_RESTART_DELAY_MS = 2_000L
        const val ACTION_STOP = "com.example.games.ACTION_STOP_WATCHER"

        fun start(context: Context) {
            val intent = Intent(context, GameLaunchWatcherService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, GameLaunchWatcherService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
