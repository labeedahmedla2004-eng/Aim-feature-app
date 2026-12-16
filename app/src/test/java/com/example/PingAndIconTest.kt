package com.example

import com.example.overlay.OverlayBubbleIcon
import com.example.telemetry.PingQuality
import com.example.telemetry.PingSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class PingAndIconTest {

    @Test
    fun `ping quality classifies latency thresholds correctly`() {
        assertEquals(PingQuality.OFFLINE, PingSnapshot.classify(null))
        assertEquals(PingQuality.OFFLINE, PingSnapshot.classify(-1))
        assertEquals(PingQuality.EXCELLENT, PingSnapshot.classify(28))
        assertEquals(PingQuality.EXCELLENT, PingSnapshot.classify(59))
        assertEquals(PingQuality.MODERATE, PingSnapshot.classify(60))
        assertEquals(PingQuality.MODERATE, PingSnapshot.classify(120))
        assertEquals(PingQuality.HIGH, PingSnapshot.classify(121))
    }

    @Test
    fun `ping snapshot label formats online and offline states`() {
        assertEquals("42 ms", PingSnapshot(42, PingQuality.EXCELLENT).label)
        assertEquals("Offline", PingSnapshot(null, PingQuality.OFFLINE).label)
    }

    @Test
    fun `bubble icon lookup resolves keys and defaults to pulse`() {
        assertEquals(OverlayBubbleIcon.EAGLE_SKULL, OverlayBubbleIcon.fromKey("eagle_skull"))
        assertEquals(OverlayBubbleIcon.PULSE, OverlayBubbleIcon.fromKey("pulse"))
        assertEquals(OverlayBubbleIcon.RETICLE, OverlayBubbleIcon.fromKey("RETICLE"))
        assertEquals(OverlayBubbleIcon.PULSE, OverlayBubbleIcon.fromKey("unknown_key"))
        assertEquals(OverlayBubbleIcon.PULSE, OverlayBubbleIcon.fromKey(null))
    }
}
