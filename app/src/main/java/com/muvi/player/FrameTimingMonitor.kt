package com.muvi.player

import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import java.util.Locale

/**
 * Debug-only frame timing sampler.
 *
 * It reads Android's own FrameMetrics and logs slow frames. On a 120 Hz panel the budget is
 * 8.33 ms per frame, so any frame above that is a dropped frame. Use it with:
 *
 *     adb logcat -s MuviFrames
 *
 * The listener writes on its own thread, so it does not block the UI thread.
 */
internal class FrameTimingMonitor(
    private val window: Window,
    refreshRateHz: Float,
) : Window.OnFrameMetricsAvailableListener {
    private val thread = HandlerThread("muvi-frame-metrics").apply { start() }
    private val handler = Handler(thread.looper)
    private val budgetMs = 1000.0 / refreshRateHz.coerceAtLeast(30f)
    private var frames = 0
    private var slowFrames = 0
    private var totalMs = 0.0
    private var worstMs = 0.0

    fun start() {
        window.addOnFrameMetricsAvailableListener(this, handler)
        Log.d(TAG, String.format(Locale.US, "Frame timing on. %.2f ms budget (%.0f Hz).", budgetMs, 1000.0 / budgetMs))
    }

    fun stop() {
        runCatching { window.removeOnFrameMetricsAvailableListener(this) }
        thread.quitSafely()
        if (frames > 0) Log.d(TAG, summary())
    }

    override fun onFrameMetricsAvailable(
        window: Window,
        frameMetrics: FrameMetrics,
        dropCountSinceLastInvocation: Int,
    ) {
        val ms = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000.0
        frames++
        totalMs += ms
        worstMs = maxOf(worstMs, ms)
        if (ms > budgetMs + 1.0) slowFrames++
        if (frames % REPORT_EVERY == 0) Log.d(TAG, summary())
    }

    private fun summary(): String = String.format(
        Locale.US,
        "frames=%d slow=%d avg=%.2fms worst=%.2fms",
        frames,
        slowFrames,
        if (frames == 0) 0.0 else totalMs / frames,
        worstMs,
    )

    private companion object {
        const val TAG = "MuviFrames"
        const val REPORT_EVERY = 300
    }
}
