package com.example.device

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.Display
import kotlin.math.roundToInt

data class DeviceSnapshot(
    val canWriteSettings: Boolean = false,
    val canDrawOverlays: Boolean = false,
    val canManageDnd: Boolean = false,
    val brightness: Int = 128,
    val autoBrightness: Boolean = false,
    val screenTimeoutMs: Int = 60_000,
    val autoRotate: Boolean = true,
    val mediaVolume: Int = 8,
    val mediaMaxVolume: Int = 15,
    val dndEnabled: Boolean = false,
    val batteryPercent: Int = 100,
    val batteryTempC: Float = 0f,
    val isCharging: Boolean = false,
    val freeRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val freeRamPercent: Int = 0,
    val displayRefreshHz: Int = 60,
    val networkLabel: String = "Offline"
)

object DeviceControlManager {

    @Volatile
    private var cachedLowRam: Boolean? = null

    /**
     * Detects low-end / low-RAM devices (API isLowRamDevice or <= 3.2 GB total RAM).
     * Result is cached in memory to avoid repeated ActivityManager IPC calls.
     */
    fun isLowRamDevice(context: Context): Boolean {
        cachedLowRam?.let { return it }
        val actMgr = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLow = if (actMgr != null) {
            val memInfo = ActivityManager.MemoryInfo()
            actMgr.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
            actMgr.isLowRamDevice || (memInfo.totalMem > 0L && totalGb <= 3.2)
        } else false
        cachedLowRam = isLow
        return isLow
    }

    fun readSnapshot(context: Context): DeviceSnapshot {
        val resolver = context.contentResolver
        val canWrite = Settings.System.canWrite(context)
        val canOverlay = Settings.canDrawOverlays(context)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val canDnd = nm?.isNotificationPolicyAccessGranted == true
        val dndActive = if (nm != null) {
            nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        } else false

        val brightness = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128).coerceIn(10, 255)

        val autoBright = runCatching {
            Settings.System.getInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrDefault(false)

        val timeoutMs = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        }.getOrDefault(60_000)

        val autoRotate = runCatching {
            Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
        }.getOrDefault(true)

        val amAudio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaVol = amAudio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val mediaMax = amAudio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batTempC = rawTemp / 10f
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val actMgr = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actMgr?.getMemoryInfo(memInfo)
        val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val freeMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val freePct = ((memInfo.availMem * 100L) / memInfo.totalMem.coerceAtLeast(1L)).toInt().coerceIn(0, 100)

        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val hz = (dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f).roundToInt().coerceAtLeast(30)

        val networkLabel = readNetworkLabel(context)

        return DeviceSnapshot(
            canWriteSettings = canWrite,
            canDrawOverlays = canOverlay,
            canManageDnd = canDnd,
            brightness = brightness,
            autoBrightness = autoBright,
            screenTimeoutMs = timeoutMs,
            autoRotate = autoRotate,
            mediaVolume = mediaVol,
            mediaMaxVolume = mediaMax,
            dndEnabled = dndActive,
            batteryPercent = batPct,
            batteryTempC = batTempC,
            isCharging = charging,
            freeRamMb = freeMb,
            totalRamMb = totalMb,
            freeRamPercent = freePct,
            displayRefreshHz = hz,
            networkLabel = networkLabel
        )
    }

    private fun readNetworkLabel(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "Offline"
        val active = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(active) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    fun setBrightness(context: Context, brightness: Int): Boolean {
        if (!Settings.System.canWrite(context)) return false
        val clamped = brightness.coerceIn(10, 255)
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                clamped
            )
            true
        }.getOrDefault(false)
    }

    fun stepBrightness(context: Context, delta: Int): Int? {
        if (!Settings.System.canWrite(context)) return null
        val current = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        }.getOrDefault(128)
        val next = (current + delta).coerceIn(15, 255)
        return if (setBrightness(context, next)) next else null
    }

    fun setAutoBrightness(context: Context, enabled: Boolean): Boolean {
        if (!Settings.System.canWrite(context)) return false
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (enabled) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            true
        }.getOrDefault(false)
    }

    fun setScreenTimeoutMs(context: Context, timeoutMs: Int): Boolean {
        if (!Settings.System.canWrite(context)) return false
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                timeoutMs
            )
            true
        }.getOrDefault(false)
    }

    fun setAutoRotate(context: Context, enabled: Boolean): Boolean {
        if (!Settings.System.canWrite(context)) return false
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enabled) 1 else 0
            )
            true
        }.getOrDefault(false)
    }

    fun setMediaVolume(context: Context, volume: Int): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val clamped = volume.coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        return am.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    fun stepMediaVolume(context: Context, delta: Int): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return setMediaVolume(context, current + delta)
    }

    fun setDndEnabled(context: Context, enabled: Boolean): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        nm.setInterruptionFilter(
            if (enabled) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return true
    }

    fun openWriteSettingsPermission(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openOverlayPermission(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openDndPolicyPermission(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageStatsPermission(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
