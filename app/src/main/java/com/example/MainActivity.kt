package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.device.DeviceControlManager
import com.example.overlay.FloatingOverlayService
import com.example.recorder.RecordedVideoStore
import com.example.recorder.ScreenRecorderMonitorState
import com.example.recorder.ScreenRecorderService
import com.example.ui.VanguardViewModel
import com.example.ui.screens.DeviceAndRecorderScreen
import com.example.ui.screens.FullDeviceInfoScreen
import com.example.ui.screens.LiveGamePracticeScreen
import com.example.ui.screens.MonitorDashboardScreen
import com.example.ui.theme.CrimsonMiss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.VanguardAimTheme

const val ROUTE_MONITOR = "monitor"
const val ROUTE_LIVE_GAME = "live_game"
const val ROUTE_DEVICE = "device"
const val ROUTE_DEVICE_INFO = "device_info"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    NavTab(ROUTE_MONITOR, "Monitor", Icons.Filled.Speed, Icons.Outlined.Speed),
    NavTab(ROUTE_LIVE_GAME, "Live Game", Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
    NavTab(ROUTE_DEVICE, "Device", Icons.Filled.Tune, Icons.Outlined.Tune)
)

class MainActivity : ComponentActivity() {
    private var pendingRecordTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == ACTION_TRIGGER_RECORD) {
            pendingRecordTrigger = true
        }
        enableEdgeToEdge()
        setContent {
            VanguardAimTheme {
                VanguardAimRoot(
                    externalRecordTrigger = pendingRecordTrigger,
                    onConsumeRecordTrigger = { pendingRecordTrigger = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_TRIGGER_RECORD) {
            pendingRecordTrigger = true
        }
    }

    companion object {
        const val ACTION_TRIGGER_RECORD = "com.example.ACTION_TRIGGER_RECORD"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VanguardAimRoot(
    viewModel: VanguardViewModel = viewModel(),
    externalRecordTrigger: Boolean = false,
    onConsumeRecordTrigger: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recState by ScreenRecorderMonitorState.state.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_MONITOR

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDraw = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val topRecordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenRecorderService.start(context, result.resultCode, result.data!!)
        }
    }

    val topAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        topRecordLauncher.launch(mpm.createScreenCaptureIntent())
    }

    fun triggerScreenRecorderFlow() {
        when {
            recState.isRecording -> ScreenRecorderService.stop(context)
            recState.isCountdown -> ScreenRecorderService.cancelCountdown(context)
            else -> {
                val recCfg = uiState.preferences.recorderSettings
                val needsAudio = recCfg.recordInternalAudio || recCfg.recordMicAudio
                val hasAudio = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (needsAudio && !hasAudio) {
                    topAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else {
                    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    topRecordLauncher.launch(mpm.createScreenCaptureIntent())
                }
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(externalRecordTrigger, uiState.prefsLoaded) {
        if (externalRecordTrigger && uiState.prefsLoaded) {
            onConsumeRecordTrigger()
            if (!recState.isRecording && !recState.isCountdown) {
                triggerScreenRecorderFlow()
            }
        }
    }

    val isFullScreenSubpage = currentRoute == ROUTE_DEVICE_INFO

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp && !isFullScreenSubpage

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                if (isFullScreenSubpage) return@Scaffold
                val overlayOn = uiState.preferences.overlayActive && canDraw
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "VanguardPulse",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan
                        )
                    },
                    actions = {
                        // Quick Screen Recorder Pill
                        val recColor = when {
                            recState.isCountdown || recState.isPaused -> TacticalAmber
                            recState.isRecording -> CrimsonMiss
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            onClick = { triggerScreenRecorderFlow() },
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                recState.isCountdown || recState.isPaused -> TacticalAmber.copy(alpha = 0.2f)
                                recState.isRecording -> CrimsonMiss.copy(alpha = 0.2f)
                                else -> TacticalSurface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (recState.isRecording || recState.isCountdown) recColor else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .testTag("topbar_record_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (recState.isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                                    contentDescription = "Toggle Screen Recorder",
                                    tint = recColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = when {
                                        recState.isCountdown -> "REC ${recState.countdownSeconds}s"
                                        recState.isRecording && recState.isPaused -> "PAUSED"
                                        recState.isRecording -> "REC ${RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L)}"
                                        else -> "REC"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = recColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Quick Floating Monitor HUD Pill
                        Surface(
                            onClick = {
                                if (!canDraw) {
                                    DeviceControlManager.openOverlayPermission(context)
                                } else if (overlayOn) {
                                    FloatingOverlayService.stop(context)
                                    viewModel.setOverlayActiveFlag(false)
                                } else {
                                    FloatingOverlayService.start(context)
                                    viewModel.setOverlayActiveFlag(true)
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (overlayOn) CyanContainer else TacticalSurface,
                            border = BorderStroke(
                                1.dp,
                                if (overlayOn) ElectricCyan else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .testTag("topbar_overlay_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = "Toggle monitor overlay",
                                    tint = if (overlayOn) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (overlayOn) "HUD ON" else "HUD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (overlayOn) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = TacticalSurface
                    )
                )
            },
            bottomBar = {
                if (!useRail && !isFullScreenSubpage) {
                    NavigationBar(containerColor = TacticalSurface) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = TacticalSurface) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_MONITOR,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        composable(ROUTE_MONITOR) {
                            MonitorDashboardScreen(
                                uiState = uiState,
                                onSetOverlayActive = viewModel::setOverlayActiveFlag,
                                onSetOverlayAutoEnable = viewModel::setOverlayAutoEnable,
                                onTryAutoEnableHud = viewModel::tryAutoEnableHudOnMonitor,
                                onTriggerScreenRecorder = { triggerScreenRecorderFlow() },
                                onOpenFullDeviceInfo = { navController.navigate(ROUTE_DEVICE_INFO) },
                                onApplyCrosshairConfig = viewModel::applyCrosshairConfig,
                                onSetOverlayShowPing = viewModel::setOverlayShowPing,
                                onSetOverlayBubbleIcon = viewModel::setOverlayBubbleIcon,
                                onUpdateMonitorHudConfig = viewModel::updateMonitorHudConfig
                            )
                        }
                        composable(ROUTE_LIVE_GAME) {
                            LiveGamePracticeScreen(
                                uiState = uiState,
                                onSetOverlayActive = viewModel::setOverlayActiveFlag,
                                onEnableOverlayCenterReticle = viewModel::setOverlayCenterReticle,
                                onSaveGameProfile = viewModel::saveGameProfile,
                                onAddGameProfiles = viewModel::addGameProfiles,
                                onRemoveGameProfile = viewModel::removeGameProfile,
                                onApplyGameLaunchSetup = viewModel::applyGameLaunchSetup,
                                onApplySetupToAllGames = viewModel::applySetupToAllGames,
                                onSetAutoScanGamesEnabled = viewModel::setAutoScanGamesEnabled,
                                onSetAutoOverlayForGamesEnabled = viewModel::setAutoOverlayForGamesEnabled
                            )
                        }
                        composable(ROUTE_DEVICE) {
                            DeviceAndRecorderScreen(
                                uiState = uiState,
                                onSetOverlayActive = viewModel::setOverlayActiveFlag,
                                onUpdateRecorderSettings = viewModel::updateRecorderSettings,
                                onSetSnapAssistOptIn = viewModel::toggleDraftSnapAssist,
                                onSetSnapAssistStrength = viewModel::setSnapAssistStrength,
                                onSetDeadzoneRadius = viewModel::setDeadzoneRadius,
                                onSetSmoothingCurve = viewModel::setSmoothingCurve,
                                onSetSmoothingStrength = viewModel::setSmoothingStrength,
                                onSetSmoothingCurveExponent = viewModel::setSmoothingCurveExponent,
                                onResetAimTuningDefaults = viewModel::resetAimTuningDefaults,
                                onUpdateReminders = viewModel::updateReminders,
                                onClearAllData = viewModel::clearAllLocalData
                            )
                        }
                        composable(ROUTE_DEVICE_INFO) {
                            FullDeviceInfoScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
