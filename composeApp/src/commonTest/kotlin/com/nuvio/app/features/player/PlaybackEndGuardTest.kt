package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackEndGuardTest {
    private val guard = PlaybackEndGuard().apply { onLoad(0L) }

    @Test
    fun aPlaybackThatReachesTheCreditsEnds() {
        guard.resolve(playing(DURATION_MS - 30_000L))
        assertEquals(ended(), guard.resolve(ended()))
    }

    @Test
    fun aStreamThatDiesMidWayStopsWhereItPlayed() {
        guard.resolve(playing(600_000L))
        assertEndsEarlyAt(600_000L)
        assertEndsEarlyAt(600_000L)
    }

    @Test
    fun theJumpToTheEndOfADeadStreamIsNotAPosition() {
        guard.resolve(playing(600_000L))
        assertEquals(600_000L, guard.resolve(playing(DURATION_MS)).positionMs)
        assertEndsEarlyAt(600_000L)
    }

    @Test
    fun aForwardSeekWithoutDataKeepsThePlayedPosition() {
        guard.resolve(playing(600_000L))
        guard.onSeek(900_000L)
        assertEndsEarlyAt(600_000L)
    }

    @Test
    fun aBackwardSeekWithoutDataKeepsItsTarget() {
        guard.resolve(playing(900_000L))
        guard.onSeek(300_000L)
        guard.resolve(playing(900_100L))
        assertEndsEarlyAt(300_000L)
    }

    @Test
    fun aSeekToTheEndEnds() {
        guard.resolve(playing(600_000L))
        guard.onSeek(DURATION_MS)
        assertTrue(guard.resolve(ended()).isEnded)
    }

    @Test
    fun aResumeThatNeverPlayedKeepsItsStart() {
        guard.onLoad(600_000L)
        assertEndsEarlyAt(600_000L)
    }

    @Test
    fun anUnknownDurationEnds() {
        guard.resolve(playing(600_000L).copy(durationMs = 0L))
        assertTrue(guard.resolve(ended().copy(durationMs = 0L)).isEnded)
    }

    private fun assertEndsEarlyAt(positionMs: Long) {
        val snapshot = guard.resolve(ended())
        assertFalse(snapshot.isEnded)
        assertTrue(snapshot.endedEarly)
        assertEquals(positionMs, snapshot.positionMs)
    }

    private fun playing(positionMs: Long) =
        PlayerPlaybackSnapshot(isLoading = false, isPlaying = true, positionMs = positionMs, durationMs = DURATION_MS)

    private fun ended() =
        PlayerPlaybackSnapshot(isLoading = false, isEnded = true, positionMs = DURATION_MS, durationMs = DURATION_MS)

    private companion object {
        const val DURATION_MS = 1_500_000L
    }
}
