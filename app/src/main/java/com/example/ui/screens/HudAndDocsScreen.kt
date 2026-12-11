package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CrosshairStyle
import com.example.notifications.OfflineReminderScheduler
import com.example.overlay.FloatingOverlayService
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HudAndDocsScreen(
    uiState: VanguardUiState,
    onUpdateOverlayFields: (Boolean, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onSetOverlayActive: (Boolean) -> Unit,
    onSetCrosshairStyle: (CrosshairStyle) -> Unit,
    onSetCrosshairColorIndex: (Int) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetDailyGoal: (Int) -> Unit,
    onUpdateReminders: (Boolean, Int, Int, Boolean) -> Unit,
    onToggleSnapAssistOptIn: (Boolean) -> Unit,
    onOpenCrosshairLab: () -> Unit,
    onClearAllData: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = uiState.preferences

    var canDrawOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    var showClearDialog by remember { mutableStateOf(false) }
    var testNotifMessage by remember { mutableStateOf<String?>(null) }
    var showGuideDetails by remember { mutableStateOf(false) }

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
            testNotifMessage = "Notification permission granted & local reminders scheduled."
        }
    }

    // Re-check overlay permission when returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlay = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Optional Floating Training HUD Card (WindowManager)
        TacticalCard(borderColor = if (prefs.overlayActive) ElectricCyan else TacticalBorder) {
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
                            text = "Gaming Display Overlay",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Shows a draggable center crosshair, timer, and live Display Hz / Frame-Pace meter over your screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = prefs.overlayActive && canDrawOverlay,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) {
                            if (!canDrawOverlay) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            } else {
                                FloatingOverlayService.start(context)
                                onSetOverlayActive(true)
                            }
                        } else {
                            FloatingOverlayService.stop(context)
                            onSetOverlayActive(false)
                        }
                    },
                    modifier = Modifier.testTag("floating_overlay_switch")
                )
            }

            if (!canDrawOverlay) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_overlay_permission_button")
                ) {
                    Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Allow Display Over Other Apps")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Choose What Appears On Screen",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OverlayCueToggleRow(
                label = "Live Display Hz, Frame Pace & Free RAM",
                checked = prefs.overlayShowFps,
                onCheckedChange = {
                    onUpdateOverlayFields(
                        prefs.overlayShowTimer,
                        prefs.overlayShowStats,
                        prefs.overlayShowCrosshairCue,
                        prefs.overlayShowPracticeCue,
                        prefs.overlayShowCenterReticle,
                        it
                    )
                }
            )
            Text(
                text = "In-app drills measure true GPU/UI FrameMetrics. Over other apps, Android blocks reading a game's private GPU FPS without root/ADB, so the overlay measures real Display Hz, VSYNC pacing, frame drops, and free RAM.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 36.dp, bottom = 6.dp)
            )
            OverlayCueToggleRow(
                label = "Center Crosshair (Touch Pass-Through)",
                checked = prefs.overlayShowCenterReticle,
                onCheckedChange = {
                    onUpdateOverlayFields(
                        prefs.overlayShowTimer,
                        prefs.overlayShowStats,
                        prefs.overlayShowCrosshairCue,
                        prefs.overlayShowPracticeCue,
                        it,
                        prefs.overlayShowFps
                    )
                }
            )
            OverlayCueToggleRow(
                label = "Warmup Timer",
                checked = prefs.overlayShowTimer,
                onCheckedChange = {
                    onUpdateOverlayFields(
                        it,
                        prefs.overlayShowStats,
                        prefs.overlayShowCrosshairCue,
                        prefs.overlayShowPracticeCue,
                        prefs.overlayShowCenterReticle,
                        prefs.overlayShowFps
                    )
                }
            )
            OverlayCueToggleRow(
                label = "Local Session Stats",
                checked = prefs.overlayShowStats,
                onCheckedChange = {
                    onUpdateOverlayFields(
                        prefs.overlayShowTimer,
                        it,
                        prefs.overlayShowCrosshairCue,
                        prefs.overlayShowPracticeCue,
                        prefs.overlayShowCenterReticle,
                        prefs.overlayShowFps
                    )
                }
            )
            OverlayCueToggleRow(
                label = "Crosshair Placement Reminders",
                checked = prefs.overlayShowCrosshairCue,
                onCheckedChange = {
                    onUpdateOverlayFields(
                        prefs.overlayShowTimer,
                        prefs.overlayShowStats,
                        it,
                        prefs.overlayShowPracticeCue,
                        prefs.overlayShowCenterReticle,
                        prefs.overlayShowFps
                    )
                }
            )
            OverlayCueToggleRow(
                label = "Practice Breathing & Burst Cues",
                checked = prefs.overlayShowPracticeCue,
                onCheckedChange = {
                    onUpdateOverlayFields(
                        prefs.overlayShowTimer,
                        prefs.overlayShowStats,
                        prefs.overlayShowCrosshairCue,
                        it,
                        prefs.overlayShowCenterReticle,
                        prefs.overlayShowFps
                    )
                }
            )
        }

        // 2. Offline Daily Reminders & Streak Alerts
        TacticalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = TacticalAmber)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Offline Reminders & Streak Alerts",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Scheduled locally via Android AlarmManager—works offline with zero cloud push servers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_notification_permission_button")
                ) {
                    Text("Allow Training Reminder Notifications")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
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

            if (prefs.reminderEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Reminder Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(9 to 0, 12 to 30, 18 to 0, 19 to 0, 21 to 0).forEach { (h, m) ->
                        val selected = prefs.reminderHour == h && prefs.reminderMinute == m
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateReminders(true, h, m, prefs.streakAlertsEnabled) },
                            label = { Text(String.format("%02d:%02d", h, m)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Evening Streak-At-Risk Alert", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = prefs.streakAlertsEnabled,
                    onCheckedChange = {
                        onUpdateReminders(prefs.reminderEnabled, prefs.reminderHour, prefs.reminderMinute, it)
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Daily Drill Goal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5, 8).forEach { goal ->
                    FilterChip(
                        selected = prefs.dailyGoalSessions == goal,
                        onClick = { onSetDailyGoal(goal) },
                        label = { Text("$goal/day") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        OfflineReminderScheduler.sendNotificationNow(
                            context = context,
                            title = "Vanguard Aim: Warmup Ready",
                            body = "Streak: ${prefs.currentStreakDays} days. Launch a 30s drill offline anytime!",
                            notificationId = 5099
                        )
                        testNotifMessage = "Local reminder notification triggered."
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("test_notification_button")
            ) {
                Text("Send Instant Offline Notification Test")
            }

            testNotifMessage?.let { msg ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = msg, style = MaterialTheme.typography.bodySmall, color = EmeraldHit)
            }
        }

        // 3. Crosshair, Tactile & Safety Settings
        TacticalCard {
            Text(
                text = "RETICLE & TRAINING SETTINGS",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CrosshairPreviewBox(
                    config = prefs.crosshairConfig,
                    modifier = Modifier.size(72.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Crosshair Style", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CrosshairStyle.entries.forEach { style ->
                            FilterChip(
                                selected = prefs.crosshairStyle == style,
                                onClick = { onSetCrosshairStyle(style) },
                                label = { Text(style.label) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Quick Color Swatches", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CrosshairColorPalette.forEachIndexed { idx, color ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (prefs.crosshairColorIndex == idx) 3.dp else 1.dp,
                                color = if (prefs.crosshairColorIndex == idx) Color.White else TacticalBorder,
                                shape = CircleShape
                            )
                            .clickable { onSetCrosshairColorIndex(idx) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenCrosshairLab,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_crosshair_lab_button")
            ) {
                Text("Open Interactive Crosshair Lab (Gap, Thickness & HSV)")
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Haptic Hit Feedback", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = prefs.hapticsEnabled, onCheckedChange = onSetHapticsEnabled)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Snap Assist Training Aid (Opt-In)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Default OFF. In-app drill magnetic assist only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = prefs.snapAssistOptIn, onCheckedChange = onToggleSnapAssistOptIn)
            }
        }

        // 4. Collapsible Field Guide & Privacy Guarantee
        TacticalCard(borderColor = ElectricCyan.copy(alpha = 0.45f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showGuideDetails = !showGuideDetails }
                    .testTag("toggle_field_guide_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Book, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "How It Works & Privacy Guide",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Drills, offline AI coaching, and app isolation details",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (showGuideDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showGuideDetails) "Collapse guide" else "Expand guide",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = showGuideDetails) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    DocBlock(
                        title = "1. Practice Drills",
                        body = "• Target Tracking: Drag smoothly over moving targets.\n• Reaction Flicks: Tap targets quickly when they appear.\n• Sensitivity Calibration: Measure over-flick vs. under-flick bias.\n• Recoil Control Lab: Pull down smoothly against simulated spray drift."
                    )
                    DocBlock(
                        title = "2. On-Device AI Coach",
                        body = "Analyzes your local sessions on-device to classify your aiming profile and suggest your next drill."
                    )
                    DocBlock(
                        title = "3. Privacy & App Isolation",
                        body = "Vanguard Aim runs 100% offline with zero INTERNET permission. The display overlay only shows visual cues and never reads, taps, or controls other apps or games."
                    )
                    DocBlock(
                        title = "4. Optional In-App Snap Assist",
                        body = "Disabled by default. Works exclusively inside Vanguard Aim's own practice arena."
                    )
                }
            }
        }

        // 5. Local Data Reset
        TacticalCard(borderColor = CrimsonMiss.copy(alpha = 0.5f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = CrimsonMiss)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Local Data Control",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Erase all locally stored Room sessions and reset training streaks.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showClearDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonMiss),
                border = BorderStroke(1.dp, CrimsonMiss),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear Local Sessions & Reset")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Reset Local Telemetry?") },
            text = { Text("This permanently deletes all local drill history and resets your streak to 0.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllData()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonMiss)
                ) { Text("Clear Data") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun OverlayCueToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DocBlock(title: String, body: String) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = ElectricCyan,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
