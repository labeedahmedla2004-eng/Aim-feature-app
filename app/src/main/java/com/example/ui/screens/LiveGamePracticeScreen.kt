package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.GameProfileEntity
import com.example.device.DeviceControlManager
import com.example.games.GameLaunchWatcherService
import com.example.games.GameWatcherState
import com.example.games.LivePracticeRoutine
import com.example.games.RealTimePracticeManager
import com.example.games.ScannedAppInfo
import com.example.overlay.FloatingOverlayService
import com.example.recorder.RecordedVideoStore
import com.example.recorder.ScreenRecorderMonitorState
import com.example.recorder.ScreenRecorderService
import com.example.ui.VanguardUiState
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CrimsonMiss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveGamePracticeScreen(
    uiState: VanguardUiState,
    onSetOverlayActive: (Boolean) -> Unit,
    onEnableOverlayCenterReticle: (Boolean) -> Unit,
    onSaveGameProfile: (GameProfileEntity) -> Unit,
    onAddGameProfiles: (List<GameProfileEntity>) -> Unit,
    onRemoveGameProfile: (String) -> Unit,
    onApplyGameLaunchSetup: (GameProfileEntity) -> Unit,
    onApplySetupToAllGames: (GameProfileEntity) -> Unit,
    onSetAutoScanGamesEnabled: (Boolean) -> Unit,
    onSetAutoOverlayForGamesEnabled: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = uiState.preferences
    val savedGames = uiState.gameProfiles
    val liveSession by RealTimePracticeManager.sessionState.collectAsStateWithLifecycle()
    val recState by ScreenRecorderMonitorState.state.collectAsStateWithLifecycle()
    val watcherState by GameWatcherState.state.collectAsStateWithLifecycle()

    var hasUsageAccess by remember { mutableStateOf(DeviceControlManager.hasUsageStatsPermission(context)) }
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    var showAddGamesDialog by remember { mutableStateOf(false) }
    var editingGame by remember { mutableStateOf<GameProfileEntity?>(null) }
    var pendingRemoveGame by remember { mutableStateOf<GameProfileEntity?>(null) }
    var scannedGames by remember { mutableStateOf<List<ScannedAppInfo>>(emptyList()) }
    var autoPopulatedOnce by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageAccess = DeviceControlManager.hasUsageStatsPermission(context)
                canDrawOverlays = Settings.canDrawOverlays(context)
                if (prefs.autoOverlayForGamesEnabled && hasUsageAccess && !watcherState.isRunning) {
                    GameLaunchWatcherService.start(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Fallback generic launcher state
    var genericRoutine by remember { mutableStateOf(LivePracticeRoutine.CORNER_PRE_AIM) }
    var genericMinutes by remember { mutableIntStateOf(5) }

    fun runAutoScan(autoImportIfEmpty: Boolean) {
        scope.launch {
            isScanning = true
            val found = withContext(Dispatchers.IO) {
                RealTimePracticeManager.scanInstalledGames(context, includeAllLauncherApps = false)
            }
            scannedGames = found
            val existingPkgs = savedGames.map { it.packageName }.toSet()
            val newOnes = found.filter { it.packageName !in existingPkgs }
            if (autoImportIfEmpty && savedGames.isEmpty() && newOnes.isNotEmpty()) {
                onAddGameProfiles(
                    newOnes.map {
                        it.toDefaultGameProfile(
                            defaultCrosshairStyle = prefs.crosshairConfig.style,
                            defaultCrosshairColorArgb = prefs.crosshairConfig.colorArgb
                        )
                    }
                )
                statusBanner = "Added ${newOnes.size} detected game(s) with default profiles."
            } else if (!autoImportIfEmpty) {
                statusBanner = if (newOnes.isNotEmpty()) {
                    "Scan found ${newOnes.size} new game(s)."
                } else if (found.isNotEmpty()) {
                    "Scan complete — all ${found.size} detected game(s) are already added."
                } else {
                    "No installed games detected. Select Add Games to browse your apps or enter a package name."
                }
            }
            isScanning = false
        }
    }

    // Automatic scan on screen load when Auto-Scan is enabled
    LaunchedEffect(uiState.prefsLoaded, prefs.autoScanGamesEnabled) {
        if (uiState.prefsLoaded && prefs.autoScanGamesEnabled && !autoPopulatedOnce) {
            autoPopulatedOnce = true
            runAutoScan(autoImportIfEmpty = true)
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(liveSession.isActive) {
        while (liveSession.isActive) {
            nowMs = System.currentTimeMillis()
            if (nowMs >= liveSession.endsAtMs) {
                RealTimePracticeManager.stopLivePractice()
                FloatingOverlayService.refreshIfRunning(context)
                statusBanner = "Live game practice session completed!"
                break
            }
            delay(1000L)
        }
    }

    fun executeGameLaunch(game: GameProfileEntity) {
        onApplyGameLaunchSetup(game)
        RealTimePracticeManager.startLivePractice(
            routine = game.routineEnum(),
            gameTitle = game.title,
            gamePackage = game.packageName,
            durationMinutes = game.defaultDurationMinutes
        )
        if (game.applyGameBoost) {
            if (Settings.System.canWrite(context)) {
                DeviceControlManager.setBrightness(context, game.brightnessLevel)
                DeviceControlManager.setScreenTimeoutMs(context, 600_000)
            }
            if (game.dndOnLaunch) {
                DeviceControlManager.setDndEnabled(context, true)
            }
        }
        if (game.enableHudOnLaunch && Settings.canDrawOverlays(context)) {
            FloatingOverlayService.start(context)
            FloatingOverlayService.refreshIfRunning(context)
            onSetOverlayActive(true)
        }
        val launched = RealTimePracticeManager.launchGameOrHome(context, game.packageName)
        statusBanner = if (launched) {
            "Launched ${game.title} with ${game.routineEnum().shortLabel} setup!"
        } else {
            "Session active — open ${game.title} from Home to practice with the HUD."
        }
    }

    val existingPkgs = remember(savedGames) { savedGames.map { it.packageName }.toSet() }
    val unaddedGames = remember(scannedGames, existingPkgs) {
        scannedGames.filter { it.packageName !in existingPkgs }
    }

    if (showAddGamesDialog) {
        AddMultipleGamesDialog(
            existingPackages = existingPkgs,
            defaultStyle = prefs.crosshairConfig.style,
            defaultColorArgb = prefs.crosshairConfig.colorArgb,
            onAddGames = { newProfiles ->
                onAddGameProfiles(newProfiles)
                statusBanner = "Added ${newProfiles.size} game(s) to your library."
            },
            onDismiss = { showAddGamesDialog = false }
        )
    }

    editingGame?.let { profile ->
        OneTimeGameSetupDialog(
            profile = profile,
            baseCrosshairConfig = prefs.crosshairConfig,
            totalGamesCount = savedGames.size,
            onSave = { updated ->
                onSaveGameProfile(updated)
                statusBanner = "Saved profile for ${updated.title}."
            },
            onApplyToAll = { template ->
                onApplySetupToAllGames(template)
                statusBanner = "Applied ${template.title}'s setup to all ${savedGames.size} games."
            },
            onRemove = { pkg ->
                onRemoveGameProfile(pkg)
                statusBanner = "Removed ${profile.title} from your library."
            },
            onDismiss = { editingGame = null }
        )
    }

    pendingRemoveGame?.let { gameToRemove ->
        AlertDialog(
            onDismissRequest = { pendingRemoveGame = null },
            containerColor = TacticalSurface,
            title = {
                Text(
                    text = "Remove ${gameToRemove.title}?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "The Floating HUD will no longer open automatically when you launch this game. You can add it again anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveGameProfile(gameToRemove.packageName)
                        statusBanner = "Removed ${gameToRemove.title}."
                        pendingRemoveGame = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss, contentColor = Color.White),
                    modifier = Modifier.testTag("confirm_remove_game_button")
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveGame = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        statusBanner?.let { msg ->
            Surface(
                color = CyanContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Active Live Game Practice Banner
        if (liveSession.isActive) {
            val remainingSec = ((liveSession.endsAtMs - nowMs).coerceAtLeast(0L) / 1000L).toInt()
            val mins = remainingSec / 60
            val secs = remainingSec % 60
            val elapsedSec = ((nowMs - liveSession.startedAtMs).coerceAtLeast(0L) / 1000L).toInt()
            val cueIndex = (elapsedSec / 12) % liveSession.routine.hudCues.size

            TacticalCard(
                containerColor = EmeraldHit.copy(alpha = 0.12f),
                borderColor = EmeraldHit
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE GAME PRACTICE ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldHit,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${liveSession.routine.shortLabel} • ${liveSession.gameTitle}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = String.format("%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.titleLarge,
                        color = EmeraldHit,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = liveSession.routine.hudCues[cueIndex],
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { RealTimePracticeManager.launchGameOrHome(context, liveSession.gamePackage) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Return to Game")
                    }
                    Button(
                        onClick = {
                            RealTimePracticeManager.stopLivePractice()
                            FloatingOverlayService.refreshIfRunning(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stop_live_practice_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("End Session")
                    }
                }
            }
        }

        // Auto-Scan Discovery Banner when new games appear on device
        if (unaddedGames.isNotEmpty()) {
            TacticalCard(
                containerColor = CyanContainer.copy(alpha = 0.45f),
                borderColor = ElectricCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${unaddedGames.size} New Game(s) Auto-Scanned",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = unaddedGames.take(3).joinToString(", ") { it.title } +
                                if (unaddedGames.size > 3) " +${unaddedGames.size - 3} more" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            onAddGameProfiles(
                                unaddedGames.map {
                                    it.toDefaultGameProfile(
                                        defaultCrosshairStyle = prefs.crosshairConfig.style,
                                        defaultCrosshairColorArgb = prefs.crosshairConfig.colorArgb
                                    )
                                }
                            )
                            statusBanner = "Added ${unaddedGames.size} scanned game(s)!"
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001E24)),
                        modifier = Modifier.testTag("add_all_scanned_button")
                    ) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add All")
                    }
                }
            }
        }

        // Automatic Overlay on Official Game Launch Card
        val autoReady = prefs.autoOverlayForGamesEnabled && hasUsageAccess && canDrawOverlays
        TacticalCard(
            borderColor = if (autoReady && watcherState.isRunning) EmeraldHit else TacticalBorder
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (autoReady && watcherState.isRunning) EmeraldHit else ElectricCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Auto-Overlay on Official Launch",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                !hasUsageAccess -> "Requires Usage Access to detect added games."
                                !canDrawOverlays -> "Requires Display Over Other Apps permission."
                                prefs.autoOverlayForGamesEnabled && watcherState.activeGameTitle != null ->
                                    "Active in ${watcherState.activeGameTitle}"
                                prefs.autoOverlayForGamesEnabled && watcherState.isRunning ->
                                    "Watching ${savedGames.count { it.enableHudOnLaunch }} game(s) • Auto-hides on exit"
                                else -> "Open any added game from your Home screen to start the HUD automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (autoReady && watcherState.isRunning) EmeraldHit else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = prefs.autoOverlayForGamesEnabled && hasUsageAccess,
                    onCheckedChange = { enable ->
                        if (enable && !hasUsageAccess) {
                            onSetAutoOverlayForGamesEnabled(true)
                            DeviceControlManager.openUsageStatsPermission(context)
                        } else if (enable && !canDrawOverlays) {
                            onSetAutoOverlayForGamesEnabled(true)
                            DeviceControlManager.openOverlayPermission(context)
                        } else {
                            onSetAutoOverlayForGamesEnabled(enable)
                            statusBanner = if (enable) {
                                "Auto-Overlay enabled. Open any added game from its icon."
                            } else {
                                "Auto-Overlay disabled."
                            }
                        }
                    },
                    modifier = Modifier.testTag("auto_overlay_games_switch")
                )
            }

            if (!hasUsageAccess || !canDrawOverlays) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasUsageAccess) {
                        OutlinedButton(
                            onClick = { DeviceControlManager.openUsageStatsPermission(context) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("grant_usage_access_button")
                        ) {
                            Text("Allow Usage Access")
                        }
                    }
                    if (!canDrawOverlays) {
                        OutlinedButton(
                            onClick = { DeviceControlManager.openOverlayPermission(context) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text("Allow Overlay")
                        }
                    }
                }
            }
        }

        // 1. Multi-Game Library & Auto-Scan Header
        TacticalCard(borderColor = ElectricCyan.copy(alpha = 0.45f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "My Game Library (${savedGames.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Configure your games once, then launch them normally from your Home screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-scan on launch", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = prefs.autoScanGamesEnabled,
                    onCheckedChange = onSetAutoScanGamesEnabled
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { runAutoScan(autoImportIfEmpty = false) },
                    enabled = !isScanning,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("auto_scan_games_button")
                ) {
                    Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isScanning) "Scanning..." else "Auto-Scan")
                }
                Button(
                    onClick = { showAddGamesDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001E24)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_add_games_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Games")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (savedGames.isEmpty()) {
                Surface(
                    color = TacticalSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No games added yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Run Auto-Scan to detect installed games, or select Add Games to configure apps manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    savedGames.forEach { game ->
                        val routine = game.routineEnum()
                        val style = game.crosshairStyleEnum()
                        val reticleColor = Color(game.crosshairColorArgb)

                        Surface(
                            color = TacticalSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TacticalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AppIconBadge(
                                        packageName = game.packageName,
                                        title = game.title,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = game.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(reticleColor)
                                            )
                                        }
                                        Text(
                                            text = "${routine.shortLabel} • ${game.defaultDurationMinutes}m • ${style.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricCyan
                                        )
                                        val tags = buildList {
                                            if (game.enableHudOnLaunch) add("HUD")
                                            if (game.enableCenterReticle) add("Crosshair")
                                            if (game.applyGameBoost) add("Boost")
                                        }.joinToString(" • ").ifEmpty { "Default Launch" }
                                        Text(
                                            text = "Profile: $tags",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { editingGame = game },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("setup_game_${game.packageName}")
                                    ) {
                                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Configure")
                                    }
                                    // Optional secondary Launch icon shortcut
                                    IconButton(
                                        onClick = {
                                            if (game.enableHudOnLaunch && !Settings.canDrawOverlays(context)) {
                                                DeviceControlManager.openOverlayPermission(context)
                                                return@IconButton
                                            }
                                            executeGameLaunch(game)
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("play_game_${game.packageName}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Launch ${game.title}",
                                            tint = ElectricCyan
                                        )
                                    }
                                    // Dedicated Remove Game icon with confirmation dialog
                                    IconButton(
                                        onClick = { pendingRemoveGame = game },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("remove_game_${game.packageName}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove ${game.title}",
                                            tint = CrimsonMiss
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Launch
        TacticalCard {
            Text(
                text = "Quick Launch",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Start HUD + Center Crosshair & pick a focus without saving a profile.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LivePracticeRoutine.entries.forEach { r ->
                    FilterChip(
                        selected = genericRoutine == r,
                        onClick = { genericRoutine = r },
                        label = { Text(r.shortLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
                listOf(3, 5, 10).forEach { m ->
                    FilterChip(
                        selected = genericMinutes == m,
                        onClick = { genericMinutes = m },
                        label = { Text("${m}m") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = TacticalAmber
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    if (!Settings.canDrawOverlays(context)) {
                        DeviceControlManager.openOverlayPermission(context)
                        return@OutlinedButton
                    }
                    onEnableOverlayCenterReticle(true)
                    FloatingOverlayService.start(context)
                    FloatingOverlayService.refreshIfRunning(context)
                    onSetOverlayActive(true)
                    RealTimePracticeManager.startLivePractice(
                        routine = genericRoutine,
                        gameTitle = "Any Game",
                        gamePackage = null,
                        durationMinutes = genericMinutes
                    )
                    RealTimePracticeManager.launchGameOrHome(context, null)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Start ${genericRoutine.shortLabel} (${genericMinutes}m) & Open Games")
            }
        }

        // Screen Recorder Banner if active or counting down
        if (recState.isCountdown) {
            TacticalCard(
                containerColor = TacticalAmber.copy(alpha = 0.14f),
                borderColor = TacticalAmber
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Screen Recorder starting in ${recState.countdownSeconds}s",
                        style = MaterialTheme.typography.titleSmall,
                        color = TacticalAmber,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(onClick = { ScreenRecorderService.cancelCountdown(context) }) {
                        Text("Cancel")
                    }
                }
            }
        } else if (recState.isRecording) {
            val activeColor = if (recState.isPaused) TacticalAmber else CrimsonMiss
            TacticalCard(
                containerColor = activeColor.copy(alpha = 0.12f),
                borderColor = activeColor
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.FiberManualRecord, contentDescription = null, tint = activeColor)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (recState.isPaused) "Recording Paused" else "Screen Recorder Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = activeColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${recState.width}×${recState.height} @ ${recState.fps} FPS • ${recState.audioModeLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L),
                        style = MaterialTheme.typography.titleMedium,
                        color = activeColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (recState.isPaused) ScreenRecorderService.resume(context)
                            else ScreenRecorderService.pause(context)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (recState.isPaused) EmeraldHit else TacticalAmber,
                            contentColor = Color(0xFF001A10)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = if (recState.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (recState.isPaused) "Resume" else "Pause")
                    }
                    Button(
                        onClick = { ScreenRecorderService.stop(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop & Save")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
