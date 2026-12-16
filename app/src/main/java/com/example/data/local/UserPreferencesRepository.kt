package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.data.model.SmoothingCurve
import com.example.recorder.RecorderOrientation
import com.example.recorder.RecorderQuality
import com.example.recorder.RecorderResolutionTemplate
import com.example.recorder.RecorderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vanguardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vanguard_aim_prefs"
)

data class UserPreferences(
    val dailyGoalSessions: Int = 3,
    val sessionsCompletedToday: Int = 0,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val streakAlertsEnabled: Boolean = true,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val lastTrainedEpochDay: Long = -1L,
    // Strictly disabled by default per specification
    val snapAssistOptIn: Boolean = false,
    val snapAssistStrength: Float = 0.45f,
    val deadzoneRadius: Float = 0.08f,
    val smoothingCurve: SmoothingCurve = SmoothingCurve.LINEAR,
    val smoothingStrength: Float = 0.35f,
    val smoothingCurveExponent: Float = 1.0f,
    val crosshairStyle: CrosshairStyle = CrosshairStyle.CLASSIC_CROSS,
    val crosshairColorIndex: Int = 0,
    val crosshairConfig: CrosshairConfig = CrosshairConfig(),
    val hapticsEnabled: Boolean = true,
    val overlayActive: Boolean = false,
    val overlayShowTimer: Boolean = true,
    val overlayShowStats: Boolean = false,
    val overlayShowCrosshairCue: Boolean = false,
    val overlayShowPracticeCue: Boolean = false,
    val overlayShowCenterReticle: Boolean = false,
    val overlayShowFps: Boolean = true,
    val overlayShowBattery: Boolean = true,
    val overlayShowRam: Boolean = true,
    val overlayShowNetwork: Boolean = true,
    val overlayShowPing: Boolean = true,
    val overlayBubbleIcon: String = "pulse",
    val overlayShowQuickControls: Boolean = true,
    val overlayShowCastTelemetry: Boolean = true,
    val overlayStartMinimized: Boolean = false,
    val overlayOpacity: Float = 0.92f,
    val overlayAccentColorArgb: Long = 0xFF00E5FFL,
    val overlayCompactMode: Boolean = false,
    val overlayAutoEnableOnCastAndMonitor: Boolean = false,
    val autoScanGamesEnabled: Boolean = true,
    val autoOverlayForGamesEnabled: Boolean = false,
    val recorderSettings: RecorderSettings = RecorderSettings(),
    val onboardingDismissed: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DAILY_GOAL_SESSIONS = intPreferencesKey("daily_goal_sessions")
        val SESSIONS_TODAY = intPreferencesKey("sessions_today")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val STREAK_ALERTS_ENABLED = booleanPreferencesKey("streak_alerts_enabled")
        val CURRENT_STREAK_DAYS = intPreferencesKey("current_streak_days")
        val LONGEST_STREAK_DAYS = intPreferencesKey("longest_streak_days")
        val LAST_TRAINED_EPOCH_DAY = longPreferencesKey("last_trained_epoch_day")
        val SNAP_ASSIST_OPT_IN = booleanPreferencesKey("snap_assist_opt_in")
        val SNAP_ASSIST_STRENGTH = floatPreferencesKey("snap_assist_strength")
        val DEADZONE_RADIUS = floatPreferencesKey("deadzone_radius")
        val SMOOTHING_CURVE = stringPreferencesKey("smoothing_curve")
        val SMOOTHING_STRENGTH = floatPreferencesKey("smoothing_strength")
        val SMOOTHING_CURVE_EXPONENT = floatPreferencesKey("smoothing_curve_exponent")
        val CROSSHAIR_STYLE = stringPreferencesKey("crosshair_style")
        val CROSSHAIR_COLOR_INDEX = intPreferencesKey("crosshair_color_index")
        val CROSSHAIR_COLOR_ARGB = longPreferencesKey("crosshair_color_argb")
        val CROSSHAIR_THICKNESS = floatPreferencesKey("crosshair_thickness")
        val CROSSHAIR_GAP = floatPreferencesKey("crosshair_gap")
        val CROSSHAIR_LENGTH = floatPreferencesKey("crosshair_length")
        val CROSSHAIR_DOT_ENABLED = booleanPreferencesKey("crosshair_dot_enabled")
        val CROSSHAIR_DOT_SIZE = floatPreferencesKey("crosshair_dot_size")
        val CROSSHAIR_OUTLINE_ENABLED = booleanPreferencesKey("crosshair_outline_enabled")
        val CROSSHAIR_OPACITY = floatPreferencesKey("crosshair_opacity")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val OVERLAY_ACTIVE = booleanPreferencesKey("overlay_active")
        val OVERLAY_SHOW_TIMER = booleanPreferencesKey("overlay_show_timer")
        val OVERLAY_SHOW_STATS = booleanPreferencesKey("overlay_show_stats")
        val OVERLAY_SHOW_CROSSHAIR_CUE = booleanPreferencesKey("overlay_show_crosshair_cue")
        val OVERLAY_SHOW_PRACTICE_CUE = booleanPreferencesKey("overlay_show_practice_cue")
        val OVERLAY_SHOW_CENTER_RETICLE = booleanPreferencesKey("overlay_show_center_reticle")
        val OVERLAY_SHOW_FPS = booleanPreferencesKey("overlay_show_fps")
        val OVERLAY_SHOW_BATTERY = booleanPreferencesKey("overlay_show_battery")
        val OVERLAY_SHOW_RAM = booleanPreferencesKey("overlay_show_ram")
        val OVERLAY_SHOW_NETWORK = booleanPreferencesKey("overlay_show_network")
        val OVERLAY_SHOW_PING = booleanPreferencesKey("overlay_show_ping")
        val OVERLAY_BUBBLE_ICON = stringPreferencesKey("overlay_bubble_icon")
        val OVERLAY_SHOW_QUICK_CONTROLS = booleanPreferencesKey("overlay_show_quick_controls")
        val OVERLAY_SHOW_CAST_TELEMETRY = booleanPreferencesKey("overlay_show_cast_telemetry")
        val OVERLAY_START_MINIMIZED = booleanPreferencesKey("overlay_start_minimized")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_ACCENT_ARGB = longPreferencesKey("overlay_accent_argb")
        val OVERLAY_COMPACT_MODE = booleanPreferencesKey("overlay_compact_mode")
        val OVERLAY_AUTO_ENABLE = booleanPreferencesKey("overlay_auto_enable_cast_monitor")
        val AUTO_SCAN_GAMES_ENABLED = booleanPreferencesKey("auto_scan_games_enabled")
        val AUTO_OVERLAY_FOR_GAMES_ENABLED = booleanPreferencesKey("auto_overlay_for_games_enabled")
        val RECORDER_TEMPLATE = stringPreferencesKey("recorder_template")
        val RECORDER_ORIENTATION = stringPreferencesKey("recorder_orientation")
        val RECORDER_CUSTOM_W = intPreferencesKey("recorder_custom_w")
        val RECORDER_CUSTOM_H = intPreferencesKey("recorder_custom_h")
        val RECORDER_FPS = intPreferencesKey("recorder_fps")
        val RECORDER_QUALITY = stringPreferencesKey("recorder_quality")
        val RECORDER_INTERNAL_AUDIO = booleanPreferencesKey("recorder_internal_audio")
        val RECORDER_MIC_AUDIO = booleanPreferencesKey("recorder_mic_audio")
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
    }

    val preferencesFlow: Flow<UserPreferences> = context.vanguardDataStore.data.map { prefs ->
        val todayEpoch = System.currentTimeMillis() / MILLIS_PER_DAY
        val lastEpoch = prefs[Keys.LAST_TRAINED_EPOCH_DAY] ?: -1L
        val rawSessionsToday = prefs[Keys.SESSIONS_TODAY] ?: 0
        val effectiveSessionsToday = if (lastEpoch == todayEpoch) rawSessionsToday else 0
        val rawStreak = prefs[Keys.CURRENT_STREAK_DAYS] ?: 0
        val effectiveStreak = if (lastEpoch != -1L && todayEpoch - lastEpoch > 1L) 0 else rawStreak

        val styleName = prefs[Keys.CROSSHAIR_STYLE] ?: CrosshairStyle.CLASSIC_CROSS.name
        val style = CrosshairStyle.entries.find { it.name == styleName } ?: CrosshairStyle.CLASSIC_CROSS
        val colorIdx = prefs[Keys.CROSSHAIR_COLOR_INDEX] ?: 0
        val defaultPalette = listOf(0xFF00E5FFL, 0xFF00E676L, 0xFFFF9100L, 0xFFF1F5F9L, 0xFFFF3B5CL)
        val colorArgb = prefs[Keys.CROSSHAIR_COLOR_ARGB] ?: defaultPalette[colorIdx.coerceIn(0, defaultPalette.lastIndex)]
        val crosshairConfig = CrosshairConfig(
            style = style,
            colorArgb = colorArgb,
            thicknessDp = prefs[Keys.CROSSHAIR_THICKNESS] ?: 2.5f,
            gapDp = prefs[Keys.CROSSHAIR_GAP] ?: 5.0f,
            lengthDp = prefs[Keys.CROSSHAIR_LENGTH] ?: 11.0f,
            centerDotEnabled = prefs[Keys.CROSSHAIR_DOT_ENABLED] ?: true,
            centerDotSizeDp = prefs[Keys.CROSSHAIR_DOT_SIZE] ?: 2.5f,
            outlineEnabled = prefs[Keys.CROSSHAIR_OUTLINE_ENABLED] ?: true,
            opacity = prefs[Keys.CROSSHAIR_OPACITY] ?: 1.0f
        )

        UserPreferences(
            dailyGoalSessions = prefs[Keys.DAILY_GOAL_SESSIONS] ?: 3,
            sessionsCompletedToday = effectiveSessionsToday,
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: true,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 19,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
            streakAlertsEnabled = prefs[Keys.STREAK_ALERTS_ENABLED] ?: true,
            currentStreakDays = effectiveStreak,
            longestStreakDays = prefs[Keys.LONGEST_STREAK_DAYS] ?: 0,
            lastTrainedEpochDay = lastEpoch,
            snapAssistOptIn = prefs[Keys.SNAP_ASSIST_OPT_IN] ?: false,
            snapAssistStrength = (prefs[Keys.SNAP_ASSIST_STRENGTH] ?: 0.45f).coerceIn(0.05f, 1.0f),
            deadzoneRadius = (prefs[Keys.DEADZONE_RADIUS] ?: 0.08f).coerceIn(0.0f, 0.35f),
            smoothingCurve = SmoothingCurve.entries.find {
                it.name == (prefs[Keys.SMOOTHING_CURVE] ?: SmoothingCurve.LINEAR.name)
            } ?: SmoothingCurve.LINEAR,
            smoothingStrength = (prefs[Keys.SMOOTHING_STRENGTH] ?: 0.35f).coerceIn(0.0f, 0.90f),
            smoothingCurveExponent = (prefs[Keys.SMOOTHING_CURVE_EXPONENT] ?: 1.0f).coerceIn(0.50f, 2.50f),
            crosshairStyle = style,
            crosshairColorIndex = colorIdx,
            crosshairConfig = crosshairConfig,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            overlayActive = prefs[Keys.OVERLAY_ACTIVE] ?: false,
            overlayShowTimer = prefs[Keys.OVERLAY_SHOW_TIMER] ?: true,
            overlayShowStats = prefs[Keys.OVERLAY_SHOW_STATS] ?: false,
            overlayShowCrosshairCue = prefs[Keys.OVERLAY_SHOW_CROSSHAIR_CUE] ?: false,
            overlayShowPracticeCue = prefs[Keys.OVERLAY_SHOW_PRACTICE_CUE] ?: false,
            overlayShowCenterReticle = prefs[Keys.OVERLAY_SHOW_CENTER_RETICLE] ?: false,
            overlayShowFps = prefs[Keys.OVERLAY_SHOW_FPS] ?: true,
            overlayShowBattery = prefs[Keys.OVERLAY_SHOW_BATTERY] ?: true,
            overlayShowRam = prefs[Keys.OVERLAY_SHOW_RAM] ?: true,
            overlayShowNetwork = prefs[Keys.OVERLAY_SHOW_NETWORK] ?: true,
            overlayShowPing = prefs[Keys.OVERLAY_SHOW_PING] ?: true,
            overlayBubbleIcon = prefs[Keys.OVERLAY_BUBBLE_ICON] ?: "pulse",
            overlayShowQuickControls = prefs[Keys.OVERLAY_SHOW_QUICK_CONTROLS] ?: true,
            overlayShowCastTelemetry = prefs[Keys.OVERLAY_SHOW_CAST_TELEMETRY] ?: true,
            overlayStartMinimized = prefs[Keys.OVERLAY_START_MINIMIZED] ?: false,
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.92f).coerceIn(0.30f, 1.0f),
            overlayAccentColorArgb = prefs[Keys.OVERLAY_ACCENT_ARGB] ?: 0xFF00E5FFL,
            overlayCompactMode = prefs[Keys.OVERLAY_COMPACT_MODE] ?: false,
            overlayAutoEnableOnCastAndMonitor = prefs[Keys.OVERLAY_AUTO_ENABLE] ?: false,
            autoScanGamesEnabled = prefs[Keys.AUTO_SCAN_GAMES_ENABLED] ?: true,
            autoOverlayForGamesEnabled = prefs[Keys.AUTO_OVERLAY_FOR_GAMES_ENABLED] ?: false,
            recorderSettings = RecorderSettings(
                template = RecorderResolutionTemplate.entries.find {
                    it.name == (prefs[Keys.RECORDER_TEMPLATE] ?: RecorderResolutionTemplate.DEVICE_NATIVE.name)
                } ?: RecorderResolutionTemplate.DEVICE_NATIVE,
                orientation = RecorderOrientation.entries.find {
                    it.name == (prefs[Keys.RECORDER_ORIENTATION] ?: RecorderOrientation.MATCH_DEVICE.name)
                } ?: RecorderOrientation.MATCH_DEVICE,
                customWidth = (prefs[Keys.RECORDER_CUSTOM_W] ?: 1080).coerceIn(240, 3840),
                customHeight = (prefs[Keys.RECORDER_CUSTOM_H] ?: 1920).coerceIn(240, 3840),
                fps = (prefs[Keys.RECORDER_FPS] ?: 60).coerceIn(24, 60),
                quality = RecorderQuality.entries.find {
                    it.name == (prefs[Keys.RECORDER_QUALITY] ?: RecorderQuality.HIGH.name)
                } ?: RecorderQuality.HIGH,
                recordInternalAudio = prefs[Keys.RECORDER_INTERNAL_AUDIO] ?: true,
                recordMicAudio = prefs[Keys.RECORDER_MIC_AUDIO] ?: false
            ),
            onboardingDismissed = prefs[Keys.ONBOARDING_DISMISSED] ?: false
        )
    }

    suspend fun recordSessionForStreak() {
        val todayEpoch = System.currentTimeMillis() / MILLIS_PER_DAY
        context.vanguardDataStore.edit { prefs ->
            val lastEpoch = prefs[Keys.LAST_TRAINED_EPOCH_DAY] ?: -1L
            val currentStreak = prefs[Keys.CURRENT_STREAK_DAYS] ?: 0
            val longestStreak = prefs[Keys.LONGEST_STREAK_DAYS] ?: 0
            val prevTodayCount = if (lastEpoch == todayEpoch) (prefs[Keys.SESSIONS_TODAY] ?: 0) else 0

            val updatedStreak = when {
                lastEpoch == todayEpoch -> maxOf(1, currentStreak)
                lastEpoch == todayEpoch - 1L -> currentStreak + 1
                else -> 1
            }

            prefs[Keys.LAST_TRAINED_EPOCH_DAY] = todayEpoch
            prefs[Keys.SESSIONS_TODAY] = prevTodayCount + 1
            prefs[Keys.CURRENT_STREAK_DAYS] = updatedStreak
            prefs[Keys.LONGEST_STREAK_DAYS] = maxOf(longestStreak, updatedStreak)
        }
    }

    suspend fun setSnapAssistOptIn(enabled: Boolean) {
        context.vanguardDataStore.edit { it[Keys.SNAP_ASSIST_OPT_IN] = enabled }
    }

    suspend fun setSnapAssistStrength(strength: Float) {
        context.vanguardDataStore.edit { it[Keys.SNAP_ASSIST_STRENGTH] = strength.coerceIn(0.05f, 1.0f) }
    }

    suspend fun setDeadzoneRadius(radius: Float) {
        context.vanguardDataStore.edit { it[Keys.DEADZONE_RADIUS] = radius.coerceIn(0.0f, 0.35f) }
    }

    suspend fun setSmoothingCurve(curve: SmoothingCurve) {
        context.vanguardDataStore.edit {
            it[Keys.SMOOTHING_CURVE] = curve.name
            if (curve != SmoothingCurve.CUSTOM) {
                it[Keys.SMOOTHING_CURVE_EXPONENT] = curve.defaultExponent
            }
        }
    }

    suspend fun setSmoothingStrength(strength: Float) {
        context.vanguardDataStore.edit { it[Keys.SMOOTHING_STRENGTH] = strength.coerceIn(0.0f, 0.90f) }
    }

    suspend fun setSmoothingCurveExponent(exponent: Float) {
        context.vanguardDataStore.edit {
            it[Keys.SMOOTHING_CURVE] = SmoothingCurve.CUSTOM.name
            it[Keys.SMOOTHING_CURVE_EXPONENT] = exponent.coerceIn(0.50f, 2.50f)
        }
    }

    suspend fun resetAimTuningDefaults() {
        context.vanguardDataStore.edit {
            it[Keys.SNAP_ASSIST_OPT_IN] = false
            it[Keys.SNAP_ASSIST_STRENGTH] = 0.45f
            it[Keys.DEADZONE_RADIUS] = 0.08f
            it[Keys.SMOOTHING_CURVE] = SmoothingCurve.LINEAR.name
            it[Keys.SMOOTHING_STRENGTH] = 0.35f
            it[Keys.SMOOTHING_CURVE_EXPONENT] = 1.0f
        }
    }

    suspend fun setCrosshairStyle(style: CrosshairStyle) {
        context.vanguardDataStore.edit { it[Keys.CROSSHAIR_STYLE] = style.name }
    }

    suspend fun setCrosshairColorIndex(index: Int) {
        val defaultPalette = listOf(0xFF00E5FFL, 0xFF00E676L, 0xFFFF9100L, 0xFFF1F5F9L, 0xFFFF3B5CL)
        context.vanguardDataStore.edit {
            it[Keys.CROSSHAIR_COLOR_INDEX] = index
            it[Keys.CROSSHAIR_COLOR_ARGB] = defaultPalette[index.coerceIn(0, defaultPalette.lastIndex)]
        }
    }

    suspend fun setCrosshairConfig(config: CrosshairConfig) {
        context.vanguardDataStore.edit {
            it[Keys.CROSSHAIR_STYLE] = config.style.name
            it[Keys.CROSSHAIR_COLOR_ARGB] = config.colorArgb
            it[Keys.CROSSHAIR_THICKNESS] = config.thicknessDp.coerceIn(1f, 6f)
            it[Keys.CROSSHAIR_GAP] = config.gapDp.coerceIn(0f, 18f)
            it[Keys.CROSSHAIR_LENGTH] = config.lengthDp.coerceIn(4f, 24f)
            it[Keys.CROSSHAIR_DOT_ENABLED] = config.centerDotEnabled
            it[Keys.CROSSHAIR_DOT_SIZE] = config.centerDotSizeDp.coerceIn(1.5f, 6f)
            it[Keys.CROSSHAIR_OUTLINE_ENABLED] = config.outlineEnabled
            it[Keys.CROSSHAIR_OPACITY] = config.opacity.coerceIn(0.35f, 1f)
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.vanguardDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setDailyGoalSessions(goal: Int) {
        context.vanguardDataStore.edit { it[Keys.DAILY_GOAL_SESSIONS] = goal.coerceIn(1, 10) }
    }

    suspend fun setReminderSettings(enabled: Boolean, hour: Int, minute: Int, streakAlerts: Boolean) {
        context.vanguardDataStore.edit {
            it[Keys.REMINDER_ENABLED] = enabled
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
            it[Keys.STREAK_ALERTS_ENABLED] = streakAlerts
        }
    }

    suspend fun setOverlayActive(active: Boolean) {
        context.vanguardDataStore.edit { it[Keys.OVERLAY_ACTIVE] = active }
    }

    suspend fun updateOverlayFields(
        showTimer: Boolean,
        showStats: Boolean,
        showCrosshairCue: Boolean,
        showPracticeCue: Boolean,
        showCenterReticle: Boolean,
        showFps: Boolean
    ) {
        context.vanguardDataStore.edit {
            it[Keys.OVERLAY_SHOW_TIMER] = showTimer
            it[Keys.OVERLAY_SHOW_STATS] = showStats
            it[Keys.OVERLAY_SHOW_CROSSHAIR_CUE] = showCrosshairCue
            it[Keys.OVERLAY_SHOW_PRACTICE_CUE] = showPracticeCue
            it[Keys.OVERLAY_SHOW_CENTER_RETICLE] = showCenterReticle
            it[Keys.OVERLAY_SHOW_FPS] = showFps
        }
    }

    suspend fun updateMonitorHudConfig(
        showFps: Boolean,
        showBattery: Boolean,
        showRam: Boolean,
        showNetwork: Boolean,
        showTimer: Boolean,
        showQuickControls: Boolean,
        showCastTelemetry: Boolean,
        showCenterReticle: Boolean,
        startMinimized: Boolean,
        compactMode: Boolean,
        opacity: Float,
        accentColorArgb: Long
    ) {
        context.vanguardDataStore.edit {
            it[Keys.OVERLAY_SHOW_FPS] = showFps
            it[Keys.OVERLAY_SHOW_BATTERY] = showBattery
            it[Keys.OVERLAY_SHOW_RAM] = showRam
            it[Keys.OVERLAY_SHOW_NETWORK] = showNetwork
            it[Keys.OVERLAY_SHOW_TIMER] = showTimer
            it[Keys.OVERLAY_SHOW_QUICK_CONTROLS] = showQuickControls
            it[Keys.OVERLAY_SHOW_CAST_TELEMETRY] = showCastTelemetry
            it[Keys.OVERLAY_SHOW_CENTER_RETICLE] = showCenterReticle
            it[Keys.OVERLAY_START_MINIMIZED] = startMinimized
            it[Keys.OVERLAY_COMPACT_MODE] = compactMode
            it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.30f, 1.0f)
            it[Keys.OVERLAY_ACCENT_ARGB] = accentColorArgb
        }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        context.vanguardDataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.30f, 1.0f) }
    }

    suspend fun setOverlayShowPing(show: Boolean) {
        context.vanguardDataStore.edit { it[Keys.OVERLAY_SHOW_PING] = show }
    }

    suspend fun setOverlayBubbleIcon(iconKey: String) {
        context.vanguardDataStore.edit { it[Keys.OVERLAY_BUBBLE_ICON] = iconKey }
    }

    suspend fun setOverlayAutoEnable(enabled: Boolean) {
        context.vanguardDataStore.edit { it[Keys.OVERLAY_AUTO_ENABLE] = enabled }
    }

    suspend fun setAutoScanGamesEnabled(enabled: Boolean) {
        context.vanguardDataStore.edit { it[Keys.AUTO_SCAN_GAMES_ENABLED] = enabled }
    }

    suspend fun setAutoOverlayForGamesEnabled(enabled: Boolean) {
        context.vanguardDataStore.edit { it[Keys.AUTO_OVERLAY_FOR_GAMES_ENABLED] = enabled }
    }

    suspend fun updateRecorderSettings(settings: RecorderSettings) {
        context.vanguardDataStore.edit {
            it[Keys.RECORDER_TEMPLATE] = settings.template.name
            it[Keys.RECORDER_ORIENTATION] = settings.orientation.name
            it[Keys.RECORDER_CUSTOM_W] = settings.customWidth.coerceIn(240, 3840)
            it[Keys.RECORDER_CUSTOM_H] = settings.customHeight.coerceIn(240, 3840)
            it[Keys.RECORDER_FPS] = settings.fps.coerceIn(24, 60)
            it[Keys.RECORDER_QUALITY] = settings.quality.name
            it[Keys.RECORDER_INTERNAL_AUDIO] = settings.recordInternalAudio
            it[Keys.RECORDER_MIC_AUDIO] = settings.recordMicAudio
        }
    }

    suspend fun dismissOnboarding() {
        context.vanguardDataStore.edit { it[Keys.ONBOARDING_DISMISSED] = true }
    }

    suspend fun resetStreakAndPrefs() {
        context.vanguardDataStore.edit {
            it[Keys.CURRENT_STREAK_DAYS] = 0
            it[Keys.SESSIONS_TODAY] = 0
            it[Keys.LAST_TRAINED_EPOCH_DAY] = -1L
            it[Keys.SNAP_ASSIST_OPT_IN] = false
        }
    }

    companion object {
        const val MILLIS_PER_DAY = 86_400_000L
    }
}
