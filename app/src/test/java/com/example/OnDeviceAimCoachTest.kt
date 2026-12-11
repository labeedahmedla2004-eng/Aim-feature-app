package com.example

import com.example.ai.AimArchetype
import com.example.ai.OnDeviceAimCoach
import com.example.data.local.DrillSessionEntity
import com.example.data.model.DrillType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceAimCoachTest {

    @Test
    fun emptySessions_returnsOnboardingBaseline() {
        val report = OnDeviceAimCoach.analyzeSessions(emptyList())
        assertFalse(report.hasEnoughData)
        assertEquals(AimArchetype.BASELINE_BUILDER, report.archetype)
        assertEquals(0, report.formScore)
    }

    @Test
    fun highOvershootSessions_recommendsSensitivityCalibration() {
        val sessions = List(5) { idx ->
            DrillSessionEntity(
                id = idx.toLong(),
                drillType = DrillType.REACTION.name,
                difficulty = "OPERATIVE",
                durationSeconds = 30,
                hits = 18,
                misses = 10,
                accuracyPercent = 64f,
                avgReactionMs = 240,
                bestReactionMs = 195,
                targetsPerMinute = 36f,
                trackingSmoothness = 72f,
                overshootRate = 32f,
                snapAssistUsed = false,
                score = 2100,
                aiCoachingNote = ""
            )
        }

        val report = OnDeviceAimCoach.analyzeSessions(sessions)
        assertTrue(report.hasEnoughData)
        assertEquals(DrillType.SENSITIVITY, report.recommendation.recommendedDrill.drillType)
        assertTrue(report.sensitivityAdvice.contains("Lower", ignoreCase = true))
    }

    @Test
    fun highAccuracyControlledSessions_classifiesPrecisionSurgeon() {
        val sessions = List(5) { idx ->
            DrillSessionEntity(
                id = idx.toLong(),
                drillType = DrillType.REACTION.name,
                difficulty = "VANGUARD",
                durationSeconds = 30,
                hits = 28,
                misses = 2,
                accuracyPercent = 93f,
                avgReactionMs = 265,
                bestReactionMs = 210,
                targetsPerMinute = 56f,
                trackingSmoothness = 88f,
                overshootRate = 4f,
                snapAssistUsed = false,
                score = 4500,
                aiCoachingNote = ""
            )
        }

        val report = OnDeviceAimCoach.analyzeSessions(sessions)
        assertTrue(report.hasEnoughData)
        assertTrue(report.formScore >= 75)
        assertEquals(AimArchetype.PRECISION_SURGEON, report.archetype)
    }
}
