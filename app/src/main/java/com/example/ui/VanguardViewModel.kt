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
import com.example.data.local.GameProfileEntity
import com.example.data.local.UserPreferences
import com.example.data.model.CrosshairConfig
import com.example.data.model.CrosshairStyle
import com.example.data.model.DifficultyLevel
import com.example.data.model.DrillConfig
import com.example.data.model.DrillType
import com.example.data.model.SmoothingCurve
import com.example.device.DeviceControlManager
import com.example.notifications.OfflineReminderScheduler
import com.example.overlay.FloatingOverlayService
import com.example.recorder.RecorderSettings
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
    val gameProfiles: List<GameProfileEntity> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val coachReport: AimCoachReport = OnDeviceAimCoach.analyzeSessions(emptyList()),
    val draftDrillConfig: DrillConfig = DrillConfig(),
    val selectedWeaponIndex: Int = 0,
    val activeDrillConfig: DrillConfig? = null,
    val prefsLoaded: Boolean = false
)

class VanguardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as VanguardAimApp).repository
    private val draftConfigFlow = MutableStateFlow(DrillConfig())
    private val selectedWeaponFlow = MutableStateFlow(0)
    private val activeDrillFlow = MutableStateFlow<DrillConfig?>(null)

    private data class DraftAndGamesState(
        val draftConfig: DrillConfig,
        val weaponIdx: Int,
        val activeDrill: DrillConfig?,
        val games: List<GameProfileEntity>
    )

    private val localDraftAndGamesFlow = combine(
        draftConfigFlow,
        selectedWeaponFlow,
        activeDrillFlow,
        repository.gameProfiles
    ) { draft, weaponIdx, active, games ->
        DraftAndGamesState(draft, weaponIdx, active, games)
    }

    val uiState: StateFlow<VanguardUiState> = combine(
        repository.allSessions,
        repository.calibrationProfiles,
        repository.crosshairPresets,
        repository.preferences,
        localDraftAndGamesFlow
    ) { sessions, profiles, presets, prefs, draftGames ->
        val syncedDraft = draftGames.draftConfig.copy(
            snapAssistEnabled = prefs.snapAssistOptIn && draftGames.draftConfig.snapAssistEnabled,
            snapAssistStrength = prefs.snapAssistStrength,
            deadzoneRadius = prefs.deadzoneRadius,
            smoothingCurve = prefs.smoothingCurve,
            smoothingStrength = prefs.smoothingStrength,
            smoothingCurveExponent = prefs.smoothingCurveExponent
        )
        VanguardUiState(
            sessions = sessions,
            calibrationProfiles = profiles,
            crosshairPresets = presets,
            gameProfiles = draftGames.games,
            preferences = prefs,
            coachReport = OnDeviceAimCoach.analyzeSessions(sessions),
            draftDrillConfig = syncedDraft,
            selectedWeaponIndex = draftGames.weaponIdx,
            activeDrillConfig = draftGames.activeDrill,
            prefsLoaded = true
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
            draftConfigFlow.update { it.copy(snapAssistStrength = strength.coerceIn(0.05f, 1.0f)) }
        }
    }

    fun setDeadzoneRadius(radius: Float) {
        viewModelScope.launch {
            repository.setDeadzoneRadius(radius)
            draftConfigFlow.update { it.copy(deadzoneRadius = radius.coerceIn(0.0f, 0.35f)) }
        }
    }

    fun setSmoothingCurve(curve: SmoothingCurve) {
        viewModelScope.launch {
            repository.setSmoothingCurve(curve)
            draftConfigFlow.update {
                it.copy(
                    smoothingCurve = curve,
                    smoothingCurveExponent = if (curve != SmoothingCurve.CUSTOM) curve.defaultExponent else it.smoothingCurveExponent
                )
            }
        }
    }

    fun setSmoothingStrength(strength: Float) {
        viewModelScope.launch {
            repository.setSmoothingStrength(strength)
            draftConfigFlow.update { it.copy(smoothingStrength = strength.coerceIn(0.0f, 0.90f)) }
        }
    }

    fun setSmoothingCurveExponent(exponent: Float) {
        viewModelScope.launch {
            repository.setSmoothingCurveExponent(exponent)
            draftConfigFlow.update {
                it.copy(
                    smoothingCurve = SmoothingCurve.CUSTOM,
                    smoothingCurveExponent = exponent.coerceIn(0.50f, 2.50f)
                )
            }
        }
    }

    fun resetAimTuningDefaults() {
        viewModelScope.launch {
            repository.resetAimTuningDefaults()
            draftConfigFlow.update {
                it.copy(
                    snapAssistEnabled = false,
                    snapAssistStrength = 0.45f,
                    deadzoneRadius = 0.08f,
                    smoothingCurve = SmoothingCurve.LINEAR,
                    smoothingStrength = 0.35f,
                    smoothingCurveExponent = 1.0f
                )
            }
        }
    }

    fun launchConfiguredDrill() {
        val current = uiState.value
        activeDrillFlow.value = current.draftDrillConfig.copy(
            snapAssistEnabled = current.preferences.snapAssistOptIn && current.draftDrillConfig.snapAssistEnabled,
            snapAssistStrength = current.preferences.snapAssistStrength,
            deadzoneRadius = current.preferences.deadzoneRadius,
            smoothingCurve = current.preferences.smoothingCurve,
            smoothingStrength = current.preferences.smoothingStrength,
            smoothingCurveExponent = current.preferences.smoothingCurveExponent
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

    fun updateMonitorHudConfig(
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
        viewModelScope.launch {
            repository.updateMonitorHudConfig(
                showFps = showFps,
                showBattery = showBattery,
                showRam = showRam,
                showNetwork = showNetwork,
                showTimer = showTimer,
                showQuickControls = showQuickControls,
                showCastTelemetry = showCastTelemetry,
                showCenterReticle = showCenterReticle,
                startMinimized = startMinimized,
                compactMode = compactMode,
                opacity = opacity,
                accentColorArgb = accentColorArgb
            )
            if (uiState.value.preferences.overlayActive) {
                com.example.overlay.FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    private var monitorAutoHudAttempted = false

    fun setOverlayActiveFlag(active: Boolean) {
        viewModelScope.launch {
            repository.setOverlayActive(active)
        }
    }

    fun setOverlayAutoEnable(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOverlayAutoEnable(enabled)
        }
    }

    fun tryAutoEnableHudOnMonitor(canDrawOverlays: Boolean, autoEnabledPref: Boolean, overlayActive: Boolean): Boolean {
        // HUD opens on tracked game launch or explicit manual toggle — never automatically inside the app.
        monitorAutoHudAttempted = true
        return false
    }

    fun setOverlayCenterReticle(enabled: Boolean) {
        val prefs = uiState.value.preferences
        updateMonitorHudConfig(
            showFps = prefs.overlayShowFps,
            showBattery = prefs.overlayShowBattery,
            showRam = prefs.overlayShowRam,
            showNetwork = prefs.overlayShowNetwork,
            showTimer = prefs.overlayShowTimer,
            showQuickControls = prefs.overlayShowQuickControls,
            showCastTelemetry = prefs.overlayShowCastTelemetry,
            showCenterReticle = enabled,
            startMinimized = prefs.overlayStartMinimized,
            compactMode = prefs.overlayCompactMode,
            opacity = prefs.overlayOpacity,
            accentColorArgb = prefs.overlayAccentColorArgb
        )
    }

    fun saveGameProfile(profile: GameProfileEntity) {
        viewModelScope.launch {
            repository.upsertGameProfile(profile)
        }
    }

    fun addGameProfiles(profiles: List<GameProfileEntity>) {
        if (profiles.isEmpty()) return
        viewModelScope.launch {
            repository.upsertGameProfiles(profiles)
        }
    }

    fun removeGameProfile(packageName: String) {
        viewModelScope.launch {
            repository.deleteGameProfile(packageName)
        }
    }

    fun applyGameLaunchSetup(profile: GameProfileEntity) {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            val updatedCrosshair = prefs.crosshairConfig.copy(
                style = profile.crosshairStyleEnum(),
                colorArgb = profile.crosshairColorArgb
            )
            repository.setCrosshairConfig(updatedCrosshair)
            repository.updateMonitorHudConfig(
                showFps = prefs.overlayShowFps,
                showBattery = prefs.overlayShowBattery,
                showRam = prefs.overlayShowRam,
                showNetwork = prefs.overlayShowNetwork,
                showTimer = prefs.overlayShowTimer,
                showQuickControls = prefs.overlayShowQuickControls,
                showCastTelemetry = prefs.overlayShowCastTelemetry,
                showCenterReticle = profile.enableCenterReticle,
                startMinimized = prefs.overlayStartMinimized,
                compactMode = prefs.overlayCompactMode,
                opacity = prefs.overlayOpacity,
                accentColorArgb = prefs.overlayAccentColorArgb
            )
            repository.markGamePlayed(profile.packageName)
            FloatingOverlayService.refreshIfRunning(getApplication())
        }
    }

    fun applySetupToAllGames(template: GameProfileEntity) {
        viewModelScope.launch {
            val updated = uiState.value.gameProfiles.map { existing ->
                existing.copy(
                    defaultRoutine = template.defaultRoutine,
                    defaultDurationMinutes = template.defaultDurationMinutes,
                    crosshairStyle = template.crosshairStyle,
                    crosshairColorArgb = template.crosshairColorArgb,
                    enableHudOnLaunch = template.enableHudOnLaunch,
                    enableCenterReticle = template.enableCenterReticle,
                    enableCastOnLaunch = false,
                    applyGameBoost = template.applyGameBoost,
                    brightnessLevel = template.brightnessLevel,
                    dndOnLaunch = template.dndOnLaunch,
                    setupCompleted = true
                )
            }
            if (updated.isNotEmpty()) {
                repository.upsertGameProfiles(updated)
            }
        }
    }

    fun setAutoScanGamesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoScanGamesEnabled(enabled)
        }
    }

    fun setAutoOverlayForGamesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoOverlayForGamesEnabled(enabled)
            val app = getApplication<Application>()
            if (enabled && DeviceControlManager.hasUsageStatsPermission(app)) {
                com.example.games.GameLaunchWatcherService.start(app)
            } else if (!enabled) {
                com.example.games.GameLaunchWatcherService.stop(app)
            }
        }
    }

    fun updateHudOpacity(opacity: Float) {
        viewModelScope.launch {
            repository.setOverlayOpacity(opacity)
            if (uiState.value.preferences.overlayActive) {
                FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun setOverlayShowPing(show: Boolean) {
        viewModelScope.launch {
            repository.setOverlayShowPing(show)
            if (uiState.value.preferences.overlayActive) {
                FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun setOverlayBubbleIcon(iconKey: String) {
        viewModelScope.launch {
            repository.setOverlayBubbleIcon(iconKey)
            if (uiState.value.preferences.overlayActive) {
                FloatingOverlayService.refreshIfRunning(getApplication())
            }
        }
    }

    fun updateRecorderSettings(settings: RecorderSettings) {
        viewModelScope.launch {
            repository.updateRecorderSettings(settings)
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
        }
    }
}
