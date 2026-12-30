package com.nuvio.app.features.player

import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import kotlin.math.abs

private const val EarlyEndMinRemainingMs = 60_000L
private const val EarlyEndMaxFraction = 0.95
private const val EndJumpMs = 500L

/**
 * Tells the real end of a playback from the one an engine reports when the stream dies: an expired
 * link or a server that stops answering ends the file mid-way, and mpv even jumps to the end of it.
 * What counts is the position that was really played, or the target of the last seek.
 */
internal class PlaybackEndGuard {
    private var playedMs = 0L
    private var seekTargetMs: Long? = null

    private val keptMs: Long
        get() = seekTargetMs?.let { minOf(it, playedMs) } ?: playedMs

    fun onLoad(startMs: Long) {
        playedMs = startMs.coerceAtLeast(0L)
        seekTargetMs = null
    }

    fun onSeek(targetMs: Long) {
        seekTargetMs = targetMs.coerceAtLeast(0L)
    }

    /** [snapshot], or the same one stopped at the last played position when its end came too early. */
    fun resolve(snapshot: PlayerPlaybackSnapshot): PlayerPlaybackSnapshot {
        val durationMs = snapshot.durationMs
        val stopsShort = durationMs > 0L && !isShortPlaceholderDuration(durationMs) &&
            isFarFromEnd(seekTargetMs ?: playedMs, durationMs)
        if (snapshot.isEnded) {
            if (!stopsShort) return snapshot
            return snapshot.copy(
                isLoading = false,
                isPlaying = false,
                isEnded = false,
                endedEarly = true,
                positionMs = keptMs,
                bufferedPositionMs = keptMs,
            )
        }
        if (stopsShort && snapshot.positionMs >= durationMs - EndJumpMs) return snapshot.copy(positionMs = keptMs)
        if (!snapshot.isLoading) onPlayed(snapshot.positionMs)
        return snapshot
    }

    private fun onPlayed(positionMs: Long) {
        // A position read just before the seek runs is still the old one.
        seekTargetMs = seekTargetMs?.takeIf { abs(positionMs - it) > abs(positionMs - playedMs) }
        playedMs = positionMs
    }

    private fun isFarFromEnd(positionMs: Long, durationMs: Long): Boolean =
        durationMs - positionMs > EarlyEndMinRemainingMs && positionMs < durationMs * EarlyEndMaxFraction
}
