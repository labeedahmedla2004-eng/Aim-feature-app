package com.example.telemetry

import android.os.Handler
import android.os.Looper
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class PingQuality {
    EXCELLENT,
    MODERATE,
    HIGH,
    OFFLINE
}

data class PingSnapshot(
    val latencyMs: Int? = null,
    val quality: PingQuality = PingQuality.OFFLINE
) {
    val label: String
        get() = if (latencyMs != null && latencyMs >= 0) "$latencyMs ms" else "Offline"

    companion object {
        fun classify(latencyMs: Int?): PingQuality {
            return when {
                latencyMs == null || latencyMs < 0 -> PingQuality.OFFLINE
                latencyMs < 60 -> PingQuality.EXCELLENT
                latencyMs <= 120 -> PingQuality.MODERATE
                else -> PingQuality.HIGH
            }
        }
    }
}

/**
 * Lightweight, zero-payload TCP handshake RTT probe (1.1.1.1:53 with fallback 8.8.8.8:53).
 * Works across Wi-Fi and cellular networks where raw ICMP ping is restricted on Android.
 */
class PingMonitor(
    private val probeIntervalMs: Long = DEFAULT_PROBE_INTERVAL_MS,
    private val onPing: (PingSnapshot) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private var executor: ScheduledExecutorService? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        val exec = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "VanguardPulsePingProbe").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
        executor = exec
        exec.scheduleWithFixedDelay({
            if (!running.get()) return@scheduleWithFixedDelay
            val ms = measureRttMs()
            val snapshot = PingSnapshot(
                latencyMs = ms,
                quality = PingSnapshot.classify(ms)
            )
            if (running.get()) {
                mainHandler.post {
                    if (running.get()) {
                        onPing(snapshot)
                    }
                }
            }
        }, 0L, probeIntervalMs.coerceAtLeast(1500L), TimeUnit.MILLISECONDS)
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        executor?.shutdownNow()
        executor = null
    }

    private fun measureRttMs(): Int? {
        for ((host, port) in PROBE_TARGETS) {
            val startNs = System.nanoTime()
            val ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                }
                true
            }.getOrDefault(false)
            if (ok) {
                val rttMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
                return rttMs.coerceIn(1, 9999)
            }
        }
        return null
    }

    companion object {
        const val DEFAULT_PROBE_INTERVAL_MS = 2000L
        const val LOW_END_PROBE_INTERVAL_MS = 4000L
        private const val CONNECT_TIMEOUT_MS = 1400
        private val PROBE_TARGETS = listOf(
            "1.1.1.1" to 53,
            "8.8.8.8" to 53
        )
    }
}
