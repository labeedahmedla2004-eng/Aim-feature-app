package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DifficultyLevel
import com.example.data.model.DrillConfig
import com.example.data.model.DrillType
import com.example.data.model.RecoilGuidesCatalog
import com.example.ui.VanguardUiState
import com.example.ui.components.OfflineStatusStrip
import com.example.ui.components.TacticalCard
import com.example.ui.components.TrainingAidBadge
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainHubScreen(
    uiState: VanguardUiState,
    onSelectDrillType: (DrillType) -> Unit,
    onSelectDifficulty: (DifficultyLevel) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onTargetSizeChanged: (Float) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onSelectWeaponIndex: (Int) -> Unit,
    onToggleSnapAssist: (Boolean) -> Unit,
    onSnapStrengthChanged: (Float) -> Unit,
    onLaunchDrill: () -> Unit,
    onLaunchRecommended: () -> Unit,
    onLaunchQuickWarmup: (DrillConfig) -> Unit = { onLaunchRecommended() }
) {
    val prefs = uiState.preferences
    val config = uiState.draftDrillConfig
    var showCustomize by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OfflineStatusStrip()

        // 1. Daily Progress + 1-Tap Quick Warmup Hero
        TacticalCard(
            containerColor = CyanContainer.copy(alpha = 0.40f),
            borderColor = ElectricCyan.copy(alpha = 0.55f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your Daily Aim Goal",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = "${prefs.sessionsCompletedToday} of ${prefs.dailyGoalSessions} drills today",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = "Training streak",
                        tint = TacticalAmber
                    )
                    Text(
                        text = "${prefs.currentStreakDays}d Streak",
                        style = MaterialTheme.typography.titleSmall,
                        color = TacticalAmber,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = {
                    (prefs.sessionsCompletedToday.toFloat() / prefs.dailyGoalSessions.coerceAtLeast(1).toFloat())
                        .coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = if (prefs.sessionsCompletedToday >= prefs.dailyGoalSessions) EmeraldHit else ElectricCyan,
                trackColor = TacticalSurfaceElevated
            )

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    onLaunchQuickWarmup(
                        DrillConfig(
                            drillType = DrillType.REACTION,
                            difficulty = DifficultyLevel.OPERATIVE,
                            durationSeconds = 30,
                            snapAssistEnabled = prefs.snapAssistOptIn,
                            snapAssistStrength = prefs.snapAssistStrength
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = Color(0xFF001E24)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quick_warmup_button")
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Quick Warmup (30s)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 2. Smart Recommendation Card (Compact)
        TacticalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recommended For You",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = uiState.coachReport.recommendation.headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = uiState.coachReport.recommendation.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = onLaunchRecommended,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TacticalSurfaceElevated,
                        contentColor = ElectricCyan
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("launch_ai_recommended_button")
                ) {
                    Text("Play")
                }
            }
        }

        // 3. Practice Mode Picker
        Text(
            text = "Choose Practice Mode",
            style = MaterialTheme.typography.titleSmall,
            color = ElectricCyan,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DrillModeCard(
                    drillType = DrillType.TRACKING,
                    icon = Icons.Filled.Radar,
                    selected = config.drillType == DrillType.TRACKING,
                    onClick = { onSelectDrillType(DrillType.TRACKING) },
                    modifier = Modifier.weight(1f)
                )
                DrillModeCard(
                    drillType = DrillType.REACTION,
                    icon = Icons.Filled.Bolt,
                    selected = config.drillType == DrillType.REACTION,
                    onClick = { onSelectDrillType(DrillType.REACTION) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DrillModeCard(
                    drillType = DrillType.SENSITIVITY,
                    icon = Icons.Filled.Tune,
                    selected = config.drillType == DrillType.SENSITIVITY,
                    onClick = { onSelectDrillType(DrillType.SENSITIVITY) },
                    modifier = Modifier.weight(1f)
                )
                DrillModeCard(
                    drillType = DrillType.RECOIL,
                    icon = Icons.Filled.CenterFocusStrong,
                    selected = config.drillType == DrillType.RECOIL,
                    onClick = { onSelectDrillType(DrillType.RECOIL) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Weapon Recoil Profile Selector if Recoil Lab is active
        if (config.drillType == DrillType.RECOIL) {
            val activeWeapon = RecoilGuidesCatalog.guides[uiState.selectedWeaponIndex.coerceIn(0, 2)]
            TacticalCard(borderColor = TacticalAmber.copy(alpha = 0.5f)) {
                Text(
                    text = "Select Recoil Pattern",
                    style = MaterialTheme.typography.labelMedium,
                    color = TacticalAmber
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RecoilGuidesCatalog.guides.forEachIndexed { idx, guide ->
                        FilterChip(
                            selected = uiState.selectedWeaponIndex == idx,
                            onClick = { onSelectWeaponIndex(idx) },
                            label = { Text(guide.archetype) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TacticalAmber.copy(alpha = 0.2f),
                                selectedLabelColor = TacticalAmber
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = activeWeapon.compensationCue,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tip: ${activeWeapon.proTip}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 4. Primary Start Selected Drill Button (accessible without scrolling past sliders)
        Button(
            onClick = onLaunchDrill,
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = Color(0xFF001E24)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("launch_drill_button")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Start ${config.drillType.title} (${config.durationSeconds}s)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // 5. Collapsible Customization & Optional Snap Assist
        val snapSummary = if (prefs.snapAssistOptIn) "Snap Aid On" else "Snap Aid Off"
        TacticalCard(
            borderColor = if (prefs.snapAssistOptIn) TacticalAmber.copy(alpha = 0.65f) else TacticalBorder
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showCustomize = !showCustomize }
                    .testTag("toggle_drill_customize_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Drill (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${config.difficulty.label} • ${config.durationSeconds}s • ${String.format("%.1f", config.targetSizeScale)}x Target • $snapSummary",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (showCustomize) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showCustomize) "Collapse settings" else "Expand settings",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = showCustomize) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text("Difficulty", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DifficultyLevel.entries.forEach { level ->
                            FilterChip(
                                selected = config.difficulty == level,
                                onClick = { onSelectDifficulty(level) },
                                label = { Text(level.label) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanContainer,
                                    selectedLabelColor = ElectricCyan
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Duration", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 30, 45, 60).forEach { sec ->
                            FilterChip(
                                selected = config.durationSeconds == sec,
                                onClick = { onSelectDuration(sec) },
                                label = { Text("${sec}s") },
                                modifier = Modifier.weight(1f),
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Target Size", style = MaterialTheme.typography.bodyMedium)
                        Text("${String.format("%.2f", config.targetSizeScale)}x", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                    Slider(
                        value = config.targetSizeScale,
                        onValueChange = onTargetSizeChanged,
                        valueRange = 0.7f..1.35f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Target Speed / Recoil Kick", style = MaterialTheme.typography.bodyMedium)
                        Text("${String.format("%.2f", config.movementSpeedScale)}x", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                    Slider(
                        value = config.movementSpeedScale,
                        onValueChange = onSpeedChanged,
                        valueRange = 0.7f..1.4f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.GpsFixed,
                                    contentDescription = null,
                                    tint = if (prefs.snapAssistOptIn) TacticalAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "In-App Snap Assist (Optional)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Off by default. Helps steady your aim inside practice drills only.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = prefs.snapAssistOptIn,
                            onCheckedChange = onToggleSnapAssist,
                            modifier = Modifier.testTag("snap_assist_opt_in_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF291700),
                                checkedTrackColor = TacticalAmber
                            )
                        )
                    }

                    if (prefs.snapAssistOptIn) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TrainingAidBadge()
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Snap Pull Strength", style = MaterialTheme.typography.bodySmall)
                            Text("${(prefs.snapAssistStrength * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = TacticalAmber)
                        }
                        Slider(
                            value = prefs.snapAssistStrength,
                            onValueChange = onSnapStrengthChanged,
                            valueRange = 0.2f..0.75f,
                            colors = SliderDefaults.colors(thumbColor = TacticalAmber, activeTrackColor = TacticalAmber)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun DrillModeCard(
    drillType: DrillType,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TacticalCard(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("drill_card_${drillType.name.lowercase()}"),
        containerColor = if (selected) CyanContainer.copy(alpha = 0.65f) else TacticalSurface,
        borderColor = if (selected) ElectricCyan else TacticalBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = drillType.title,
                tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = drillType.shortCode,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = drillType.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = drillType.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2
        )
    }
}
