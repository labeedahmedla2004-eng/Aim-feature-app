package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Palette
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.ui.VanguardUiState
import com.example.ui.components.CrosshairColorPalette
import com.example.ui.components.CrosshairPreviewBox
import com.example.ui.components.TacticalCard
import com.example.ui.components.drawTacticalCrosshair
import com.example.ui.theme.CrimsonMiss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurfaceElevated
import kotlinx.coroutines.delay
import kotlin.math.sin

private enum class PreviewBackdrop(val label: String) {
    DARK_ARENA("Dark Arena"),
    BRIGHT_SKY("Bright Desert"),
    TACTICAL_GRID("Grid")
}

private data class BuiltInReticleTemplate(
    val name: String,
    val config: CrosshairConfig
)

private val BuiltInTemplates = listOf(
    BuiltInReticleTemplate(
        name = "Esports Cyan Cross",
        config = CrosshairConfig(
            style = CrosshairStyle.CLASSIC_CROSS,
            colorArgb = 0xFF00E5FFL,
            thicknessDp = 2.2f,
            gapDp = 4.5f,
            lengthDp = 10.0f,
            centerDotEnabled = false,
            outlineEnabled = true
        )
    ),
    BuiltInReticleTemplate(
        name = "Headshot Micro-Dot",
        config = CrosshairConfig(
            style = CrosshairStyle.PRECISION_DOT,
            colorArgb = 0xFF00E676L,
            thicknessDp = 2.0f,
            gapDp = 2.0f,
            lengthDp = 6.0f,
            centerDotEnabled = true,
            centerDotSizeDp = 4.0f,
            outlineEnabled = true
        )
    ),
    BuiltInReticleTemplate(
        name = "Tracker Ring",
        config = CrosshairConfig(
            style = CrosshairStyle.DOT_RING,
            colorArgb = 0xFFFF9100L,
            thicknessDp = 2.4f,
            gapDp = 6.0f,
            lengthDp = 12.0f,
            centerDotEnabled = true,
            centerDotSizeDp = 3.0f,
            outlineEnabled = true
        )
    ),
    BuiltInReticleTemplate(
        name = "Minimal T-Bar",
        config = CrosshairConfig(
            style = CrosshairStyle.T_BAR,
            colorArgb = 0xFFF1F5F9L,
            thicknessDp = 2.5f,
            gapDp = 5.5f,
            lengthDp = 11.0f,
            centerDotEnabled = true,
            centerDotSizeDp = 2.2f,
            outlineEnabled = true
        )
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrosshairCustomizerScreen(
    uiState: VanguardUiState,
    onApplyCrosshairConfig: (CrosshairConfig) -> Unit,
    onSavePreset: (String, CrosshairConfig) -> Unit,
    onDeletePreset: (Long) -> Unit
) {
    var draftConfig by remember { mutableStateOf(uiState.preferences.crosshairConfig) }
    var backdrop by remember { mutableStateOf(PreviewBackdrop.DARK_ARENA) }
    var simulateBloom by remember { mutableStateOf(false) }
    var simulateSnapLock by remember { mutableStateOf(false) }
    var bloomOffsetDp by remember { mutableFloatStateOf(0f) }
    var previewReticleOffset by remember { mutableStateOf<Offset?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showAdvancedColor by remember { mutableStateOf(false) }

    // HSV state synced from draftConfig.colorArgb
    val hsvArray = remember { FloatArray(3) }
    android.graphics.Color.colorToHSV(draftConfig.colorArgb.toInt(), hsvArray)
    var hue by remember(draftConfig.colorArgb) { mutableFloatStateOf(hsvArray[0]) }
    var saturation by remember(draftConfig.colorArgb) { mutableFloatStateOf(hsvArray[1]) }
    var valueBrightness by remember(draftConfig.colorArgb) { mutableFloatStateOf(hsvArray[2]) }

    fun updateHsvColor(newH: Float, newS: Float, newV: Float) {
        hue = newH
        saturation = newS
        valueBrightness = newV
        val argbInt = android.graphics.Color.HSVToColor(floatArrayOf(newH, newS, newV))
        // Force full alpha in stored ARGB; opacity is controlled separately
        val unsignedLong = (argbInt.toLong() and 0x00FFFFFFL) or 0xFF000000L
        draftConfig = draftConfig.copy(colorArgb = unsignedLong)
    }

    LaunchedEffect(simulateBloom) {
        if (!simulateBloom) {
            bloomOffsetDp = 0f
            return@LaunchedEffect
        }
        var t = 0f
        while (simulateBloom) {
            delay(20L)
            t += 0.12f
            bloomOffsetDp = ((sin(t.toDouble()).toFloat() + 1f) * 0.5f) * 6.5f
        }
    }

    val activeHex = remember(draftConfig.colorArgb) {
        String.format("#%06X", (draftConfig.colorArgb and 0xFFFFFFL))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Interactive Range Preview
        TacticalCard(borderColor = ElectricCyan.copy(alpha = 0.5f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "INTERACTIVE RETICLE LAB",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }
                Text(
                    text = "Drag inside preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Preview Backdrop Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PreviewBackdrop.entries.forEach { mode ->
                    FilterChip(
                        selected = backdrop == mode,
                        onClick = { backdrop = mode },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Interactive Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, TacticalBorder, RoundedCornerShape(12.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("crosshair_preview_canvas")
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                previewReticleOffset = offset
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                previewReticleOffset = Offset(
                                    change.position.x.coerceIn(0f, size.width.toFloat()),
                                    change.position.y.coerceIn(0f, size.height.toFloat())
                                )
                            }
                        }
                ) {
                    // Backdrop fill
                    when (backdrop) {
                        PreviewBackdrop.DARK_ARENA -> {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFF070A0F), Color(0xFF101826))
                                )
                            )
                        }
                        PreviewBackdrop.BRIGHT_SKY -> {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFFDDE6EE), Color(0xFFC4B69C))
                                )
                            )
                        }
                        PreviewBackdrop.TACTICAL_GRID -> {
                            drawRect(color = Color(0xFF0A0F16))
                            val step = 36.dp.toPx()
                            var x = step
                            while (x < size.width) {
                                drawLine(Color(0xFF1B2738), Offset(x, 0f), Offset(x, size.height), 1f)
                                x += step
                            }
                            var y = step
                            while (y < size.height) {
                                drawLine(Color(0xFF1B2738), Offset(0f, y), Offset(size.width, y), 1f)
                                y += step
                            }
                        }
                    }

                    // Simulated target silhouettes so player can test visibility & alignment
                    val leftTarget = Offset(size.width * 0.25f, size.height * 0.48f)
                    val rightTarget = Offset(size.width * 0.76f, size.height * 0.56f)
                    drawCircle(CrimsonMiss.copy(alpha = 0.28f), radius = 22.dp.toPx(), center = leftTarget)
                    drawCircle(CrimsonMiss, radius = 22.dp.toPx(), center = leftTarget, style = Stroke(width = 2.dp.toPx()))
                    drawCircle(ElectricCyan.copy(alpha = 0.25f), radius = 15.dp.toPx(), center = rightTarget)
                    drawCircle(ElectricCyan, radius = 15.dp.toPx(), center = rightTarget, style = Stroke(width = 2.dp.toPx()))

                    val reticleCenter = previewReticleOffset ?: center
                    drawTacticalCrosshair(
                        center = reticleCenter,
                        config = draftConfig,
                        dynamicBloomDp = bloomOffsetDp,
                        snapLocked = simulateSnapLock
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Simulation Toggles + Reset Position
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = simulateBloom,
                    onClick = { simulateBloom = !simulateBloom },
                    label = { Text("Simulate Recoil Bloom") }
                )
                FilterChip(
                    selected = simulateSnapLock,
                    onClick = { simulateSnapLock = !simulateSnapLock },
                    label = { Text("Snap-Aid Color") }
                )
                if (previewReticleOffset != null) {
                    FilterChip(
                        selected = false,
                        onClick = { previewReticleOffset = null },
                        label = { Text("Center Reticle") }
                    )
                }
            }
        }

        // 2. Action Buttons: Apply Live & Save Preset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_crosshair_preset_button")
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save Preset")
            }

            Button(
                onClick = {
                    onApplyCrosshairConfig(draftConfig)
                    statusBanner = "Applied to drills & floating reticle overlay."
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = Color(0xFF001E24)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("apply_crosshair_button")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Apply Reticle")
            }
        }

        statusBanner?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldHit
            )
        }

        // Quick Starter Templates (1-Tap)
        Text(
            text = "Quick Starter Styles",
            style = MaterialTheme.typography.titleSmall,
            color = ElectricCyan,
            fontWeight = FontWeight.Bold
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BuiltInTemplates.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { template ->
                        TacticalCard(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    draftConfig = template.config
                                    onApplyCrosshairConfig(template.config)
                                    statusBanner = "Applied '${template.name}'."
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CrosshairPreviewBox(
                                    config = template.config,
                                    modifier = Modifier.size(42.dp)
                                )
                                Text(
                                    text = template.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Color Swatches + Collapsible HSV Fine-Tuning
        TacticalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Palette, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Reticle Color",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    color = TacticalSurfaceElevated,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, Color(draftConfig.colorArgb))
                ) {
                    Text(
                        text = activeHex,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(draftConfig.colorArgb),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CrosshairColorPalette.forEach { swatch ->
                    val swatchArgb = (swatch.toArgb().toLong() and 0x00FFFFFFL) or 0xFF000000L
                    val selected = draftConfig.colorArgb == swatchArgb
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color.White else TacticalBorder,
                                shape = CircleShape
                            )
                            .clickable {
                                draftConfig = draftConfig.copy(colorArgb = swatchArgb)
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvancedColor = !showAdvancedColor }
                    .padding(vertical = 4.dp)
                    .testTag("toggle_advanced_color_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fine-Tune Color & Opacity (HSV)",
                    style = MaterialTheme.typography.bodySmall,
                    color = ElectricCyan
                )
                Icon(
                    imageVector = if (showAdvancedColor) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (showAdvancedColor) "Hide advanced color sliders" else "Show advanced color sliders",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = showAdvancedColor) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    SliderWithReadout(
                        label = "Hue",
                        valueText = "${hue.toInt()}°",
                        value = hue,
                        valueRange = 0f..360f,
                        accent = Color(draftConfig.colorArgb),
                        onValueChange = { updateHsvColor(it, saturation, valueBrightness) }
                    )
                    SliderWithReadout(
                        label = "Saturation",
                        valueText = "${(saturation * 100).toInt()}%",
                        value = saturation,
                        valueRange = 0f..1f,
                        accent = Color(draftConfig.colorArgb),
                        onValueChange = { updateHsvColor(hue, it, valueBrightness) }
                    )
                    SliderWithReadout(
                        label = "Brightness",
                        valueText = "${(valueBrightness * 100).toInt()}%",
                        value = valueBrightness,
                        valueRange = 0.2f..1f,
                        accent = Color(draftConfig.colorArgb),
                        onValueChange = { updateHsvColor(hue, saturation, it) }
                    )
                    SliderWithReadout(
                        label = "Opacity",
                        valueText = "${(draftConfig.opacity * 100).toInt()}%",
                        value = draftConfig.opacity,
                        valueRange = 0.35f..1f,
                        accent = ElectricCyan,
                        onValueChange = { draftConfig = draftConfig.copy(opacity = it) }
                    )
                }
            }
        }

        // 4. Geometry: Style, Thickness, Gap, Length, Dot & Outline
        TacticalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = TacticalAmber, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "GEOMETRY, THICKNESS & GAP",
                    style = MaterialTheme.typography.labelMedium,
                    color = TacticalAmber
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CrosshairStyle.entries.forEach { style ->
                    FilterChip(
                        selected = draftConfig.style == style,
                        onClick = { draftConfig = draftConfig.copy(style = style) },
                        label = { Text(style.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            SliderWithReadout(
                label = "Line Thickness",
                valueText = "${String.format("%.1f", draftConfig.thicknessDp)} dp",
                value = draftConfig.thicknessDp,
                valueRange = 1.0f..6.0f,
                accent = ElectricCyan,
                onValueChange = { draftConfig = draftConfig.copy(thicknessDp = it) }
            )
            SliderWithReadout(
                label = "Center Gap",
                valueText = "${String.format("%.1f", draftConfig.gapDp)} dp",
                value = draftConfig.gapDp,
                valueRange = 0.0f..18.0f,
                accent = ElectricCyan,
                onValueChange = { draftConfig = draftConfig.copy(gapDp = it) }
            )
            SliderWithReadout(
                label = "Arm / Ring Size",
                valueText = "${String.format("%.1f", draftConfig.lengthDp)} dp",
                value = draftConfig.lengthDp,
                valueRange = 4.0f..24.0f,
                accent = ElectricCyan,
                onValueChange = { draftConfig = draftConfig.copy(lengthDp = it) }
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Center Precision Dot", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = draftConfig.centerDotEnabled,
                    onCheckedChange = { draftConfig = draftConfig.copy(centerDotEnabled = it) }
                )
            }

            if (draftConfig.centerDotEnabled || draftConfig.style == CrosshairStyle.PRECISION_DOT) {
                SliderWithReadout(
                    label = "Center Dot Size",
                    valueText = "${String.format("%.1f", draftConfig.centerDotSizeDp)} dp",
                    value = draftConfig.centerDotSizeDp,
                    valueRange = 1.5f..6.0f,
                    accent = TacticalAmber,
                    onValueChange = { draftConfig = draftConfig.copy(centerDotSizeDp = it) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("High-Contrast Dark Outline", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Keeps reticle sharp over bright skies or muzzle flashes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = draftConfig.outlineEnabled,
                    onCheckedChange = { draftConfig = draftConfig.copy(outlineEnabled = it) }
                )
            }
        }

        // 5. Saved Custom Crosshairs (Room) + Pro Starter Templates
        if (uiState.crosshairPresets.isNotEmpty()) {
            Text(
                text = "SAVED CUSTOM CROSSHAIRS",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldHit
            )
            uiState.crosshairPresets.forEach { preset ->
                val cfg = preset.toConfig()
                TacticalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CrosshairPreviewBox(
                            config = cfg,
                            modifier = Modifier.size(56.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${cfg.style.label} • ${String.format("%.1f", cfg.thicknessDp)}dp thick • ${String.format("%.1f", cfg.gapDp)}dp gap",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                draftConfig = cfg
                                onApplyCrosshairConfig(cfg)
                                statusBanner = "Loaded & applied '${preset.name}'."
                            }
                        ) {
                            Text("Load")
                        }
                        IconButton(onClick = { onDeletePreset(preset.id) }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete preset",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showSaveDialog) {
        SaveCrosshairPresetDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { presetName ->
                onSavePreset(presetName, draftConfig)
                statusBanner = "Saved '$presetName' to local presets."
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun SliderWithReadout(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(text = valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent
            )
        )
    }
}

@Composable
private fun SaveCrosshairPresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var presetName by remember { mutableStateOf("My Tactical Reticle") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Crosshair Preset") },
        text = {
            OutlinedTextField(
                value = presetName,
                onValueChange = { presetName = it },
                label = { Text("Preset Name") },
                singleLine = true,
                modifier = Modifier.testTag("crosshair_preset_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(presetName.ifBlank { "Custom Reticle" }) },
                modifier = Modifier.testTag("confirm_save_crosshair_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
