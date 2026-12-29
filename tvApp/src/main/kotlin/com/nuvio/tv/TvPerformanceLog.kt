package com.nuvio.tv

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.profileinstaller.ProfileVerifier
import co.touchlab.kermit.Logger

/**
 * Smoothness figures for the in-app log: every few seconds with slow frames, how many there were and
 * which phase took the time in the worst one. Also reports whether Android has compiled the app yet
 * (right after an install or an update the code runs much slower until it does).
 */
internal object TvPerformanceLog {
    private val log = Logger.withTag("TvFrames")
    private const val REPORT_INTERVAL_MS = 5_000L
    /** Two frames at 60 Hz: visible as a stutter. */
    private const val SLOW_FRAME_MS = 34L
    private const val COMPILATION_CHECK_DELAY_MS = 15_000L

    private var thread: HandlerThread? = null
    private var listener: Window.OnFrameMetricsAvailableListener? = null

    // Touched only by the metrics thread.
    private var windowStartMs = 0L
    private var frames = 0
    private var slowFrames = 0
    private var worstMs = 0L
    private var worstPhases = ""

    fun start(activity: Activity) {
        if (listener != null) return
        val worker = HandlerThread("TvFrames").apply { start() }
        val handler = Handler(worker.looper)
        val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ -> onFrame(metrics) }
        activity.window.addOnFrameMetricsAvailableListener(frameListener, handler)
        val appContext = activity.applicationContext
        handler.postDelayed({ reportCompilation(appContext) }, COMPILATION_CHECK_DELAY_MS)
        thread = worker
        listener = frameListener
    }

    fun stop(activity: Activity) {
        listener?.let { runCatching { activity.window.removeOnFrameMetricsAvailableListener(it) } }
        listener = null
        thread?.quitSafely()
        thread = null
    }

    private fun onFrame(metrics: FrameMetrics) {
        val now = SystemClock.uptimeMillis()
        if (windowStartMs == 0L) windowStartMs = now
        frames++
        val totalMs = metrics.ms(FrameMetrics.TOTAL_DURATION)
        if (totalMs >= SLOW_FRAME_MS) slowFrames++
        if (totalMs > worstMs) {
            worstMs = totalMs
            worstPhases = "wait=${metrics.ms(FrameMetrics.UNKNOWN_DELAY_DURATION)} " +
                "input=${metrics.ms(FrameMetrics.INPUT_HANDLING_DURATION)} " +
                "compose=${metrics.ms(FrameMetrics.ANIMATION_DURATION)} " +
                "layout=${metrics.ms(FrameMetrics.LAYOUT_MEASURE_DURATION)} " +
                "draw=${metrics.ms(FrameMetrics.DRAW_DURATION)} " +
                "sync=${metrics.ms(FrameMetrics.SYNC_DURATION)} " +
                "gpu=${metrics.ms(FrameMetrics.COMMAND_ISSUE_DURATION) + metrics.ms(FrameMetrics.SWAP_BUFFERS_DURATION)}"
        }
        if (now - windowStartMs < REPORT_INTERVAL_MS) return
        if (slowFrames > 0) {
            log.i { "Slow frames: $slowFrames/$frames in ${now - windowStartMs} ms, worst $worstMs ms ($worstPhases)" }
        }
        windowStartMs = now
        frames = 0
        slowFrames = 0
        worstMs = 0L
        worstPhases = ""
    }

    private fun reportCompilation(context: Context) {
        runCatching {
            val profileInApk = runCatching { context.assets.open("dexopt/baseline.prof").use { it.read() >= 0 } }
                .getOrDefault(false)
            val status = ProfileVerifier.writeProfileVerification(context)
            log.i {
                // Android 11 does not let an app read its own status.
                val state = if (Build.VERSION.SDK_INT == Build.VERSION_CODES.R) {
                    "unknown"
                } else {
                    "compiled=${status.isCompiledWithProfile} queued=${status.hasProfileEnqueuedForCompilation()}"
                }
                "Compilation: $state profileInApk=$profileInApk device=${Build.MODEL} api=${Build.VERSION.SDK_INT}"
            }
        }.onFailure { log.w { "Compilation status not available: ${it.message}" } }
    }

    private fun FrameMetrics.ms(id: Int): Long = getMetric(id).coerceAtLeast(0L) / 1_000_000L
}
