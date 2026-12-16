package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.device.DeviceControlManager
import com.example.device.DeviceSnapshot
import com.example.overlay.FloatingOverlayService
import com.example.overlay.OverlayBubbleIcon
import com.example.recorder.RecordedVideoStore
import com.example.recorder.ScreenRecorderMonitorState
import com.example.recorder.ScreenRecorderService
import com.example.telemetry.FpsMeter
import com.example.telemetry.LiveFrameTelemetry
import com.example.telemetry.WindowFrameMetricsMeter
import com.example.ui.VanguardUiState
import com.example.ui.components.CrosshairColorPalette
import com.example.ui.components.CrosshairPreviewBox
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CrimsonMiss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurfaceElevated
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val HudAccentPalette = listOf(
    0xFF00E5FFL,
    0xFF00E676L,
    0xFFFF9100L,
    0xFFFF3B5CL,
    0xFFF1F5F9L
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonitorDashboardScreen(
    uiState: VanguardUiState,
    onSetOverlayActive: (Boolean) -> Unit,
    onSetOverlayAutoEnable: (Boolean) -> Unit = {},
    onTryAutoEnableHud: (Boolean, Boolean, Boolean) -> Boolean = { _, _, _ -> false },
    onTriggerScreenRecorder: () -> Unit = {},
    onOpenFullDeviceInfo: () -> Unit = {},
    onApplyCrosshairConfig: (CrosshairConfig) -> Unit = {},
    onSetOverlayShowPing: (Boolean) -> Unit = {},
    onSetOverlayBubbleIcon: (String) -> Unit = {},
    onUpdateMonitorHudConfig: (
        showFps: Boolean,
        showBattery: Boolean,
        showRam: Boolean,
        showNetwork: Boolean,
        showTimer: Boolean,
        showQuickControls: Boolean,
        showCastTelemetry: Boolean,
        showCenterReticle: Boolean,
        startMinimized: Boolean,
        compactMode: Boolean,
        opacity: Float,
        accentColorArgb: Long
    ) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = uiState.preferences
    val recState by ScreenRecorderMonitorState.state.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val isLowRam = remember { DeviceControlManager.isLowRamDevice(context) }
    var snapshot by remember { mutableStateOf(DeviceSnapshot(canDrawOverlays = android.provider.Settings.canDrawOverlays(context))) }
    var windowTelemetry by remember { mutableStateOf(LiveFrameTelemetry(displayRefreshHz = snapshot.displayRefreshHz)) }
    var showCrosshairSettings by remember { mutableStateOf(true) }
    var showHudFeatures by remember { mutableStateOf(true) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val crosshair = prefs.crosshairConfig
    val hsvArray = remember { FloatArray(3) }
    android.graphics.Color.colorToHSV(crosshair.colorArgb.toInt(), hsvArray)
    var customHue by remember(crosshair.colorArgb) { mutableFloatStateOf(hsvArray[0]) }

    // Refresh real device snapshot on resume off the main thread
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val next = withContext(Dispatchers.IO) { DeviceControlManager.readSnapshot(context) }
                    if (next != snapshot) snapshot = next
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val intervalMs = if (isLowRam) 2500L else 1500L
        while (true) {
            val next = withContext(Dispatchers.IO) { DeviceControlManager.readSnapshot(context) }
            if (next != snapshot) snapshot = next
            delay(intervalMs)
        }
    }

    // Real Window FrameMetrics FPS inside app
    DisposableEffect(context) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        val window = activity?.window
        if (window != null) {
            val meter = WindowFrameMetricsMeter(window) { sample ->
                windowTelemetry = sample
            }
            meter.start()
            onDispose { meter.stop() }
        } else {
            val fallback = FpsMeter(context = context, windowMillis = 600L) { sample ->
                windowTelemetry = sample
            }
            fallback.start()
            onDispose { fallback.stop() }
        }
    }

    fun pushHudUpdate(
        showFps: Boolean = prefs.overlayShowFps,
        showBattery: Boolean = prefs.overlayShowBattery,
        showRam: Boolean = prefs.overlayShowRam,
        showNetwork: Boolean = prefs.overlayShowNetwork,
        showTimer: Boolean = prefs.overlayShowTimer,
        showQuickControls: Boolean = prefs.overlayShowQuickControls,
        showCastTelemetry: Boolean = prefs.overlayShowCastTelemetry,
        showCenterReticle: Boolean = prefs.overlayShowCenterReticle,
        startMinimized: Boolean = prefs.overlayStartMinimized,
        compactMode: Boolean = prefs.overlayCompactMode,
        opacity: Float = prefs.overlayOpacity,
        accentColorArgb: Long = prefs.overlayAccentColorArgb
    ) {
        onUpdateMonitorHudConfig(
            showFps,
            showBattery,
            showRam,
            showNetwork,
            showTimer,
            showQuickControls,
            showCastTelemetry,
            showCenterReticle,
            startMinimized,
            compactMode,
            opacity,
            accentColorArgb
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        feedbackMessage?.let { msg ->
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

        // 1. Live Real-Time Device Telemetry Grid
        TacticalCard(borderColor = ElectricCyan.copy(alpha = 0.45f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Live Device Monitor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${snapshot.displayRefreshHz}Hz Panel",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            val fpsTile: @Composable (Modifier) -> Unit = { m ->
                MonitorMetricTile(
                    icon = Icons.Filled.Speed,
                    label = "FPS",
                    value = if (windowTelemetry.measuredFps > 0) "${windowTelemetry.measuredFps} FPS" else "${snapshot.displayRefreshHz} Hz",
                    sub = if (windowTelemetry.measuredFps > 0) String.format("%.1f ms", windowTelemetry.avgFrameTimeMs) else "Refresh Rate",
                    accent = EmeraldHit,
                    modifier = m
                )
            }
            val ramTile: @Composable (Modifier) -> Unit = { m ->
                MonitorMetricTile(
                    icon = Icons.Filled.Memory,
                    label = "MEMORY",
                    value = "${snapshot.freeRamPercent}%",
                    sub = "${snapshot.freeRamMb} MB available",
                    accent = ElectricCyan,
                    modifier = m
                )
            }
            val batTile: @Composable (Modifier) -> Unit = { m ->
                MonitorMetricTile(
                    icon = Icons.Filled.BatteryChargingFull,
                    label = "BATTERY",
                    value = "${snapshot.batteryPercent}%",
                    sub = String.format("%.1f°C%s", snapshot.batteryTempC, if (snapshot.isCharging) " • Charging" else ""),
                    accent = TacticalAmber,
                    modifier = m
                )
            }
            val netTile: @Composable (Modifier) -> Unit = { m ->
                MonitorMetricTile(
                    icon = Icons.Filled.Wifi,
                    label = "NETWORK",
                    value = snapshot.networkLabel,
                    sub = when {
                        recState.isCountdown -> "Starts in ${recState.countdownSeconds}s"
                        recState.isRecording && recState.isPaused -> "Paused ${RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L)}"
                        recState.isRecording -> "REC ${RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L)}"
                        else -> "Recorder Ready"
                    },
                    accent = when {
                        recState.isCountdown || recState.isPaused -> TacticalAmber
                        recState.isRecording -> CrimsonMiss
                        snapshot.networkLabel == "Offline" -> CrimsonMiss
                        else -> ElectricCyan
                    },
                    modifier = m
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 560.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        fpsTile(Modifier.weight(1f))
                        ramTile(Modifier.weight(1f))
                        batTile(Modifier.weight(1f))
                        netTile(Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            fpsTile(Modifier.weight(1f))
                            ramTile(Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            batTile(Modifier.weight(1f))
                            netTile(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Responsive Primary Actions: Screen Recorder & Device Info
        val recorderAction: @Composable (Modifier) -> Unit = { btnModifier ->
            when {
                recState.isCountdown -> {
                    Button(
                        onClick = { ScreenRecorderService.cancelCountdown(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = Color(0xFF1A1200)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = btnModifier
                            .height(60.dp)
                            .testTag("dashboard_screen_recorder_button")
                    ) {
                        Icon(Icons.Filled.FiberManualRecord, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cancel Start (${recState.countdownSeconds}s)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                recState.isRecording -> {
                    Row(
                        modifier = btnModifier,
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(60.dp)
                                .testTag("dashboard_recorder_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (recState.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (recState.isPaused) "Resume" else "Pause",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = { ScreenRecorderService.stop(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(60.dp)
                                .testTag("dashboard_screen_recorder_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Stop ${RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
                else -> {
                    Button(
                        onClick = onTriggerScreenRecorder,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001E24)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = btnModifier
                            .height(60.dp)
                            .testTag("dashboard_screen_recorder_button")
                    ) {
                        Icon(Icons.Filled.FiberManualRecord, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Screen Recorder",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val deviceInfoButton: @Composable (Modifier) -> Unit = { btnModifier ->
            OutlinedButton(
                onClick = onOpenFullDeviceInfo,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                modifier = btnModifier
                    .height(56.dp)
                    .testTag("dashboard_full_device_info_button")
            ) {
                Icon(Icons.Filled.PermDeviceInformation, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Device Info",
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth >= 540.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    recorderAction(Modifier.weight(1.2f))
                    deviceInfoButton(Modifier.weight(0.9f).height(60.dp))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    recorderAction(Modifier.fillMaxWidth())
                    deviceInfoButton(Modifier.fillMaxWidth())
                }
            }
        }

        // 2. Floating HUD Overlay Settings + Crosshair Style & Color
        TacticalCard(borderColor = if (prefs.overlayActive && snapshot.canDrawOverlays) ElectricCyan else TacticalBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Layers, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Floating HUD",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Displays a compact icon when minimized. Tap to expand controls.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = prefs.overlayActive && snapshot.canDrawOverlays,
                    onCheckedChange = { enable ->
                        if (enable) {
                            if (!snapshot.canDrawOverlays) {
                                DeviceControlManager.openOverlayPermission(context)
                            } else {
                                FloatingOverlayService.start(context)
                                onSetOverlayActive(true)
                            }
                        } else {
                            FloatingOverlayService.stop(context)
                            onSetOverlayActive(false)
                        }
                    },
                    modifier = Modifier.testTag("floating_overlay_switch"),
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF001E24), checkedTrackColor = ElectricCyan)
                )
            }

            if (!snapshot.canDrawOverlays) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { DeviceControlManager.openOverlayPermission(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_overlay_permission_button")
                ) {
                    Text("Allow Display Over Other Apps")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-Open HUD", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Shows the floating HUD when monitoring or recording starts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = prefs.overlayAutoEnableOnCastAndMonitor,
                    onCheckedChange = { enable ->
                        onSetOverlayAutoEnable(enable)
                    },
                    modifier = Modifier.testTag("auto_enable_hud_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Start Minimized", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = prefs.overlayStartMinimized,
                    onCheckedChange = { pushHudUpdate(startMinimized = it) }
                )
            }

            // Crosshair Style & Color Picker inside Floating HUD Settings
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showCrosshairSettings = !showCrosshairSettings }
                    .testTag("toggle_hud_crosshair_settings"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Crosshair Style & Color",
                        style = MaterialTheme.typography.titleSmall,
                        color = TacticalAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = if (showCrosshairSettings) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showCrosshairSettings) "Collapse crosshair settings" else "Expand crosshair settings",
                    tint = TacticalAmber
                )
            }

            AnimatedVisibility(visible = showCrosshairSettings) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CrosshairPreviewBox(
                            config = crosshair,
                            modifier = Modifier
                                .size(76.dp)
                                .testTag("hud_crosshair_preview")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Show Center Crosshair", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Switch(
                                    checked = prefs.overlayShowCenterReticle,
                                    onCheckedChange = { pushHudUpdate(showCenterReticle = it) },
                                    modifier = Modifier.testTag("hud_center_crosshair_switch")
                                )
                            }
                            Text(
                                text = "${crosshair.style.label} • ${String.format("%.1f", crosshair.thicknessDp)}dp",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Crosshair Shape", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CrosshairStyle.entries.forEach { style ->
                            FilterChip(
                                selected = crosshair.style == style,
                                onClick = {
                                    onApplyCrosshairConfig(crosshair.copy(style = style))
                                },
                                label = { Text(style.label) },
                                modifier = Modifier.testTag("hud_crosshair_shape_${style.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanContainer,
                                    selectedLabelColor = ElectricCyan
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = Color(crosshair.colorArgb), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Crosshair Color", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = String.format("#%06X", crosshair.colorArgb and 0xFFFFFFL),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(crosshair.colorArgb)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CrosshairColorPalette.forEachIndexed { idx, swatch ->
                            val swatchArgb = (swatch.toArgb().toLong() and 0x00FFFFFFL) or 0xFF000000L
                            val selected = crosshair.colorArgb == swatchArgb
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) Color.White else TacticalBorder,
                                        shape = CircleShape
                                    )
                                    .testTag("hud_crosshair_color_$idx")
                                    .clickable {
                                        onApplyCrosshairConfig(crosshair.copy(colorArgb = swatchArgb))
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Custom Color Hue", style = MaterialTheme.typography.bodySmall)
                        Text("${customHue.toInt()}°", style = MaterialTheme.typography.labelMedium, color = Color(crosshair.colorArgb))
                    }
                    Slider(
                        value = customHue,
                        onValueChange = { newHue ->
                            customHue = newHue
                            val argbInt = android.graphics.Color.HSVToColor(floatArrayOf(newHue, 1f, 1f))
                            val unsignedLong = (argbInt.toLong() and 0x00FFFFFFL) or 0xFF000000L
                            onApplyCrosshairConfig(crosshair.copy(colorArgb = unsignedLong))
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(crosshair.colorArgb),
                            activeTrackColor = Color(crosshair.colorArgb)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Line Thickness", style = MaterialTheme.typography.bodySmall)
                        Text("${String.format("%.1f", crosshair.thicknessDp)} dp", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                    Slider(
                        value = crosshair.thicknessDp,
                        onValueChange = { onApplyCrosshairConfig(crosshair.copy(thicknessDp = it)) },
                        valueRange = 1.0f..6.0f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Center Gap & Size", style = MaterialTheme.typography.bodySmall)
                        Text("${String.format("%.1f", crosshair.gapDp)} dp", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                    Slider(
                        value = crosshair.gapDp,
                        onValueChange = { onApplyCrosshairConfig(crosshair.copy(gapDp = it)) },
                        valueRange = 0.0f..16.0f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Center Dot", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = crosshair.centerDotEnabled,
                            onCheckedChange = { onApplyCrosshairConfig(crosshair.copy(centerDotEnabled = it)) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dark High-Contrast Outline", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = crosshair.outlineEnabled,
                            onCheckedChange = { onApplyCrosshairConfig(crosshair.copy(outlineEnabled = it)) }
                        )
                    }
                }
            }

            // Expanded HUD Modules & Look
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showHudFeatures = !showHudFeatures },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HUD Modules & Appearance",
                    style = MaterialTheme.typography.titleSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = if (showHudFeatures) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showHudFeatures) "Collapse HUD modules" else "Expand HUD modules",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = showHudFeatures) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HudFeatureChip("FPS & Hz", prefs.overlayShowFps) {
                            pushHudUpdate(showFps = !prefs.overlayShowFps)
                        }
                        HudFeatureChip("RAM", prefs.overlayShowRam) {
                            pushHudUpdate(showRam = !prefs.overlayShowRam)
                        }
                        HudFeatureChip("Battery & Temp", prefs.overlayShowBattery) {
                            pushHudUpdate(showBattery = !prefs.overlayShowBattery)
                        }
                        HudFeatureChip("Network", prefs.overlayShowNetwork) {
                            pushHudUpdate(showNetwork = !prefs.overlayShowNetwork)
                        }
                        HudFeatureChip("Ping (ms)", prefs.overlayShowPing) {
                            onSetOverlayShowPing(!prefs.overlayShowPing)
                        }
                        HudFeatureChip("Recorder Timer", prefs.overlayShowCastTelemetry) {
                            pushHudUpdate(showCastTelemetry = !prefs.overlayShowCastTelemetry)
                        }
                        HudFeatureChip("Uptime Timer", prefs.overlayShowTimer) {
                            pushHudUpdate(showTimer = !prefs.overlayShowTimer)
                        }
                        HudFeatureChip("Quick Sliders", prefs.overlayShowQuickControls) {
                            pushHudUpdate(showQuickControls = !prefs.overlayShowQuickControls)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Minimized Bubble Icon",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverlayBubbleIcon.entries.forEach { preset ->
                            val selected = prefs.overlayBubbleIcon.equals(preset.key, ignoreCase = true)
                            Surface(
                                onClick = { onSetOverlayBubbleIcon(preset.key) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) CyanContainer else TacticalSurfaceElevated,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) ElectricCyan else TacticalBorder
                                ),
                                modifier = Modifier.testTag("bubble_icon_${preset.key}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF0A0F18))
                                            .border(1.dp, if (selected) ElectricCyan else TacticalBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(preset.drawableRes),
                                            contentDescription = preset.label,
                                            tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Compact HUD Panel", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = prefs.overlayCompactMode,
                            onCheckedChange = { pushHudUpdate(compactMode = it) }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("HUD Border Accent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HudAccentPalette.forEach { argb ->
                            val selected = prefs.overlayAccentColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) Color.White else TacticalBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { pushHudUpdate(accentColorArgb = argb) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("HUD Transparency (Opacity)", style = MaterialTheme.typography.bodySmall)
                        Text("${(prefs.overlayOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                    Slider(
                        value = prefs.overlayOpacity.coerceIn(0.30f, 1.0f),
                        onValueChange = { pushHudUpdate(opacity = it) },
                        valueRange = 0.30f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun HudFeatureChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = CyanContainer,
            selectedLabelColor = ElectricCyan
        )
    )
}

@Composable
internal fun MonitorMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(TacticalSurfaceElevated, RoundedCornerShape(10.dp))
            .border(1.dp, TacticalBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
