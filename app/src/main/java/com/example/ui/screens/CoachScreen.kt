package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CalibrationProfileEntity
import com.example.data.model.DrillConfig
import com.example.data.model.RecoilGuidesCatalog
import com.example.ui.VanguardUiState
import com.example.ui.components.TacticalCard
import com.example.ui.components.TelemetryStatTile
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurfaceElevated

@Composable
fun CoachScreen(
    uiState: VanguardUiState,
    onLaunchRecommendedDrill: (DrillConfig) -> Unit,
    onAddCalibrationProfile: (CalibrationProfileEntity) -> Unit,
    onDeleteCalibrationProfile: (Long) -> Unit
) {
    val report = uiState.coachReport
    var showAddProfileDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // AI Neural Classification Header Card
        TacticalCard(
            containerColor = CyanContainer.copy(alpha = 0.38f),
            borderColor = ElectricCyan.copy(alpha = 0.6f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ON-DEVICE NEURAL COACH",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }
                Surface(
                    color = TacticalSurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "${report.archetypeConfidencePercent}% CONFIDENCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = report.archetype.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = report.archetype.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (report.hasEnoughData) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Form Readiness Index", style = MaterialTheme.typography.labelSmall)
                    Text("${report.formScore} / 100", style = MaterialTheme.typography.labelMedium, color = EmeraldHit)
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (report.formScore / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = EmeraldHit,
                    trackColor = TacticalSurfaceElevated
                )
            }
        }

        // Recommended Next Drill CTA
        TacticalCard {
            Text(
                text = "RECOMMENDED NEXT DRILL",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = report.recommendation.headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = report.recommendation.rationale,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { onLaunchRecommendedDrill(report.recommendation.recommendedDrill) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = Color(0xFF001E24)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("coach_launch_drill_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Launch ${report.recommendation.recommendedDrill.drillType.title}")
            }
        }

        // Personalized Insights List
        Text(
            text = "DIAGNOSTIC INSIGHTS",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan
        )

        report.insights.forEach { insight ->
            TacticalCard(
                borderColor = if (insight.priorityHigh) TacticalAmber.copy(alpha = 0.65f) else TacticalBorder
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (insight.priorityHigh) Icons.Filled.Warning else Icons.Filled.TipsAndUpdates,
                        contentDescription = null,
                        tint = if (insight.priorityHigh) TacticalAmber else ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = insight.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (insight.priorityHigh) TacticalAmber else ElectricCyan
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = insight.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Sensitivity Calibration Guidance & Profiles
        TacticalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Tune, contentDescription = null, tint = TacticalAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sensitivity Calibration",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { showAddProfileDialog = true },
                    modifier = Modifier.testTag("add_calibration_profile_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Sens")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = report.sensitivityAdvice,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (uiState.calibrationProfiles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                uiState.calibrationProfiles.forEach { profile ->
                    Surface(
                        color = TacticalSurfaceElevated,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, TacticalBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.profileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${profile.dpi} DPI • Sens ${String.format("%.2f", profile.inGameSensitivity)} • eDPI ${profile.edpi.toInt()} • FOV ${profile.fovDegrees}°",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                                if (profile.notes.isNotBlank()) {
                                    Text(
                                        text = profile.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteCalibrationProfile(profile.id) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete calibration profile",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recoil Control Tips Reference
        Text(
            text = "RECOIL CONTROL PLAYBOOK",
            style = MaterialTheme.typography.labelMedium,
            color = TacticalAmber
        )

        RecoilGuidesCatalog.guides.forEach { guide ->
            TacticalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = guide.archetype,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = AmberContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "${guide.burstWindowShots}-SHOT BURST",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = guide.compensationCue,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = guide.proTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showAddProfileDialog) {
        AddCalibrationProfileDialog(
            onDismiss = { showAddProfileDialog = false },
            onSave = { name, dpi, sens, fov ->
                onAddCalibrationProfile(
                    CalibrationProfileEntity(
                        profileName = name,
                        dpi = dpi,
                        inGameSensitivity = sens,
                        fovDegrees = fov,
                        edpi = dpi * sens,
                        overshootBias = report.avgOvershoot,
                        recommendedSensDeltaPercent = 0f,
                        notes = "Local profile stored offline"
                    )
                )
                showAddProfileDialog = false
            }
        )
    }
}

@Composable
private fun AddCalibrationProfileDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, dpi: Int, sens: Float, fov: Int) -> Unit
) {
    var name by remember { mutableStateOf("Competitive FPS") }
    var dpiText by remember { mutableStateOf("800") }
    var sensText by remember { mutableStateOf("1.25") }
    var fovText by remember { mutableStateOf("103") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Sensitivity Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Game / Preset Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = dpiText,
                    onValueChange = { dpiText = it },
                    label = { Text("DPI / Touch Scale") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = sensText,
                    onValueChange = { sensText = it },
                    label = { Text("In-Game Sensitivity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = fovText,
                    onValueChange = { fovText = it },
                    label = { Text("FOV (Degrees)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dpi = dpiText.toIntOrNull()?.coerceIn(100, 16000) ?: 800
                    val sens = sensText.toFloatOrNull()?.coerceIn(0.05f, 50f) ?: 1.0f
                    val fov = fovText.toIntOrNull()?.coerceIn(60, 130) ?: 103
                    onSave(name.ifBlank { "FPS Preset" }, dpi, sens, fov)
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
