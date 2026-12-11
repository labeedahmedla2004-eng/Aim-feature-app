package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.VanguardAimApp
import com.example.ai.AimCoachReport
import com.example.ai.OnDeviceAimCoach
import com.example.data.local.CalibrationProfileEntity
import com.example.data.local.CrosshairPresetEntity
import com.example.data.local.DrillSessionEntity
import com.example.data.local.UserPreferences
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.data.model.DifficultyLevel
import com.example.data.model.DrillConfig
import com.example.data.model.DrillType
import com.example.notifications.OfflineReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VanguardUiState(
    val sessions: List<DrillSessionEntity> = emptyList(),
    val calibrationProfiles: List<CalibrationProfileEntity> = emptyList(),
    val crosshairPresets: List<CrosshairPresetEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val coachReport: AimCoachReport = OnDeviceAimCoach.analyzeSessions(emptyList()),
    val draftDrillConfig: DrillConfig = DrillConfig(),
    val selectedWeaponIndex: Int = 0,
    val activeDrillConfig: DrillConfig? = null
)

class VanguardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as VanguardAimApp).repository
    private val draftConfigFlow = MutableStateFlow(DrillConfig())
    private val selectedWeaponFlow = MutableStateFlow(0)
    private val activeDrillFlow = MutableStateFlow<DrillConfig?>(null)

    private data class DraftState(
        val draftConfig: DrillConfig,
        val weaponIdx: Int,
        val activeDrill: DrillConfig?
    )

    private val localDraftFlow = combine(
        draftConfigFlow,
        selectedWeaponFlow,
        activeDrillFlow
    ) { draft, weaponIdx, active ->
        DraftState(draft, weaponIdx, active)
    }

    val uiState: StateFlow<VanguardUiState> = combine(
        repository.allSessions,
        repository.calibrationProfiles,
        repository.crosshairPresets,
        repository.preferences,
        localDraftFlow
    ) { sessions, profiles, presets, prefs, draftState ->
        val syncedDraft = draftState.draftConfig.copy(
            snapAssistEnabled = prefs.snapAssistOptIn && draftState.draftConfig.snapAssistEnabled,
            snapAssistStrength = prefs.snapAssistStrength
        )
        VanguardUiState(
            sessions = sessions,
            calibrationProfiles = profiles,
            crosshairPresets = presets,
            preferences = prefs,
            coachReport = OnDeviceAimCoach.analyzeSessions(sessions),
            draftDrillConfig = syncedDraft,
            selectedWeaponIndex = draftState.weaponIdx,
            activeDrillConfig = draftState.activeDrill
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = VanguardUiState()
    )

    fun selectDrillType(type: DrillType) {
        draftConfigFlow.update {
            it.copy(
                drillType = type,
                durationSeconds = type.defaultDurationSec
            )
        }
    }

    fun selectDifficulty(difficulty: DifficultyLevel) {
        draftConfigFlow.update { it.copy(difficulty = difficulty) }
    }

    fun setDurationSeconds(seconds: Int) {
        draftConfigFlow.update { it.copy(durationSeconds = seconds) }
    }

    fun setTargetSizeScale(scale: Float) {
        draftConfigFlow.update { it.copy(targetSizeScale = scale.coerceIn(0.7f, 1.35f)) }
    }

    fun setMovementSpeedScale(scale: Float) {
        draftConfigFlow.update { it.copy(movementSpeedScale = scale.coerceIn(0.7f, 1.4f)) }
    }

    fun setSelectedWeaponIndex(index: Int) {
        selectedWeaponFlow.value = index
    }

    fun toggleDraftSnapAssist(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSnapAssistOptIn(enabled)
            draftConfigFlow.update { it.copy(snapAssistEnabled = enabled) }
        }
    }

    fun setSnapAssistStrength(strength: Float) {
        viewModelScope.launch {
            repository.setSnapAssistStrength(strength)
            draftConfigFlow.update { it.copy(snapAssistStrength = strength) }
        }
    }

    fun launchConfiguredDrill() {
        val current = uiState.value
        activeDrillFlow.value = current.draftDrillConfig.copy(
            snapAssistEnabled = current.preferences.snapAssistOptIn && current.draftDrillConfig.snapAssistEnabled,
            snapAssistStrength = current.preferences.snapAssistStrength
        )
    }

    fun launchRecommendedDrill(config: DrillConfig) {
        draftConfigFlow.value = config
        activeDrillFlow.value = config
    }

    fun exitActiveDrill() {
        activeDrillFlow.value = null
    }

    fun saveCompletedSession(session: DrillSessionEntity) {
        viewModelScope.launch {
            repository.saveDrillSession(session)
        }
    }

    fun deleteSession(id: Long) {
        viewModelScope.launch {
            repository.deleteSession(id)
        }
    }

    fun saveCalibrationProfile(profile: CalibrationProfileEntity) {
        viewModelScope.launch {
            repository.saveCalibrationProfile(profile)
        }
    }

    fun deleteCalibrationProfile(id: Long) {
        viewModelScope.launch {
            repository.deleteCalibrationProfile(id)
        }
    }

    fun setCrosshairStyle(style: CrosshairStyle) {
        viewModelScope.launch {
            repository.setCrosshairStyle(style)
            if (uiState.value.preferences.overlayActive) {
                com.example.overlay.FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun setCrosshairColorIndex(index: Int) {
        viewModelScope.launch {
            repository.setCrosshairColorIndex(index)
            if (uiState.value.preferences.overlayActive) {
                com.example.overlay.FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun applyCrosshairConfig(config: CrosshairConfig) {
        viewModelScope.launch {
            repository.setCrosshairConfig(config)
            if (uiState.value.preferences.overlayActive) {
                com.example.overlay.FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun saveCrosshairPreset(name: String, config: CrosshairConfig) {
        viewModelScope.launch {
            repository.saveCrosshairPreset(CrosshairPresetEntity.fromConfig(name.ifBlank { "Custom Reticle" }, config))
            repository.setCrosshairConfig(config)
            if (uiState.value.preferences.overlayActive) {
                com.example.overlay.FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun deleteCrosshairPreset(id: Long) {
        viewModelScope.launch { repository.deleteCrosshairPreset(id) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    fun setDailyGoal(goal: Int) {
        viewModelScope.launch { repository.setDailyGoalSessions(goal) }
    }

    fun updateReminders(enabled: Boolean, hour: Int, minute: Int, streakAlerts: Boolean) {
        viewModelScope.launch {
            repository.setReminderSettings(enabled, hour, minute, streakAlerts)
            OfflineReminderScheduler.scheduleReminders(
                context = getApplication(),
                dailyEnabled = enabled,
                hour = hour,
                minute = minute,
                streakAlertsEnabled = streakAlerts
            )
        }
    }

    fun updateOverlayFields(
        showTimer: Boolean,
        showStats: Boolean,
        showCrosshairCue: Boolean,
        showPracticeCue: Boolean,
        showCenterReticle: Boolean,
        showFps: Boolean
    ) {
        viewModelScope.launch {
            repository.updateOverlayFields(
                showTimer,
                showStats,
                showCrosshairCue,
                showPracticeCue,
                showCenterReticle,
                showFps
            )
            if (uiState.value.preferences.overlayActive) {
                com.example.overlay.FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun setOverlayActiveFlag(active: Boolean) {
        viewModelScope.launch {
            repository.setOverlayActive(active)
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
        }
    }
}
