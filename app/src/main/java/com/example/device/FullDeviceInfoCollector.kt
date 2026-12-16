package com.example.device

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import android.view.WindowManager
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class DeviceSensorItem(
    val name: String,
    val vendor: String,
    val typeName: String,
    val powerMa: Float,
    val maxRange: Float
)

data class CpuCoreInfo(
    val index: Int,
    val currentKhz: Long?,
    val minKhz: Long?,
    val maxKhz: Long?,
    val governor: String?,
    val isOnline: Boolean = true
) {
    fun utilizationFraction(): Float {
        val cur = currentKhz ?: return 0f
        val min = minKhz ?: 0L
        val max = maxKhz ?: return 0f
        if (max <= 0L) return 0f
        val span = (max - min).coerceAtLeast(1L)
        return ((cur - min).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}

data class GpuInfo(
    val renderer: String,
    val vendor: String,
    val glVersion: String,
    val glEsVersionLabel: String,
    val glslVersion: String,
    val vulkanSupported: Boolean,
    val vulkanVersionLabel: String,
    val vulkanLevelLabel: String,
    val vulkanComputeLabel: String,
    val extensions: List<String>
)

data class FullDeviceInfo(
    // Hardware & CPU
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val board: String,
    val hardware: String,
    val socLabel: String,
    val cpuCores: Int,
    val cpuAbis: String,
    val cpuCoreDetails: List<CpuCoreInfo>,
    // GPU
    val gpuInfo: GpuInfo,
    // Memory & Storage
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val isLowMemory: Boolean,
    val totalStorageBytes: Long,
    val freeStorageBytes: Long,
    // Display
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val densityBucket: String,
    val refreshRateHz: Int,
    val supportedRefreshRates: String,
    val screenSizeInches: Float,
    // Android & Build
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val buildId: String,
    val buildType: String,
    val bootloader: String,
    val kernelVersion: String,
    val networkLabel: String,
    // Sensors
    val sensors: List<DeviceSensorItem>
) {
    val usedRamBytes: Long get() = (totalRamBytes - availableRamBytes).coerceAtLeast(0L)
    val usedStorageBytes: Long get() = (totalStorageBytes - freeStorageBytes).coerceAtLeast(0L)

    fun ramUsageFraction(): Float {
        if (totalRamBytes <= 0L) return 0f
        return (usedRamBytes.toFloat() / totalRamBytes.toFloat()).coerceIn(0f, 1f)
    }

    fun storageUsageFraction(): Float {
        if (totalStorageBytes <= 0L) return 0f
        return (usedStorageBytes.toFloat() / totalStorageBytes.toFloat()).coerceIn(0f, 1f)
    }
}

object FullDeviceInfoCollector {

    fun collect(context: Context): FullDeviceInfo {
        val actMgr = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actMgr?.getMemoryInfo(memInfo)

        val (totalStorage, freeStorage) = readInternalStorageBytes()
        val (widthPx, heightPx) = readDisplayResolution(context)
        val dm = context.resources.displayMetrics
        val densityDpi = dm.densityDpi
        val densityBucket = when {
            densityDpi >= 640 -> "XXXHDPI"
            densityDpi >= 480 -> "XXHDPI"
            densityDpi >= 320 -> "XHDPI"
            densityDpi >= 240 -> "HDPI"
            densityDpi >= 160 -> "MDPI"
            else -> "LDPI"
        }
        val xdpi = dm.xdpi.takeIf { it > 0f } ?: densityDpi.toFloat()
        val ydpi = dm.ydpi.takeIf { it > 0f } ?: densityDpi.toFloat()
        val widthIn = widthPx / xdpi
        val heightIn = heightPx / ydpi
        val diagonalIn = sqrt((widthIn * widthIn) + (heightIn * heightIn))

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshHz = (display?.refreshRate ?: 60f).roundToInt().coerceAtLeast(30)
        val supportedRates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && display != null) {
            display.supportedModes
                .map { it.refreshRate.roundToInt() }
                .distinct()
                .sorted()
                .joinToString(", ") { "${it}Hz" }
                .ifBlank { "${refreshHz}Hz" }
        } else {
            "${refreshHz}Hz"
        }

        val socLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                .filter { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
                .joinToString(" ")
                .ifBlank { Build.HARDWARE }
        } else {
            readCpuHardwareLine() ?: Build.HARDWARE
        }

        val securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH.ifBlank { "Unavailable" }
        } else {
            "Unavailable"
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensors = sensorManager?.getSensorList(Sensor.TYPE_ALL)
            ?.map { s ->
                DeviceSensorItem(
                    name = s.name,
                    vendor = s.vendor.ifBlank { "Unknown" },
                    typeName = friendlySensorType(s.type),
                    powerMa = s.power,
                    maxRange = s.maximumRange
                )
            }
            ?.sortedBy { it.name.lowercase(Locale.US) }
            ?: emptyList()

        val snapshot = DeviceControlManager.readSnapshot(context)
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpuCoreDetails = readCpuCores(coreCount)
        val gpuInfo = readGpuInfo(context)

        return FullDeviceInfo(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() },
            brand = Build.BRAND.replaceFirstChar { it.uppercaseChar() },
            model = Build.MODEL,
            device = Build.DEVICE,
            board = Build.BOARD,
            hardware = Build.HARDWARE,
            socLabel = socLabel,
            cpuCores = coreCount,
            cpuAbis = Build.SUPPORTED_ABIS.joinToString(", ").ifBlank { "Unknown" },
            cpuCoreDetails = cpuCoreDetails,
            gpuInfo = gpuInfo,
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            isLowMemory = memInfo.lowMemory,
            totalStorageBytes = totalStorage,
            freeStorageBytes = freeStorage,
            widthPx = widthPx,
            heightPx = heightPx,
            densityDpi = densityDpi,
            densityBucket = densityBucket,
            refreshRateHz = refreshHz,
            supportedRefreshRates = supportedRates,
            screenSizeInches = diagonalIn,
            androidVersion = Build.VERSION.RELEASE.ifBlank { "Unknown" },
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = securityPatch,
            buildId = Build.DISPLAY.ifBlank { Build.ID },
            buildType = Build.TYPE,
            bootloader = Build.BOOTLOADER.ifBlank { "Unavailable" },
            kernelVersion = System.getProperty("os.version").orEmpty().ifBlank { "Unavailable" },
            networkLabel = snapshot.networkLabel,
            sensors = sensors
        )
    }

    private fun readDisplayResolution(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun readInternalStorageBytes(): Pair<Long, Long> {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(0L to 0L)
    }

    private fun readCpuHardwareLine(): String? {
        return runCatching {
            File("/proc/cpuinfo").useLines { lines ->
                lines.firstOrNull { it.startsWith("Hardware", ignoreCase = true) }
                    ?.substringAfter(":")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    /**
     * Reads live per-core CPU frequency, min/max range, online flag, and scaling governor.
     * Safe to call repeatedly from Dispatchers.IO.
     */
    fun readCpuCores(knownCount: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)): List<CpuCoreInfo> {
        val procFallbackMhz = readCpuInfoMhzList()
        val coreDirs = runCatching {
            File("/sys/devices/system/cpu")
                .listFiles { f -> f.isDirectory && CPU_DIR_REGEX.matches(f.name) }
                ?.mapNotNull { it.name.removePrefix("cpu").toIntOrNull() }
                ?.sorted()
        }.getOrNull().orEmpty()

        val indices = if (coreDirs.isNotEmpty()) coreDirs else (0 until knownCount).toList()

        return indices.map { idx ->
            val base = "/sys/devices/system/cpu/cpu$idx"
            val onlineRaw = readSysfsLine("$base/online")
            val isOnline = if (idx == 0) true else onlineRaw != "0"

            val minKhz = readSysfsLong("$base/cpufreq/cpuinfo_min_freq")
                ?: readSysfsLong("$base/cpufreq/scaling_min_freq")
            val maxKhz = readSysfsLong("$base/cpufreq/cpuinfo_max_freq")
                ?: readSysfsLong("$base/cpufreq/scaling_max_freq")
            val curKhz = if (!isOnline) {
                0L
            } else {
                readSysfsLong("$base/cpufreq/scaling_cur_freq")
                    ?: readSysfsLong("$base/cpufreq/cpuinfo_cur_freq")
                    ?: procFallbackMhz.getOrNull(idx)?.let { (it * 1000.0).toLong() }
            }
            val governor = readSysfsLine("$base/cpufreq/scaling_governor")

            CpuCoreInfo(
                index = idx,
                currentKhz = curKhz?.takeIf { it > 0L },
                minKhz = minKhz?.takeIf { it > 0L },
                maxKhz = maxKhz?.takeIf { it > 0L },
                governor = governor?.takeIf { it.isNotBlank() },
                isOnline = isOnline
            )
        }
    }

    private fun readSysfsLine(path: String): String? {
        return runCatching {
            val file = File(path)
            if (!file.canRead()) return@runCatching null
            file.bufferedReader().use { it.readLine()?.trim() }
        }.getOrNull()
    }

    private fun readSysfsLong(path: String): Long? = readSysfsLine(path)?.toLongOrNull()

    private fun readCpuInfoMhzList(): List<Double> {
        return runCatching {
            val results = mutableListOf<Double>()
            File("/proc/cpuinfo").useLines { lines ->
                lines.forEach { line ->
                    if (line.startsWith("cpu MHz", ignoreCase = true) ||
                        line.startsWith("BogoMIPS", ignoreCase = true)
                    ) {
                        val valStr = line.substringAfter(":", "").trim()
                        val mhz = valStr.toDoubleOrNull()
                        if (mhz != null && line.startsWith("cpu MHz", ignoreCase = true)) {
                            results.add(mhz)
                        }
                    }
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    /**
     * Queries GPU details using a short-lived offscreen 1×1 EGL14 pbuffer context
     * plus PackageManager Vulkan feature flags. Must be called off the main thread.
     */
    fun readGpuInfo(context: Context): GpuInfo {
        val pm = context.packageManager
        val actMgr = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val glEsVersionLabel = actMgr?.deviceConfigurationInfo?.glEsVersion?.takeIf { it.isNotBlank() }
            ?: "Unknown"

        val vulkanSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        } else false

        val vulkanVersionRaw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            pm.systemAvailableFeatures
                .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                ?.version ?: 0
        } else 0

        val vulkanLevelRaw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            pm.systemAvailableFeatures
                .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }
                ?.version ?: -1
        } else -1

        val vulkanComputeRaw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.systemAvailableFeatures
                .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_COMPUTE }
                ?.version ?: -1
        } else -1

        val eglStrings = readOffscreenGlStrings()

        return GpuInfo(
            renderer = eglStrings.renderer,
            vendor = eglStrings.vendor,
            glVersion = eglStrings.version,
            glEsVersionLabel = "OpenGL ES $glEsVersionLabel",
            glslVersion = eglStrings.glslVersion,
            vulkanSupported = vulkanSupported,
            vulkanVersionLabel = if (vulkanSupported && vulkanVersionRaw > 0) {
                formatVulkanVersion(vulkanVersionRaw)
            } else if (vulkanSupported) {
                "Supported"
            } else {
                "Not supported"
            },
            vulkanLevelLabel = when (vulkanLevelRaw) {
                1 -> "Level 1 (Full)"
                0 -> "Level 0 (Baseline)"
                else -> if (vulkanSupported) "Reported" else "Unavailable"
            },
            vulkanComputeLabel = when {
                vulkanComputeRaw >= 0 -> "Level $vulkanComputeRaw"
                else -> "Unavailable"
            },
            extensions = eglStrings.extensions
        )
    }

    private data class GlStrings(
        val renderer: String = "Unavailable",
        val vendor: String = "Unavailable",
        val version: String = "Unavailable",
        val glslVersion: String = "Unavailable",
        val extensions: List<String> = emptyList()
    )

    private fun readOffscreenGlStrings(): GlStrings {
        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        val prevDisplay = EGL14.eglGetCurrentDisplay()
        val prevDraw = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW)
        val prevRead = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)
        val prevContext = EGL14.eglGetCurrentContext()

        return try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) return GlStrings()
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return GlStrings()

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] <= 0 || configs[0] == null
            ) {
                return GlStrings()
            }

            val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return GlStrings()

            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], surfaceAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) return GlStrings()

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return GlStrings()

            val renderer = GLES20.glGetString(GLES20.GL_RENDERER)?.takeIf { it.isNotBlank() } ?: "Unavailable"
            val vendor = GLES20.glGetString(GLES20.GL_VENDOR)?.takeIf { it.isNotBlank() } ?: "Unavailable"
            val glVer = GLES20.glGetString(GLES20.GL_VERSION)?.takeIf { it.isNotBlank() } ?: "Unavailable"
            val glsl = GLES20.glGetString(GLES20.GL_SHADING_LANGUAGE_VERSION)?.takeIf { it.isNotBlank() } ?: "Unavailable"
            val extRaw = GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty()
            val extList = extRaw.split(" ")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()

            GlStrings(
                renderer = renderer,
                vendor = vendor,
                version = glVer,
                glslVersion = glsl,
                extensions = extList
            )
        } catch (_: Throwable) {
            GlStrings()
        } finally {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                if (prevDisplay != EGL14.EGL_NO_DISPLAY && prevContext != EGL14.EGL_NO_CONTEXT) {
                    runCatching { EGL14.eglMakeCurrent(prevDisplay, prevDraw, prevRead, prevContext) }
                } else {
                    runCatching { EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT) }
                }
                if (eglSurface != EGL14.EGL_NO_SURFACE) runCatching { EGL14.eglDestroySurface(eglDisplay, eglSurface) }
                if (eglContext != EGL14.EGL_NO_CONTEXT) runCatching { EGL14.eglDestroyContext(eglDisplay, eglContext) }
            }
            EGL14.eglGetError()
        }
    }

    fun formatFrequencyKhz(khz: Long?): String {
        if (khz == null || khz <= 0L) return "N/A"
        val mhz = khz / 1000.0
        return if (mhz >= 1000.0) {
            String.format(Locale.US, "%.2f GHz", mhz / 1000.0)
        } else {
            String.format(Locale.US, "%.0f MHz", mhz)
        }
    }

    fun formatVulkanVersion(raw: Int): String {
        if (raw <= 0) return "Unavailable"
        val major = (raw ushr 22) and 0x7F
        val minor = (raw ushr 12) and 0x3FF
        val patch = raw and 0xFFF
        return "$major.$minor.$patch"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) return String.format(Locale.US, "%.2f GB", gb)
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.0f MB", mb)
    }

    fun formatSummary(info: FullDeviceInfo): String = buildString {
        appendLine("Device: ${info.manufacturer} ${info.model} (${info.device})")
        appendLine("Chipset / SoC: ${info.socLabel}")
        val peakKhz = info.cpuCoreDetails.mapNotNull { it.maxKhz }.maxOrNull()
        val peakTag = if (peakKhz != null) " • up to ${formatFrequencyKhz(peakKhz)}" else ""
        appendLine("CPU: ${info.cpuCores} cores$peakTag (${info.cpuAbis})")
        if (info.cpuCoreDetails.isNotEmpty()) {
            val coreSummary = info.cpuCoreDetails.joinToString(", ") { core ->
                val cur = if (!core.isOnline) "Offline" else formatFrequencyKhz(core.currentKhz)
                "C${core.index}:$cur"
            }
            appendLine("CPU Clocks: $coreSummary")
        }
        appendLine("GPU: ${info.gpuInfo.renderer} (${info.gpuInfo.vendor})")
        appendLine("Graphics API: ${info.gpuInfo.glEsVersionLabel} • Vulkan ${info.gpuInfo.vulkanVersionLabel} (${info.gpuInfo.extensions.size} GL ext)")
        appendLine("RAM: ${formatBytes(info.availableRamBytes)} free / ${formatBytes(info.totalRamBytes)} total")
        appendLine("Storage: ${formatBytes(info.freeStorageBytes)} free / ${formatBytes(info.totalStorageBytes)} total")
        appendLine("Display: ${info.widthPx}×${info.heightPx} • ${info.densityDpi} DPI (${info.densityBucket}) • ${info.refreshRateHz}Hz")
        appendLine("Supported Rates: ${info.supportedRefreshRates}")
        appendLine("Android: ${info.androidVersion} (API ${info.sdkInt}) • Patch ${info.securityPatch}")
        appendLine("Build: ${info.buildId} • Kernel ${info.kernelVersion}")
        appendLine("Sensors: ${info.sensors.size} available")
    }.trim()

    private val CPU_DIR_REGEX = Regex("^cpu\\d+$")

    private fun friendlySensorType(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_LIGHT -> "Ambient Light"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Accel"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Humidity"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Temperature"
        Sensor.TYPE_GAME_ROTATION_VECTOR -> "Game Rotation"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
        Sensor.TYPE_SIGNIFICANT_MOTION -> "Motion"
        else -> "Sensor"
    }
}
