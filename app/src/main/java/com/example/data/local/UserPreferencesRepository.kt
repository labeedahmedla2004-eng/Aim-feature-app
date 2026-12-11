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
    val crosshairStyle: CrosshairStyle = CrosshairStyle.CLASSIC_CROSS,
    val crosshairColorIndex: Int = 0,
    val crosshairConfig: CrosshairConfig = CrosshairConfig(),
    val hapticsEnabled: Boolean = true,
    val overlayActive: Boolean = false,
    val overlayShowTimer: Boolean = true,
    val overlayShowStats: Boolean = true,
    val overlayShowCrosshairCue: Boolean = true,
    val overlayShowPracticeCue: Boolean = true,
    val overlayShowCenterReticle: Boolean = true,
    val overlayShowFps: Boolean = true,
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
            snapAssistStrength = prefs[Keys.SNAP_ASSIST_STRENGTH] ?: 0.45f,
            crosshairStyle = style,
            crosshairColorIndex = colorIdx,
            crosshairConfig = crosshairConfig,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            overlayActive = prefs[Keys.OVERLAY_ACTIVE] ?: false,
            overlayShowTimer = prefs[Keys.OVERLAY_SHOW_TIMER] ?: true,
            overlayShowStats = prefs[Keys.OVERLAY_SHOW_STATS] ?: true,
            overlayShowCrosshairCue = prefs[Keys.OVERLAY_SHOW_CROSSHAIR_CUE] ?: true,
            overlayShowPracticeCue = prefs[Keys.OVERLAY_SHOW_PRACTICE_CUE] ?: true,
            overlayShowCenterReticle = prefs[Keys.OVERLAY_SHOW_CENTER_RETICLE] ?: true,
            overlayShowFps = prefs[Keys.OVERLAY_SHOW_FPS] ?: true,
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
        context.vanguardDataStore.edit { it[Keys.SNAP_ASSIST_STRENGTH] = strength.coerceIn(0.2f, 0.75f) }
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
