package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.CrosshairStyle
import com.example.games.LivePracticeRoutine

@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val packageName: String,
    val title: String,
    val genre: String = "Game",
    val isAutoDetected: Boolean = false,
    val defaultRoutine: String = LivePracticeRoutine.CORNER_PRE_AIM.name,
    val defaultDurationMinutes: Int = 5,
    val crosshairStyle: String = CrosshairStyle.CLASSIC_CROSS.name,
    val crosshairColorArgb: Long = 0xFF00E5FFL,
    val enableHudOnLaunch: Boolean = true,
    val enableCenterReticle: Boolean = true,
    val enableCastOnLaunch: Boolean = false,
    val applyGameBoost: Boolean = false,
    val brightnessLevel: Int = 215,
    val dndOnLaunch: Boolean = true,
    val setupCompleted: Boolean = true,
    val addedAtMillis: Long = System.currentTimeMillis(),
    val lastPlayedAtMillis: Long = 0L
) {
    fun routineEnum(): LivePracticeRoutine =
        LivePracticeRoutine.entries.find { it.name == defaultRoutine } ?: LivePracticeRoutine.CORNER_PRE_AIM

    fun crosshairStyleEnum(): CrosshairStyle =
        CrosshairStyle.entries.find { it.name == crosshairStyle } ?: CrosshairStyle.CLASSIC_CROSS
}
