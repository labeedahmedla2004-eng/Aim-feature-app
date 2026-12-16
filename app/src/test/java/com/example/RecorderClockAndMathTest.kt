package com.example

import com.example.recorder.RecorderPtsClock
import com.example.recorder.RotationFitCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderClockAndMathTest {

    @Test
    fun `clock starts at zero and stays monotonic`() {
        val clock = RecorderPtsClock()
        val t0 = 1_000_000_000L
        assertEquals(0L, clock.nextFrameTimestampNs(t0))
        assertEquals(16_666_666L, clock.nextFrameTimestampNs(t0 + 16_666_666L))

        val v1 = clock.normalizeVideoPtsUs(0L, t0)
        val v2 = clock.normalizeVideoPtsUs(0L, t0)
        assertEquals(0L, v1)
        assertTrue(v2 > v1)
    }

    @Test
    fun `clock discards boot-uptime video timestamp offsets`() {
        val clock = RecorderPtsClock()
        val t0 = 5_000_000_000L
        clock.nextFrameTimestampNs(t0)

        // Simulate 48 hours of device uptime leaked from Surface/MediaCodec
        val fortyEightHoursUs = 48L * 60L * 60L * 1_000_000L
        val normalized = clock.normalizeVideoPtsUs(fortyEightHoursUs, t0 + 33_000_000L)
        assertEquals(33_000L, normalized)
    }

    @Test
    fun `clock subtracts paused duration across video and audio`() {
        val clock = RecorderPtsClock()
        val t0 = 10_000_000_000L
        assertEquals(0L, clock.nextFrameTimestampNs(t0))
        clock.pause(t0 + 1_000_000_000L)
        clock.resume(t0 + 6_000_000_000L) // paused 5s

        val afterResumeNs = clock.nextFrameTimestampNs(t0 + 7_000_000_000L)
        assertEquals(2_000_000_000L, afterResumeNs)

        val audioUs = clock.normalizeAudioPtsUs(nowNs = t0 + 7_000_000_000L)
        assertEquals(2_000_000L, audioUs)
    }

    @Test
    fun `rotation fit preserves aspect ratio for portrait and landscape`() {
        // Same orientation fills frame exactly
        val same = RotationFitCalculator.computeFitScale(1080, 1920, 1080, 1920)
        assertEquals(1f, same.scaleX, 0.001f)
        assertEquals(1f, same.scaleY, 0.001f)

        // Landscape screen rotated inside portrait video letterboxes vertically
        val landscapeInPortrait = RotationFitCalculator.computeFitScale(1080, 1920, 1920, 1080)
        assertEquals(1f, landscapeInPortrait.scaleX, 0.001f)
        assertTrue(landscapeInPortrait.scaleY < 0.4f)

        // Portrait screen rotated inside landscape video pillarboxes horizontally
        val portraitInLandscape = RotationFitCalculator.computeFitScale(1920, 1080, 1080, 1920)
        assertTrue(portraitInLandscape.scaleX < 0.4f)
        assertEquals(1f, portraitInLandscape.scaleY, 0.001f)
    }
}
