package com.example.recorder

import android.content.Context
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class RecorderResolutionTemplate(
    val label: String,
    val targetShortSide: Int?,
    val description: String
) {
    DEVICE_NATIVE("Device Native", null, "Matches your screen resolution automatically"),
    FHD_1080P("1080p Full HD", 1080, "Crisp 1080p scaled to device aspect ratio"),
    HD_720P("720p Smooth HD", 720, "Smooth high-FPS recording & smaller files"),
    SD_480P("480p Lite", 480, "Lightweight 480p for long matches"),
    CUSTOM("Custom W × H", null, "Custom width, height & orientation")
}

enum class RecorderOrientation(val label: String) {
    MATCH_DEVICE("Match Screen"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class RecorderQuality(val label: String, val bitrateMbps: Int) {
    STANDARD("Standard • 6 Mbps", 6),
    HIGH("High • 12 Mbps", 12),
    ULTRA("Ultra • 20 Mbps", 20)
}

data class RecorderSettings(
    val template: RecorderResolutionTemplate = RecorderResolutionTemplate.DEVICE_NATIVE,
    val orientation: RecorderOrientation = RecorderOrientation.MATCH_DEVICE,
    val customWidth: Int = 1080,
    val customHeight: Int = 1920,
    val fps: Int = 60,
    val quality: RecorderQuality = RecorderQuality.HIGH,
    val recordInternalAudio: Boolean = true,
    val recordMicAudio: Boolean = false
)

data class RecordedVideoItem(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long
)

object RecorderResolutionCalculator {

    fun alignTo16(value: Int): Int {
        val clamped = value.coerceIn(240, 3840)
        return ((clamped + 8) / 16) * 16
    }

    fun readDeviceNativeResolution(context: Context): Pair<Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val (rawW, rawH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
        return alignTo16(rawW.coerceAtLeast(360)) to alignTo16(rawH.coerceAtLeast(360))
    }

    fun resolveDimensions(
        deviceWidth: Int,
        deviceHeight: Int,
        settings: RecorderSettings
    ): Pair<Int, Int> {
        val safeDevW = deviceWidth.coerceAtLeast(240)
        val safeDevH = deviceHeight.coerceAtLeast(240)
        val nativeShort = min(safeDevW, safeDevH)
        val nativeLong = max(safeDevW, safeDevH)
        val aspect = nativeLong.toFloat() / nativeShort.toFloat()

        val (baseW, baseH) = when (settings.template) {
            RecorderResolutionTemplate.DEVICE_NATIVE -> {
                alignTo16(safeDevW) to alignTo16(safeDevH)
            }
            RecorderResolutionTemplate.FHD_1080P,
            RecorderResolutionTemplate.HD_720P,
            RecorderResolutionTemplate.SD_480P -> {
                val targetShort = settings.template.targetShortSide ?: nativeShort
                val shortSide = alignTo16(targetShort)
                val longSide = alignTo16((shortSide * aspect).roundToInt())
                if (safeDevW <= safeDevH) {
                    shortSide to longSide
                } else {
                    longSide to shortSide
                }
            }
            RecorderResolutionTemplate.CUSTOM -> {
                alignTo16(settings.customWidth) to alignTo16(settings.customHeight)
            }
        }

        return when (settings.orientation) {
            RecorderOrientation.MATCH_DEVICE -> baseW to baseH
            RecorderOrientation.PORTRAIT -> min(baseW, baseH) to max(baseW, baseH)
            RecorderOrientation.LANDSCAPE -> max(baseW, baseH) to min(baseW, baseH)
        }
    }
}
