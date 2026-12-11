package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calibration_profiles")
data class CalibrationProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileName: String,
    val dpi: Int,
    val inGameSensitivity: Float,
    val fovDegrees: Int,
    val edpi: Float,
    val overshootBias: Float,
    val recommendedSensDeltaPercent: Float,
    val notes: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
