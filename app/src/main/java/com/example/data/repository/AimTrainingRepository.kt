package com.example.data.repository

import com.example.data.local.CalibrationProfileEntity
import com.example.data.local.CrosshairPresetEntity
import com.example.data.local.DrillSessionEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.VanguardDao
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import kotlinx.coroutines.flow.Flow

class AimTrainingRepository(
    private val dao: VanguardDao,
    private val prefsRepo: UserPreferencesRepository
) {
    val allSessions: Flow<List<DrillSessionEntity>> = dao.observeAllSessions()
    val recentSessions: Flow<List<DrillSessionEntity>> = dao.observeRecentSessions(30)
    val calibrationProfiles: Flow<List<CalibrationProfileEntity>> = dao.observeCalibrationProfiles()
    val crosshairPresets: Flow<List<CrosshairPresetEntity>> = dao.observeCrosshairPresets()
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

    suspend fun setSnapAssistOptIn(enabled: Boolean) = prefsRepo.setSnapAssistOptIn(enabled)
    suspend fun setSnapAssistStrength(strength: Float) = prefsRepo.setSnapAssistStrength(strength)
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

    suspend fun dismissOnboarding() = prefsRepo.dismissOnboarding()
}
