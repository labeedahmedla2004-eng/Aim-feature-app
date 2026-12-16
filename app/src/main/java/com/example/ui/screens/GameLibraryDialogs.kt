package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.GameProfileEntity
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.games.LivePracticeRoutine
import com.example.games.RealTimePracticeManager
import com.example.games.ScannedAppInfo
import com.example.ui.components.CrosshairColorPalette
import com.example.ui.components.CrosshairPreviewBox
import com.example.ui.theme.CrimsonMiss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun AppIconBadge(
    packageName: String,
    title: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            RealTimePracticeManager.loadAppIcon(context, packageName)?.toBitmapCompat(96)?.asImageBitmap()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TacticalSurfaceElevated)
            .border(1.dp, TacticalBorder, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "$title icon",
                modifier = Modifier
                    .matchParentSize()
                    .padding(4.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Filled.SportsEsports,
                contentDescription = "$title icon",
                tint = ElectricCyan,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

private fun Drawable.toBitmapCompat(sizePx: Int): Bitmap {
    if (this is BitmapDrawable && bitmap != null && !bitmap.isRecycled) {
        return bitmap
    }
    val w = if (intrinsicWidth > 0) intrinsicWidth.coerceAtMost(sizePx) else sizePx
    val h = if (intrinsicHeight > 0) intrinsicHeight.coerceAtMost(sizePx) else sizePx
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    return bmp
}

@Composable
fun AddMultipleGamesDialog(
    existingPackages: Set<String>,
    defaultStyle: CrosshairStyle,
    defaultColorArgb: Long,
    onAddGames: (List<GameProfileEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var includeAllApps by remember { mutableStateOf(false) }
    var customPkg by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var customError by remember { mutableStateOf<String?>(null) }

    val scannedApps by produceState<List<ScannedAppInfo>>(
        initialValue = emptyList(),
        includeAllApps
    ) {
        value = withContext(Dispatchers.IO) {
            RealTimePracticeManager.scanInstalledGames(context, includeAllLauncherApps = includeAllApps)
        }
    }

    var selectedPackages by remember(scannedApps) {
        val newlyDetected = scannedApps.filter { it.isGameCategory && it.packageName !in existingPackages }
            .map { it.packageName }
            .toSet()
        mutableStateOf(newlyDetected)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TacticalSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Radar, contentDescription = null, tint = ElectricCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Multiple Games", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show all launcher apps", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Enable if a game isn't tagged as a Game on your device",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeAllApps,
                        onCheckedChange = { includeAllApps = it }
                    )
                }

                val availableToAdd = scannedApps.filter { it.packageName !in existingPackages }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${scannedApps.size} scanned • ${availableToAdd.size} new",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = { selectedPackages = availableToAdd.map { it.packageName }.toSet() },
                            enabled = availableToAdd.isNotEmpty()
                        ) {
                            Text("Select All")
                        }
                        TextButton(
                            onClick = { selectedPackages = emptySet() },
                            enabled = selectedPackages.isNotEmpty()
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (scannedApps.isEmpty()) {
                    Surface(
                        color = TacticalSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No games detected automatically. Turn on 'Show all launcher apps' above or add a game package below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(scannedApps, key = { it.packageName }) { app ->
                            val alreadyAdded = app.packageName in existingPackages
                            val checked = alreadyAdded || app.packageName in selectedPackages
                            Surface(
                                color = if (checked && !alreadyAdded) CyanContainer.copy(alpha = 0.5f) else TacticalSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (checked && !alreadyAdded) ElectricCyan else TacticalBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable(enabled = !alreadyAdded) {
                                        selectedPackages = if (app.packageName in selectedPackages) {
                                            selectedPackages - app.packageName
                                        } else {
                                            selectedPackages + app.packageName
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIconBadge(
                                        packageName = app.packageName,
                                        title = app.title,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (alreadyAdded) "${app.genre} • Already Added" else app.genre,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (alreadyAdded) EmeraldHit else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (alreadyAdded) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Already added",
                                            tint = EmeraldHit,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChecked ->
                                                selectedPackages = if (isChecked) {
                                                    selectedPackages + app.packageName
                                                } else {
                                                    selectedPackages - app.packageName
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Optional manual package entry for any custom game
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Add Custom Game by Package (Optional)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customPkg,
                        onValueChange = {
                            customPkg = it
                            customError = null
                        },
                        label = { Text("Package ID (e.g. com.tencent.ig)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            label = { Text("Game Name (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val pkg = customPkg.trim()
                                if (pkg.isEmpty() || !pkg.contains(".")) {
                                    customError = "Enter a valid package ID (e.g. com.game.app)."
                                    return@OutlinedButton
                                }
                                val detectedTitle = RealTimePracticeManager.lookupLaunchableAppTitle(context, pkg)
                                val finalTitle = customTitle.trim().ifEmpty { detectedTitle ?: pkg.substringAfterLast('.') }
                                onAddGames(
                                    listOf(
                                        GameProfileEntity(
                                            packageName = pkg,
                                            title = finalTitle,
                                            genre = if (detectedTitle != null) "Installed Game" else "Custom Game",
                                            isAutoDetected = false,
                                            crosshairStyle = defaultStyle.name,
                                            crosshairColorArgb = defaultColorArgb
                                        )
                                    )
                                )
                                customPkg = ""
                                customTitle = ""
                                customError = null
                            },
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add custom game", modifier = Modifier.size(18.dp))
                        }
                    }
                    customError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = CrimsonMiss)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val toAdd = scannedApps
                        .filter { it.packageName in selectedPackages && it.packageName !in existingPackages }
                        .map { it.toDefaultGameProfile(defaultStyle, defaultColorArgb) }
                    if (toAdd.isNotEmpty()) {
                        onAddGames(toAdd)
                    }
                    onDismiss()
                },
                enabled = selectedPackages.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001E24)),
                modifier = Modifier.testTag("confirm_add_games_button")
            ) {
                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Selected (${selectedPackages.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OneTimeGameSetupDialog(
    profile: GameProfileEntity,
    baseCrosshairConfig: CrosshairConfig,
    totalGamesCount: Int,
    onSave: (GameProfileEntity) -> Unit,
    onApplyToAll: (GameProfileEntity) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var routine by remember(profile.packageName) { mutableStateOf(profile.routineEnum()) }
    var durationMinutes by remember(profile.packageName) { mutableIntStateOf(profile.defaultDurationMinutes) }
    var style by remember(profile.packageName) { mutableStateOf(profile.crosshairStyleEnum()) }
    var colorArgb by remember(profile.packageName) { mutableStateOf(profile.crosshairColorArgb) }
    var enableHud by remember(profile.packageName) { mutableStateOf(profile.enableHudOnLaunch) }
    var enableReticle by remember(profile.packageName) { mutableStateOf(profile.enableCenterReticle) }
    var applyBoost by remember(profile.packageName) { mutableStateOf(profile.applyGameBoost) }
    var brightness by remember(profile.packageName) { mutableFloatStateOf(profile.brightnessLevel.toFloat()) }
    var dnd by remember(profile.packageName) { mutableStateOf(profile.dndOnLaunch) }

    fun buildUpdatedProfile(): GameProfileEntity = profile.copy(
        defaultRoutine = routine.name,
        defaultDurationMinutes = durationMinutes,
        crosshairStyle = style.name,
        crosshairColorArgb = colorArgb,
        enableHudOnLaunch = enableHud,
        enableCenterReticle = enableReticle,
        enableCastOnLaunch = false,
        applyGameBoost = applyBoost,
        brightnessLevel = brightness.roundToInt().coerceIn(40, 255),
        dndOnLaunch = dnd,
        setupCompleted = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TacticalSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppIconBadge(
                    packageName = profile.packageName,
                    title = profile.title,
                    modifier = Modifier.size(38.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "Game Profile Setup",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Practice Routine", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LivePracticeRoutine.entries.forEach { r ->
                        FilterChip(
                            selected = routine == r,
                            onClick = { routine = r },
                            label = { Text(r.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                Text("Timer", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(3, 5, 10, 15).forEach { min ->
                        FilterChip(
                            selected = durationMinutes == min,
                            onClick = { durationMinutes = min },
                            label = { Text("${min}m") },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                Text("Game Reticle Shape & Color", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CrosshairPreviewBox(
                        config = baseCrosshairConfig.copy(style = style, colorArgb = colorArgb),
                        modifier = Modifier.size(58.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CrosshairColorPalette.forEach { swatch ->
                            val swatchArgb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                            val isSelected = colorArgb == swatchArgb
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color.White else TacticalBorder,
                                        shape = CircleShape
                                    )
                                    .clickable { colorArgb = swatchArgb }
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CrosshairStyle.entries.forEach { s ->
                        FilterChip(
                            selected = style == s,
                            onClick = { style = s },
                            label = { Text(s.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-show Floating HUD", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enableHud, onCheckedChange = { enableHud = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-show Center Crosshair", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enableReticle, onCheckedChange = { enableReticle = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Gaming Display & DND Boost", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Applies custom brightness & DND on launch",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = applyBoost, onCheckedChange = { applyBoost = it })
                }

                if (applyBoost) {
                    val pct = ((brightness / 255f) * 100f).roundToInt()
                    Text("Target Brightness: $pct%", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    Slider(
                        value = brightness,
                        onValueChange = { brightness = it },
                        valueRange = 80f..255f,
                        colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable DND during match", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = dnd, onCheckedChange = { dnd = it })
                    }
                }

                if (totalGamesCount > 1) {
                    OutlinedButton(
                        onClick = {
                            val built = buildUpdatedProfile()
                            onSave(built)
                            onApplyToAll(built)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apply This Setup to All $totalGamesCount Games")
                    }
                }

                TextButton(
                    onClick = {
                        onRemove(profile.packageName)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = CrimsonMiss),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remove from Library")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(buildUpdatedProfile())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF001E24)),
                modifier = Modifier.testTag("save_game_setup_button")
            ) {
                Text("Save Setup")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
