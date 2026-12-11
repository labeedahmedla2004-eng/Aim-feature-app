package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "drill_sessions")
data class DrillSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val drillType: String,
    val difficulty: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val durationSeconds: Int,
    val hits: Int,
    val misses: Int,
    val accuracyPercent: Float,
    val avgReactionMs: Int,
    val bestReactionMs: Int,
    val targetsPerMinute: Float,
    val trackingSmoothness: Float,
    val overshootRate: Float,
    val snapAssistUsed: Boolean,
    val score: Int,
    val aiCoachingNote: String
)
