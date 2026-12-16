package com.example.recorder

import kotlin.math.max

/**
 * Normalizes both video and audio presentation timestamps to a single zero-based
 * monotonic clock so MP4 durations always start at 00:00 (never device uptime since boot)
 * and remain accurately synced across pause/resume.
 */
class RecorderPtsClock {
    private val lock = Any()
    private var baseNs: Long = -1L
    private var pauseStartedNs: Long = -1L
    private var totalPausedNs: Long = 0L
    private var lastVideoPtsUs: Long = -1L
    private var lastAudioPtsUs: Long = -1L
    private var isPaused: Boolean = false

    fun reset() {
        synchronized(lock) {
            baseNs = -1L
            pauseStartedNs = -1L
            totalPausedNs = 0L
            lastVideoPtsUs = -1L
            lastAudioPtsUs = -1L
            isPaused = false
        }
    }

    fun pause(nowNs: Long = System.nanoTime()) {
        synchronized(lock) {
            if (!isPaused) {
                isPaused = true
                pauseStartedNs = nowNs
            }
        }
    }

    fun resume(nowNs: Long = System.nanoTime()) {
        synchronized(lock) {
            if (isPaused) {
                if (pauseStartedNs >= 0L) {
                    totalPausedNs += max(0L, nowNs - pauseStartedNs)
                }
                pauseStartedNs = -1L
                isPaused = false
            }
        }
    }

    /**
     * Returns a zero-based presentation timestamp in nanoseconds suitable for
     * EGLExt.eglPresentationTimeANDROID (and SurfaceTexture frame scheduling).
     */
    fun nextFrameTimestampNs(nowNs: Long = System.nanoTime()): Long {
        synchronized(lock) {
            if (baseNs < 0L) baseNs = nowNs
            val effectivePaused = if (isPaused && pauseStartedNs >= 0L) {
                totalPausedNs + max(0L, nowNs - pauseStartedNs)
            } else {
                totalPausedNs
            }
            return max(0L, nowNs - baseNs - effectivePaused)
        }
    }

    /**
     * Maps an encoder output video PTS (which on some devices may still be relative to
     * boot uptime or a different origin) onto the shared zero-based microsecond timeline.
     */
    fun normalizeVideoPtsUs(rawPtsUs: Long, fallbackNowNs: Long = System.nanoTime()): Long {
        synchronized(lock) {
            if (baseNs < 0L) {
                baseNs = fallbackNowNs
            }
            val rawUsCandidate = if (rawPtsUs in 0L..MAX_PLAUSIBLE_RELATIVE_US) {
                rawPtsUs
            } else {
                max(0L, (fallbackNowNs - baseNs - totalPausedNs) / 1000L)
            }
            val monotonic = if (rawUsCandidate <= lastVideoPtsUs) {
                lastVideoPtsUs + 1L
            } else {
                rawUsCandidate
            }
            lastVideoPtsUs = monotonic
            return monotonic
        }
    }

    /**
     * Returns a strictly monotonic zero-based audio PTS in microseconds.
     */
    fun normalizeAudioPtsUs(rawPtsUs: Long? = null, nowNs: Long = System.nanoTime()): Long {
        synchronized(lock) {
            if (baseNs < 0L) baseNs = nowNs
            val candidate = if (rawPtsUs != null && rawPtsUs in 0L..MAX_PLAUSIBLE_RELATIVE_US) {
                rawPtsUs
            } else {
                max(0L, (nowNs - baseNs - totalPausedNs) / 1000L)
            }
            val monotonic = if (candidate <= lastAudioPtsUs) {
                lastAudioPtsUs + 1L
            } else {
                candidate
            }
            lastAudioPtsUs = monotonic
            return monotonic
        }
    }

    companion object {
        // Any timestamp larger than 24 hours is treated as a device-uptime offset, not relative PTS.
        private const val MAX_PLAUSIBLE_RELATIVE_US = 24L * 60L * 60L * 1_000_000L
    }
}

data class AspectFitScale(
    val scaleX: Float,
    val scaleY: Float
)

/**
 * Computes normalized quad scaling so a rotated live display (portrait or landscape)
 * fits inside a fixed-size H.264 encoder canvas without stretching or cropping.
 */
object RotationFitCalculator {
    fun computeFitScale(
        outputWidth: Int,
        outputHeight: Int,
        sourceWidth: Int,
        sourceHeight: Int
    ): AspectFitScale {
        if (outputWidth <= 0 || outputHeight <= 0 || sourceWidth <= 0 || sourceHeight <= 0) {
            return AspectFitScale(1f, 1f)
        }
        val outAspect = outputWidth.toFloat() / outputHeight.toFloat()
        val srcAspect = sourceWidth.toFloat() / sourceHeight.toFloat()
        return if (srcAspect > outAspect) {
            // Source is wider than output canvas (e.g. landscape screen inside portrait video): letterbox vertically.
            AspectFitScale(scaleX = 1f, scaleY = (outAspect / srcAspect).coerceIn(0.1f, 1f))
        } else {
            // Source is taller than output canvas (e.g. portrait screen inside landscape video): pillarbox horizontally.
            AspectFitScale(scaleX = (srcAspect / outAspect).coerceIn(0.1f, 1f), scaleY = 1f)
        }
    }
}
