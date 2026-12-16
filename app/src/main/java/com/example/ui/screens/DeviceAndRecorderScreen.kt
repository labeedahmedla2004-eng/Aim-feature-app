package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.SmoothingCurve
import com.example.device.DeviceControlManager
import com.example.device.DeviceSnapshot
import com.example.notifications.OfflineReminderScheduler
import com.example.overlay.FloatingOverlayService
import com.example.recorder.RecordedVideoItem
import com.example.recorder.RecordedVideoStore
import com.example.recorder.RecorderOrientation
import com.example.recorder.RecorderQuality
import com.example.recorder.RecorderResolutionCalculator
import com.example.recorder.RecorderResolutionTemplate
import com.example.recorder.RecorderSettings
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
import com.example.ui.theme.TacticalSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceAndRecorderScreen(
    uiState: VanguardUiState,
    onSetOverlayActive: (Boolean) -> Unit,
    onUpdateRecorderSettings: (RecorderSettings) -> Unit,
    onSetSnapAssistOptIn: (Boolean) -> Unit,
    onSetSnapAssistStrength: (Float) -> Unit,
    onSetDeadzoneRadius: (Float) -> Unit,
    onSetSmoothingCurve: (SmoothingCurve) -> Unit,
    onSetSmoothingStrength: (Float) -> Unit,
    onSetSmoothingCurveExponent: (Float) -> Unit,
    onResetAimTuningDefaults: () -> Unit,
    onUpdateReminders: (Boolean, Int, Int, Boolean) -> Unit,
    onClearAllData: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = uiState.preferences
    val recSettings = prefs.recorderSettings
    val recState by ScreenRecorderMonitorState.state.collectAsStateWithLifecycle()

    val isLowRam = remember { DeviceControlManager.isLowRamDevice(context) }
    var snapshot by remember { mutableStateOf(DeviceSnapshot()) }
    var brightnessSlider by remember(snapshot.brightness) { mutableFloatStateOf(snapshot.brightness.toFloat()) }
    var volumeSlider by remember(snapshot.mediaVolume) { mutableIntStateOf(snapshot.mediaVolume) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val (nativeW, nativeH) = remember { RecorderResolutionCalculator.readDeviceNativeResolution(context) }
    val (resolvedW, resolvedH) = remember(nativeW, nativeH, recSettings) {
        RecorderResolutionCalculator.resolveDimensions(nativeW, nativeH, recSettings)
    }

    var customWidthInput by remember(recSettings.customWidth) { mutableStateOf(recSettings.customWidth.toString()) }
    var customHeightInput by remember(recSettings.customHeight) { mutableStateOf(recSettings.customHeight.toString()) }

    var savedVideos by remember { mutableStateOf<List<RecordedVideoItem>>(emptyList()) }

    fun reloadVideos() {
        scope.launch {
            savedVideos = withContext(Dispatchers.IO) {
                RecordedVideoStore.loadSavedRecordings(context)
            }
        }
    }

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        if (granted) {
            OfflineReminderScheduler.scheduleReminders(
                context = context,
                dailyEnabled = prefs.reminderEnabled,
                hour = prefs.reminderHour,
                minute = prefs.reminderMinute,
                streakAlertsEnabled = prefs.streakAlertsEnabled
            )
            feedbackMessage = "Reminder permission enabled."
        }
    }

    val screenRecordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenRecorderService.start(context, result.resultCode, result.data!!)
            feedbackMessage = "Screen Recorder started."
        } else {
            feedbackMessage = "Screen recording permission was declined."
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            feedbackMessage = "Audio permission denied — recording video only."
        }
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenRecordLauncher.launch(mpm.createScreenCaptureIntent())
    }

    fun startRecordingFlow() {
        val wantsAudio = recSettings.recordInternalAudio || recSettings.recordMicAudio
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (wantsAudio && !hasAudioPerm) {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenRecordLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val next = withContext(Dispatchers.IO) { DeviceControlManager.readSnapshot(context) }
                    if (next != snapshot) snapshot = next
                }
                reloadVideos()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(recState.isRecording, recState.lastSavedUri) {
        if (!recState.isRecording) {
            delay(350L)
            reloadVideos()
        }
    }

    LaunchedEffect(Unit) {
        reloadVideos()
        val intervalMs = if (isLowRam) 2800L else 1800L
        while (true) {
            val next = withContext(Dispatchers.IO) { DeviceControlManager.readSnapshot(context) }
            if (next != snapshot) snapshot = next
            delay(intervalMs)
        }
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

        // 1. Screen Recorder
        TacticalCard(
            borderColor = when {
                recState.isCountdown || recState.isPaused -> TacticalAmber
                recState.isRecording -> CrimsonMiss
                else -> ElectricCyan.copy(alpha = 0.45f)
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (recState.isRecording) Icons.Filled.FiberManualRecord else Icons.Filled.Videocam,
                        contentDescription = null,
                        tint = when {
                            recState.isCountdown || recState.isPaused -> TacticalAmber
                            recState.isRecording -> CrimsonMiss
                            else -> ElectricCyan
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Screen Recorder",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                recState.isCountdown -> "Starting in ${recState.countdownSeconds}s • ${recState.width}×${recState.height}"
                                recState.isRecording && recState.isPaused -> "PAUSED ${RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L)} • ${recState.width}×${recState.height}"
                                recState.isRecording -> "REC ${RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L)} • ${recState.width}×${recState.height} @ ${recState.fps} FPS"
                                else -> "Native: ${nativeW}×${nativeH} • Output: ${resolvedW}×${resolvedH} @ ${recSettings.fps} FPS"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                recState.isCountdown || recState.isPaused -> TacticalAmber
                                recState.isRecording -> CrimsonMiss
                                else -> ElectricCyan
                            }
                        )
                    }
                }
            }

            recState.statusMessage?.let { status ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (recState.isRecording && !recState.isPaused) EmeraldHit else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (recState.isCountdown) {
                Surface(
                    color = TacticalAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recording starts in ${recState.countdownSeconds}s",
                            style = MaterialTheme.typography.titleSmall,
                            color = TacticalAmber,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${recState.countdownSeconds}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TacticalAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { ScreenRecorderService.cancelCountdown(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Cancel Countdown")
                }
            } else if (recState.isRecording) {
                val activeColor = if (recState.isPaused) TacticalAmber else CrimsonMiss
                Surface(
                    color = activeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, activeColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (recState.isPaused) "PAUSED" else "RECORDING",
                                style = MaterialTheme.typography.labelSmall,
                                color = activeColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${recState.audioModeLabel} • Movies/VanguardPulse",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = RecordedVideoStore.formatDuration(recState.elapsedSeconds * 1000L),
                            style = MaterialTheme.typography.titleLarge,
                            color = activeColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                            .height(50.dp)
                            .testTag("recorder_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (recState.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (recState.isPaused) "Resume" else "Pause", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { ScreenRecorderService.stop(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(50.dp)
                            .testTag("stop_screen_record_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop & Save", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            } else {
                Text("Resolution Template", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecorderResolutionTemplate.entries.forEach { tpl ->
                        FilterChip(
                            selected = recSettings.template == tpl,
                            onClick = { onUpdateRecorderSettings(recSettings.copy(template = tpl)) },
                            label = { Text(tpl.label) },
                            modifier = Modifier.testTag("rec_template_${tpl.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                if (recSettings.template == RecorderResolutionTemplate.CUSTOM) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customWidthInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                customWidthInput = digits
                                digits.toIntOrNull()?.let { w ->
                                    if (w >= 240) {
                                        onUpdateRecorderSettings(recSettings.copy(customWidth = w.coerceIn(240, 3840)))
                                    }
                                }
                            },
                            label = { Text("Width") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val nextW = recSettings.customHeight
                                val nextH = recSettings.customWidth
                                customWidthInput = nextW.toString()
                                customHeightInput = nextH.toString()
                                onUpdateRecorderSettings(recSettings.copy(customWidth = nextW, customHeight = nextH))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = "Swap width and height", tint = ElectricCyan)
                        }
                        OutlinedTextField(
                            value = customHeightInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                customHeightInput = digits
                                digits.toIntOrNull()?.let { h ->
                                    if (h >= 240) {
                                        onUpdateRecorderSettings(recSettings.copy(customHeight = h.coerceIn(240, 3840)))
                                    }
                                }
                            },
                            label = { Text("Height") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "Encoder-aligned custom size: ${resolvedW}×${resolvedH}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Orientation & Frame Rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecorderOrientation.entries.forEach { ori ->
                        FilterChip(
                            selected = recSettings.orientation == ori,
                            onClick = { onUpdateRecorderSettings(recSettings.copy(orientation = ori)) },
                            label = { Text(ori.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                    listOf(30, 60).forEach { fpsOpt ->
                        FilterChip(
                            selected = recSettings.fps == fpsOpt,
                            onClick = { onUpdateRecorderSettings(recSettings.copy(fps = fpsOpt)) },
                            label = { Text("$fpsOpt FPS") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = EmeraldHit
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Video Bitrate Quality", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecorderQuality.entries.forEach { q ->
                        FilterChip(
                            selected = recSettings.quality == q,
                            onClick = { onUpdateRecorderSettings(recSettings.copy(quality = q)) },
                            label = { Text(q.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("Internal Game Audio", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Captures in-game sound on Android 10+",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = recSettings.recordInternalAudio,
                        onCheckedChange = { onUpdateRecorderSettings(recSettings.copy(recordInternalAudio = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text("Microphone Audio", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "Mix your voice commentary into recording",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = recSettings.recordMicAudio,
                        onCheckedChange = { onUpdateRecorderSettings(recSettings.copy(recordMicAudio = it)) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { startRecordingFlow() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = Color(0xFF001E24)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("start_screen_record_button")
                ) {
                    Icon(Icons.Filled.FiberManualRecord, contentDescription = null, tint = Color(0xFFB71C1C))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Recording (${resolvedW}×${resolvedH})", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Saved Recordings Gallery List
        TacticalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Saved Recordings (${savedVideos.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Saved in Movies/VanguardPulse (Gallery)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { reloadVideos() },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh recordings", tint = ElectricCyan)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (savedVideos.isEmpty()) {
                Surface(
                    color = TacticalSurfaceElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No recordings saved yet. Choose a resolution preset above and select Screen Recorder to start.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    savedVideos.forEach { video ->
                        Surface(
                            color = TacticalSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TacticalBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = video.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val resText = if (video.width > 0 && video.height > 0) "${video.width}×${video.height} • " else ""
                                    val durText = if (video.durationMs > 0) "${RecordedVideoStore.formatDuration(video.durationMs)} • " else ""
                                    Text(
                                        text = "$resText$durText${RecordedVideoStore.formatSize(video.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (!RecordedVideoStore.openRecording(context, video)) {
                                            feedbackMessage = "No video player found to open recording."
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${video.displayName}", tint = EmeraldHit)
                                }
                                IconButton(
                                    onClick = { RecordedVideoStore.shareRecording(context, video) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share ${video.displayName}", tint = ElectricCyan)
                                }
                                IconButton(
                                    onClick = {
                                        if (RecordedVideoStore.deleteRecording(context, video)) {
                                            reloadVideos()
                                            feedbackMessage = "Deleted ${video.displayName}"
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete ${video.displayName}", tint = CrimsonMiss)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Real Device Settings Control
        TacticalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = TacticalAmber)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Device Settings Control",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Adjusts system display, audio, and focus settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!snapshot.canWriteSettings) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { DeviceControlManager.openWriteSettingsPermission(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = TacticalAmber, contentColor = Color(0xFF291700)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_write_settings_button")
                ) {
                    Text("Allow System Settings Access", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Brightness6, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Screen Brightness", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = "${((brightnessSlider / 255f) * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
            }
            Slider(
                value = brightnessSlider,
                onValueChange = { newVal ->
                    brightnessSlider = newVal
                    if (snapshot.canWriteSettings) {
                        DeviceControlManager.setBrightness(context, newVal.roundToInt())
                    }
                },
                onValueChangeFinished = {
                    if (!snapshot.canWriteSettings) {
                        DeviceControlManager.openWriteSettingsPermission(context)
                    } else {
                        snapshot = DeviceControlManager.readSnapshot(context)
                    }
                },
                valueRange = 10f..255f,
                colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Adaptive / Auto Brightness", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = snapshot.autoBrightness,
                    onCheckedChange = { enable ->
                        if (!snapshot.canWriteSettings) {
                            DeviceControlManager.openWriteSettingsPermission(context)
                        } else {
                            DeviceControlManager.setAutoBrightness(context, enable)
                            snapshot = DeviceControlManager.readSnapshot(context)
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ScreenRotation, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Auto-Rotate Screen", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(
                    checked = snapshot.autoRotate,
                    onCheckedChange = { enable ->
                        if (!snapshot.canWriteSettings) {
                            DeviceControlManager.openWriteSettingsPermission(context)
                        } else {
                            DeviceControlManager.setAutoRotate(context, enable)
                            snapshot = DeviceControlManager.readSnapshot(context)
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Screen Timeout (Keep Awake for Games)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            val timeoutOptions = listOf(
                30_000 to "30s",
                60_000 to "1m",
                120_000 to "2m",
                300_000 to "5m",
                600_000 to "10m"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                timeoutOptions.forEach { (ms, label) ->
                    FilterChip(
                        selected = snapshot.screenTimeoutMs == ms,
                        onClick = {
                            if (!snapshot.canWriteSettings) {
                                DeviceControlManager.openWriteSettingsPermission(context)
                            } else {
                                DeviceControlManager.setScreenTimeoutMs(context, ms)
                                snapshot = DeviceControlManager.readSnapshot(context)
                            }
                        },
                        label = { Text(label) },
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
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = EmeraldHit, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Media & Game Volume", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    text = "$volumeSlider / ${snapshot.mediaMaxVolume}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldHit
                )
            }
            Slider(
                value = volumeSlider.toFloat(),
                onValueChange = { valFloat ->
                    val next = valFloat.roundToInt()
                    volumeSlider = next
                    DeviceControlManager.setMediaVolume(context, next)
                },
                valueRange = 0f..snapshot.mediaMaxVolume.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(thumbColor = EmeraldHit, activeTrackColor = EmeraldHit)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.DoNotDisturbOn, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text("Do Not Disturb", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (snapshot.canManageDnd) "Silence notifications during gameplay" else "Requires Do Not Disturb access",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = snapshot.dndEnabled && snapshot.canManageDnd,
                    onCheckedChange = { enable ->
                        if (!snapshot.canManageDnd) {
                            DeviceControlManager.openDndPolicyPermission(context)
                        } else {
                            DeviceControlManager.setDndEnabled(context, enable)
                            snapshot = DeviceControlManager.readSnapshot(context)
                        }
                    }
                )
            }
        }

        // 4. Aim Response & Opt-In Assist Tuning
        AimTuningCard(
            prefs = prefs,
            onSetSnapAssistOptIn = onSetSnapAssistOptIn,
            onSetSnapAssistStrength = onSetSnapAssistStrength,
            onSetDeadzoneRadius = onSetDeadzoneRadius,
            onSetSmoothingCurve = onSetSmoothingCurve,
            onSetSmoothingStrength = onSetSmoothingStrength,
            onSetSmoothingCurveExponent = onSetSmoothingCurveExponent,
            onResetDefaults = {
                onResetAimTuningDefaults()
                feedbackMessage = "Aim response settings reset to defaults."
            }
        )

        // 5. Collapsible Reminders & Local Reset
        TacticalCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showMoreOptions = !showMoreOptions },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Reminders & App Data",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = if (showMoreOptions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showMoreOptions) "Collapse" else "Expand",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = showMoreOptions) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Allow Reminder Notifications")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Daily Practice Reminder", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = prefs.reminderEnabled,
                            onCheckedChange = {
                                onUpdateReminders(it, prefs.reminderHour, prefs.reminderMinute, prefs.streakAlertsEnabled)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonMiss),
                        border = BorderStroke(1.dp, CrimsonMiss),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Local App Data")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Reset Local Data?") },
            text = { Text("This deletes saved sessions and resets local preferences.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllData()
                        showClearDialog = false
                        feedbackMessage = "Local app data reset."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss)
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}
