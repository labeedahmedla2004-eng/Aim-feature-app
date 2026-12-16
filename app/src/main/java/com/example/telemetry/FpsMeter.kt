package com.example.telemetry

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.Display
import android.view.FrameMetrics
import android.view.Window
import kotlin.math.roundToInt

data class LiveFrameTelemetry(
    val displayRefreshHz: Int = 60,
    val measuredFps: Int = 0,
    val avgFrameTimeMs: Float = 0f,
    val worstFrameMs: Float = 0f,
    val droppedFrames: Int = 0,
    val freeRamPercent: Int = 0
)

/**
 * Real-time in-app GPU/UI pipeline telemetry using Android Window.OnFrameMetricsAvailableListener (API 24+).
 */
class WindowFrameMetricsMeter(
    private val window: Window,
    private val onTelemetry: (LiveFrameTelemetry) -> Unit
) {
    private var handlerThread: HandlerThread? = null
    private val mainHandler = Handler(android.os.Looper.getMainLooper())
    private var frameCount = 0
    private var totalDurationNs = 0L
    private var worstFrameNs = 0L
    private var droppedCount = 0
    private var windowStartMs = 0L

    private val refreshHz: Int by lazy {
        val display = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            window.context.display
        } else {
            @Suppress("DEPRECATION")
            window.windowManager.defaultDisplay
        }
        (display?.refreshRate ?: 60f).roundToInt().coerceAtLeast(30)
    }

    private val listener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, dropCountSinceLastInvocation ->
        val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
        val nowMs = System.currentTimeMillis()
        if (windowStartMs == 0L) windowStartMs = nowMs

        frameCount++
        totalDurationNs += totalNs
        if (totalNs > worstFrameNs) worstFrameNs = totalNs
        val budgetNs = (1_000_000_000L / refreshHz)
        if (totalNs > budgetNs) droppedCount++
        droppedCount += dropCountSinceLastInvocation

        val elapsedMs = nowMs - windowStartMs
        if (elapsedMs >= 500L && frameCount > 0) {
            val avgMs = (totalDurationNs.toDouble() / frameCount) / 1_000_000.0
            val worstMs = worstFrameNs / 1_000_000.0
            val renderCapFps = if (avgMs > 0.1) (1000.0 / avgMs).roundToInt() else refreshHz
            val pacedFps = ((frameCount * 1000.0) / elapsedMs).roundToInt().coerceAtMost(refreshHz)
            // Show actual achievable vs paced FPS without inflating above display Hz
            val effectiveFps = minOf(pacedFps, renderCapFps.coerceAtLeast(1))

            val snapshot = LiveFrameTelemetry(
                displayRefreshHz = refreshHz,
                measuredFps = effectiveFps,
                avgFrameTimeMs = avgMs.toFloat(),
                worstFrameMs = worstMs.toFloat(),
                droppedFrames = droppedCount
            )
            mainHandler.post { onTelemetry(snapshot) }
            frameCount = 0
            totalDurationNs = 0L
            worstFrameNs = 0L
            droppedCount = 0
            windowStartMs = nowMs
        }
    }

    fun start() {
        if (handlerThread != null) return
        val thread = HandlerThread("VanguardFrameMetrics").apply { start() }
        handlerThread = thread
        window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
    }

    fun stop() {
        if (handlerThread == null) return
        try {
            window.removeOnFrameMetricsAvailableListener(listener)
        } catch (_: IllegalArgumentException) {
        }
        handlerThread?.quitSafely()
        handlerThread = null
    }
}

/**
 * Real-time Display Refresh Rate, VSYNC frame-pacing jitter, and system RAM meter for the floating HUD.
 */
class FpsMeter(
    private val context: Context? = null,
    private val windowMillis: Long = 600L,
    private val onSample: (LiveFrameTelemetry) -> Unit
) {
    private var running = false
    private var windowStartNanos = 0L
    private var lastFrameNanos = 0L
    private var frameCount = 0
    private var worstDeltaNanos = 0L
    private var droppedFrames = 0
    private var cachedDisplayHz = 60

    private fun readDisplayHz(): Int {
        val dm = context?.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        return (display?.refreshRate ?: 60f).roundToInt().coerceAtLeast(30)
    }

    private fun readFreeRamPercent(): Int {
        val am = context?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.totalMem <= 0L) return 0
        return ((info.availMem * 100L) / info.totalMem).toInt().coerceIn(0, 100)
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return

            val displayHz = cachedDisplayHz
            val expectedFrameNs = 1_000_000_000L / displayHz

            if (windowStartNanos == 0L) {
                cachedDisplayHz = readDisplayHz()
                windowStartNanos = frameTimeNanos
                lastFrameNanos = frameTimeNanos
                frameCount = 0
                worstDeltaNanos = 0L
                droppedFrames = 0
            } else {
                val deltaNs = (frameTimeNanos - lastFrameNanos).coerceAtLeast(1L)
                lastFrameNanos = frameTimeNanos
                frameCount++
                if (deltaNs > worstDeltaNanos) worstDeltaNanos = deltaNs
                if (deltaNs > (expectedFrameNs * 1.45).toLong()) {
                    droppedFrames += ((deltaNs / expectedFrameNs) - 1L).toInt().coerceAtLeast(1)
                }

                val elapsedNanos = frameTimeNanos - windowStartNanos
                if (elapsedNanos >= windowMillis * 1_000_000L && frameCount > 0) {
                    val freshHz = readDisplayHz()
                    cachedDisplayHz = freshHz
                    val elapsedSec = elapsedNanos / 1_000_000_000.0
                    val fps = (frameCount / elapsedSec).roundToInt().coerceIn(1, freshHz)
                    val avgMs = ((elapsedNanos / frameCount.toDouble()) / 1_000_000.0).toFloat()
                    val worstMs = (worstDeltaNanos / 1_000_000.0).toFloat()
                    onSample(
                        LiveFrameTelemetry(
                            displayRefreshHz = freshHz,
                            measuredFps = fps,
                            avgFrameTimeMs = avgMs,
                            worstFrameMs = worstMs,
                            droppedFrames = droppedFrames,
                            freeRamPercent = readFreeRamPercent()
                        )
                    )
                    windowStartNanos = frameTimeNanos
                    frameCount = 0
                    worstDeltaNanos = 0L
                    droppedFrames = 0
                }
            }

            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun start() {
        if (running) return
        running = true
        windowStartNanos = 0L
        lastFrameNanos = 0L
        frameCount = 0
        worstDeltaNanos = 0L
        droppedFrames = 0
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }
}
