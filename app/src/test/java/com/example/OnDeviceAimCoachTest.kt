package com.example

import com.example.ai.AimArchetype
import com.example.ai.OnDeviceAimCoach
import com.example.data.local.DrillSessionEntity
import com.example.data.model.DrillType
import com.example.recorder.RecorderOrientation
import com.example.recorder.RecorderResolutionCalculator
import com.example.recorder.RecorderResolutionTemplate
import com.example.recorder.RecorderSettings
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

    @Test
    fun recorderResolution_scalesTemplatesAndAlignsTo16() {
        val native = RecorderResolutionCalculator.resolveDimensions(
            deviceWidth = 1080,
            deviceHeight = 2400,
            settings = RecorderSettings(template = RecorderResolutionTemplate.DEVICE_NATIVE)
        )
        assertEquals(1088 to 2400, native)

        val hdLandscape = RecorderResolutionCalculator.resolveDimensions(
            deviceWidth = 1080,
            deviceHeight = 2400,
            settings = RecorderSettings(
                template = RecorderResolutionTemplate.HD_720P,
                orientation = RecorderOrientation.LANDSCAPE
            )
        )
        assertEquals(1600 to 720, hdLandscape)
        assertEquals(0, hdLandscape.first % 16)
        assertEquals(0, hdLandscape.second % 16)

        val customPortrait = RecorderResolutionCalculator.resolveDimensions(
            deviceWidth = 1080,
            deviceHeight = 2400,
            settings = RecorderSettings(
                template = RecorderResolutionTemplate.CUSTOM,
                orientation = RecorderOrientation.PORTRAIT,
                customWidth = 1445,
                customHeight = 903
            )
        )
        assertEquals(896 to 1440, customPortrait)
        assertEquals(0, customPortrait.first % 16)
        assertEquals(0, customPortrait.second % 16)
    }

    @Test
    fun fullDeviceInfo_formatsBytesAndSummary() {
        assertEquals("0 MB", com.example.device.FullDeviceInfoCollector.formatBytes(0L))
        assertEquals("512 MB", com.example.device.FullDeviceInfoCollector.formatBytes(512L * 1024L * 1024L))
        assertEquals("8.00 GB", com.example.device.FullDeviceInfoCollector.formatBytes(8L * 1024L * 1024L * 1024L))
    }
}
