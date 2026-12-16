package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.device.CpuCoreInfo
import com.example.device.FullDeviceInfo
import com.example.device.FullDeviceInfoCollector
import com.example.ui.components.TacticalCard
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldHit
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullDeviceInfoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<FullDeviceInfo?>(null) }
    var liveCores by remember { mutableStateOf<List<CpuCoreInfo>>(emptyList()) }
    var showGlExtensions by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    fun loadInfo() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                FullDeviceInfoCollector.collect(context)
            }
            info = loaded
            liveCores = loaded.cpuCoreDetails
        }
    }

    LaunchedEffect(Unit) {
        loadInfo()
    }

    LaunchedEffect(info != null) {
        val baseCount = info?.cpuCores ?: return@LaunchedEffect
        val pollMs = if (com.example.device.DeviceControlManager.isLowRamDevice(context)) 2000L else 1000L
        while (true) {
            delay(pollMs)
            val updated = withContext(Dispatchers.IO) {
                FullDeviceInfoCollector.readCpuCores(baseCount)
            }
            if (updated != liveCores) {
                liveCores = updated
            }
        }
    }

    Scaffold(
        containerColor = ObsidianBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Device Info",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("device_info_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            loadInfo()
                            feedbackBanner = "Device specs refreshed."
                        },
                        modifier = Modifier.testTag("device_info_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh device info",
                            tint = ElectricCyan
                        )
                    }
                    IconButton(
                        onClick = {
                            val current = (info ?: return@IconButton).copy(
                                cpuCoreDetails = if (liveCores.isNotEmpty()) liveCores else (info?.cpuCoreDetails ?: emptyList())
                            )
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(
                                ClipData.newPlainText(
                                    "Device Info",
                                    FullDeviceInfoCollector.formatSummary(current)
                                )
                            )
                            feedbackBanner = "Copied device summary to clipboard."
                        },
                        modifier = Modifier.testTag("device_info_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy device summary",
                            tint = ElectricCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TacticalSurface)
            )
        }
    ) { padding ->
        val device = info
        if (device == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    color = ElectricCyan,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Loading device specifications...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            feedbackBanner?.let { msg ->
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

            // Hero Header Card
            TacticalCard(borderColor = ElectricCyan.copy(alpha = 0.6f)) {
                Text(
                    text = "${device.manufacturer} ${device.model}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Android ${device.androidVersion} (API ${device.sdkInt}) • ${device.socLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoChip("RAM", FullDeviceInfoCollector.formatBytes(device.totalRamBytes), Modifier.weight(1f))
                    InfoChip("GPU", device.gpuInfo.renderer.substringBefore(" ("), Modifier.weight(1.2f))
                    InfoChip("DISPLAY", "${device.refreshRateHz}Hz", Modifier.weight(0.9f))
                }
            }

            // 1. Hardware & CPU
            val displayCores = if (liveCores.isNotEmpty()) liveCores else device.cpuCoreDetails
            val peakClockKhz = displayCores.mapNotNull { it.maxKhz }.maxOrNull()
            val governorsLabel = displayCores.mapNotNull { it.governor }.distinct().joinToString(", ").ifBlank { "Unavailable" }

            DeviceSpecSection(
                icon = Icons.Filled.DeveloperBoard,
                title = "Hardware & CPU",
                accent = ElectricCyan
            ) {
                SpecRow("Manufacturer", device.manufacturer)
                SpecRow("Brand", device.brand)
                SpecRow("Model", device.model)
                SpecRow("Device Codename", device.device)
                SpecRow("Board", device.board)
                SpecRow("Chipset / SoC", device.socLabel)
                SpecRow("Hardware", device.hardware)
                SpecRow("CPU Cores", "${device.cpuCores}")
                SpecRow("Peak Clock", if (peakClockKhz != null) FullDeviceInfoCollector.formatFrequencyKhz(peakClockKhz) else "Restricted / Unavailable")
                SpecRow("Scaling Governor", governorsLabel)
                SpecRow("Supported ABIs", device.cpuAbis)

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CPU Core Clocks",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan
                    )
                    Surface(
                        color = EmeraldHit.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldHit,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                CpuCoreClockGrid(cores = displayCores)
            }

            // 1b. GPU Info
            DeviceSpecSection(
                icon = Icons.Filled.Speed,
                title = "GPU Info",
                accent = TacticalAmber
            ) {
                val gpu = device.gpuInfo
                SpecRow("GPU Renderer", gpu.renderer)
                SpecRow("Vendor", gpu.vendor)
                SpecRow("OpenGL ES", gpu.glEsVersionLabel)
                SpecRow("GL Version", gpu.glVersion)
                SpecRow("GLSL Version", gpu.glslVersion)
                SpecRow("Vulkan", gpu.vulkanVersionLabel)
                SpecRow("Vulkan Level", gpu.vulkanLevelLabel)
                SpecRow("Vulkan Compute", gpu.vulkanComputeLabel)

                if (gpu.extensions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = TacticalSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, TacticalBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { showGlExtensions = !showGlExtensions }
                            .testTag("device_info_gl_extensions_toggle")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OpenGL ES Extensions (${gpu.extensions.size})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TacticalAmber
                            )
                            Icon(
                                imageVector = if (showGlExtensions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showGlExtensions) "Collapse extensions" else "Expand extensions",
                                tint = TacticalAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    AnimatedVisibility(visible = showGlExtensions) {
                        Surface(
                            color = ObsidianBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TacticalBorder.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        ) {
                            Text(
                                text = gpu.extensions.joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // 2. RAM & Storage
            DeviceSpecSection(
                icon = Icons.Filled.Memory,
                title = "RAM & Storage",
                accent = EmeraldHit
            ) {
                UsageMeterBlock(
                    title = "Memory (RAM)",
                    subtitle = "${FullDeviceInfoCollector.formatBytes(device.usedRamBytes)} used • ${FullDeviceInfoCollector.formatBytes(device.availableRamBytes)} free of ${FullDeviceInfoCollector.formatBytes(device.totalRamBytes)}",
                    fraction = device.ramUsageFraction(),
                    color = EmeraldHit
                )
                Spacer(modifier = Modifier.height(10.dp))
                UsageMeterBlock(
                    title = "Internal Storage",
                    subtitle = "${FullDeviceInfoCollector.formatBytes(device.usedStorageBytes)} used • ${FullDeviceInfoCollector.formatBytes(device.freeStorageBytes)} free of ${FullDeviceInfoCollector.formatBytes(device.totalStorageBytes)}",
                    fraction = device.storageUsageFraction(),
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.height(6.dp))
                SpecRow("Low Memory State", if (device.isLowMemory) "Yes" else "No")
            }

            // 3. Display
            DeviceSpecSection(
                icon = Icons.Filled.DisplaySettings,
                title = "Display",
                accent = TacticalAmber
            ) {
                SpecRow("Resolution", "${device.widthPx} × ${device.heightPx} px")
                SpecRow("Density", "${device.densityDpi} DPI (${device.densityBucket})")
                SpecRow("Current Refresh Rate", "${device.refreshRateHz} Hz")
                SpecRow("Supported Rates", device.supportedRefreshRates)
                SpecRow("Estimated Diagonal", String.format(Locale.US, "%.2f in", device.screenSizeInches))
            }

            // 4. Android Version & Build
            DeviceSpecSection(
                icon = Icons.Filled.PhoneAndroid,
                title = "Android & Build",
                accent = ElectricCyan
            ) {
                SpecRow("Android Version", device.androidVersion)
                SpecRow("API Level", "${device.sdkInt}")
                SpecRow("Security Patch", device.securityPatch)
                SpecRow("Build ID", device.buildId)
                SpecRow("Build Type", device.buildType)
                SpecRow("Bootloader", device.bootloader)
                SpecRow("Kernel", device.kernelVersion)
                SpecRow("Active Network", device.networkLabel)
            }

            // 5. Sensors List
            DeviceSpecSection(
                icon = Icons.Filled.Sensors,
                title = "Sensors (${device.sensors.size})",
                accent = EmeraldHit
            ) {
                if (device.sensors.isEmpty()) {
                    Text(
                        text = "No sensors reported by this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    device.sensors.forEachIndexed { idx, sensor ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = TacticalBorder.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sensor.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${sensor.typeName} • ${sensor.vendor}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = String.format(Locale.US, "%.2f mA", sensor.powerMa),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun InfoChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = TacticalSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TacticalBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeviceSpecSection(
    icon: ImageVector,
    title: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    TacticalCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun UsageMeterBlock(
    title: String,
    subtitle: String,
    fraction: Float,
    color: Color
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "${(fraction * 100f).toInt()}% used",
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { fraction },
            color = color,
            trackColor = TacticalSurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CpuCoreClockGrid(cores: List<CpuCoreInfo>) {
    val rows = cores.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { core ->
                    CpuCoreTile(core = core, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CpuCoreTile(core: CpuCoreInfo, modifier: Modifier = Modifier) {
    val fraction = core.utilizationFraction()
    val clockText = when {
        !core.isOnline -> "Offline"
        core.currentKhz != null -> FullDeviceInfoCollector.formatFrequencyKhz(core.currentKhz)
        else -> "Restricted"
    }
    val rangeText = when {
        core.minKhz != null && core.maxKhz != null ->
            "${FullDeviceInfoCollector.formatFrequencyKhz(core.minKhz)} – ${FullDeviceInfoCollector.formatFrequencyKhz(core.maxKhz)}"
        core.maxKhz != null -> "Max ${FullDeviceInfoCollector.formatFrequencyKhz(core.maxKhz)}"
        else -> "Clock range restricted"
    }
    val accent = when {
        !core.isOnline || core.currentKhz == null -> MaterialTheme.colorScheme.onSurfaceVariant
        fraction >= 0.80f -> TacticalAmber
        else -> ElectricCyan
    }

    Surface(
        color = TacticalSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TacticalBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Core ${core.index}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (core.isOnline && core.currentKhz != null) fraction else 0f },
                color = accent,
                trackColor = ObsidianBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = rangeText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
