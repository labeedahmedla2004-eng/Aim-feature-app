package com.example.data.repository

import com.example.data.local.CalibrationProfileEntity
import com.example.data.local.CrosshairPresetEntity
import com.example.data.local.DrillSessionEntity
import com.example.data.local.GameProfileEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VanguardDao
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.data.model.SmoothingCurve
import com.example.recorder.RecorderSettings
import kotlinx.coroutines.flow.Flow

class AimTrainingRepository(
    private val dao: VanguardDao,
    private val prefsRepo: UserPreferencesRepository
) {
    val allSessions: Flow<List<DrillSessionEntity>> = dao.observeAllSessions()
    val recentSessions: Flow<List<DrillSessionEntity>> = dao.observeRecentSessions(30)
    val calibrationProfiles: Flow<List<CalibrationProfileEntity>> = dao.observeCalibrationProfiles()
    val crosshairPresets: Flow<List<CrosshairPresetEntity>> = dao.observeCrosshairPresets()
    val gameProfiles: Flow<List<GameProfileEntity>> = dao.observeGameProfiles()
    val preferences: Flow<UserPreferences> = prefsRepo.preferencesFlow

    suspend fun saveDrillSession(session: DrillSessionEntity): Long {
        val insertedId = dao.insertSession(session)
        prefsRepo.recordSessionForStreak()
        return insertedId
    }

    suspend fun deleteSession(id: Long) = dao.deleteSessionById(id)

    suspend fun saveCalibrationProfile(profile: CalibrationProfileEntity): Long =
        dao.insertCalibrationProfile(profile)

    suspend fun deleteCalibrationProfile(id: Long) = dao.deleteCalibrationProfile(id)

    suspend fun clearAllLocalData() {
        dao.clearAllSessions()
        prefsRepo.resetStreakAndPrefs()
    }

    suspend fun saveCrosshairPreset(preset: CrosshairPresetEntity): Long =
        dao.insertCrosshairPreset(preset)

    suspend fun deleteCrosshairPreset(id: Long) = dao.deleteCrosshairPreset(id)

    suspend fun upsertGameProfile(profile: GameProfileEntity) = dao.upsertGameProfile(profile)

    suspend fun upsertGameProfiles(profiles: List<GameProfileEntity>) = dao.upsertGameProfiles(profiles)

    suspend fun deleteGameProfile(packageName: String) = dao.deleteGameProfile(packageName)

    suspend fun markGamePlayed(packageName: String, playedAtMillis: Long = System.currentTimeMillis()) =
        dao.markGamePlayed(packageName, playedAtMillis)

    suspend fun setSnapAssistOptIn(enabled: Boolean) = prefsRepo.setSnapAssistOptIn(enabled)
    suspend fun setSnapAssistStrength(strength: Float) = prefsRepo.setSnapAssistStrength(strength)
    suspend fun setDeadzoneRadius(radius: Float) = prefsRepo.setDeadzoneRadius(radius)
    suspend fun setSmoothingCurve(curve: SmoothingCurve) = prefsRepo.setSmoothingCurve(curve)
    suspend fun setSmoothingStrength(strength: Float) = prefsRepo.setSmoothingStrength(strength)
    suspend fun setSmoothingCurveExponent(exponent: Float) = prefsRepo.setSmoothingCurveExponent(exponent)
    suspend fun resetAimTuningDefaults() = prefsRepo.resetAimTuningDefaults()
    suspend fun setCrosshairStyle(style: CrosshairStyle) = prefsRepo.setCrosshairStyle(style)
    suspend fun setCrosshairColorIndex(index: Int) = prefsRepo.setCrosshairColorIndex(index)
    suspend fun setCrosshairConfig(config: CrosshairConfig) = prefsRepo.setCrosshairConfig(config)
    suspend fun setHapticsEnabled(enabled: Boolean) = prefsRepo.setHapticsEnabled(enabled)
    suspend fun setDailyGoalSessions(goal: Int) = prefsRepo.setDailyGoalSessions(goal)
    suspend fun setReminderSettings(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        streakAlerts: Boolean
    ) = prefsRepo.setReminderSettings(enabled, hour, minute, streakAlerts)

    suspend fun setOverlayActive(active: Boolean) = prefsRepo.setOverlayActive(active)
    suspend fun updateOverlayFields(
        showTimer: Boolean,
        showStats: Boolean,
        showCrosshairCue: Boolean,
        showPracticeCue: Boolean,
        showCenterReticle: Boolean,
        showFps: Boolean
    ) = prefsRepo.updateOverlayFields(
        showTimer,
        showStats,
        showCrosshairCue,
        showPracticeCue,
        showCenterReticle,
        showFps
    )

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
    ) = prefsRepo.updateMonitorHudConfig(
        showFps,
        showBattery,
        showRam,
        showNetwork,
        showTimer,
        showQuickControls,
        showCastTelemetry,
        showCenterReticle,
        startMinimized,
        compactMode,
        opacity,
        accentColorArgb
    )

    suspend fun setOverlayOpacity(opacity: Float) = prefsRepo.setOverlayOpacity(opacity)

    suspend fun setOverlayShowPing(show: Boolean) = prefsRepo.setOverlayShowPing(show)

    suspend fun setOverlayBubbleIcon(iconKey: String) = prefsRepo.setOverlayBubbleIcon(iconKey)

    suspend fun setOverlayAutoEnable(enabled: Boolean) = prefsRepo.setOverlayAutoEnable(enabled)

    suspend fun setAutoScanGamesEnabled(enabled: Boolean) = prefsRepo.setAutoScanGamesEnabled(enabled)

    suspend fun setAutoOverlayForGamesEnabled(enabled: Boolean) = prefsRepo.setAutoOverlayForGamesEnabled(enabled)

    suspend fun updateRecorderSettings(settings: RecorderSettings) = prefsRepo.updateRecorderSettings(settings)

    suspend fun dismissOnboarding() = prefsRepo.dismissOnboarding()
}
