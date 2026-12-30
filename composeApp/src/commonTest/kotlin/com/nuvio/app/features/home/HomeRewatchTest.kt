package com.nuvio.app.features.home

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeRewatchTest {
    private val hour = 3_600_000L

    private fun video(season: Int, episode: Int, released: String = "2020-01-01") =
        MetaVideo(id = "tt1:$season:$episode", title = "E$episode", released = released, season = season, episode = episode)

    private fun series(status: String? = "Ended", extra: List<MetaVideo> = emptyList()) = MetaDetails(
        id = "tt1", type = "series", name = "Series", status = status,
        videos = listOf(video(0, 1), video(1, 1), video(1, 2), video(2, 1), video(2, 2)) + extra,
    )

    private fun offered(times: Map<Pair<Int, Int>, Long>, meta: MetaDetails = series(), season: Int = 2, episode: Int = 2) =
        rewatchEpisode(meta, season, episode, times, "2026-12-30")?.let { it.season to it.episode }

    private val seen = mapOf((1 to 1) to hour, (1 to 2) to 2 * hour, (2 to 1) to 3 * hour, (2 to 2) to 4 * hour)

    @Test
    fun aFinishedSeriesStartsOverFromItsFirstEpisode() {
        assertEquals(1 to 1, offered(seen))
    }

    @Test
    fun theRewatchGoesOnFromTheLastEpisodeSeen() {
        assertEquals(1 to 2, offered(seen + ((1 to 1) to 5 * hour)))
        assertEquals(2 to 1, offered(seen + ((1 to 1) to 5 * hour) + ((1 to 2) to 6 * hour)))
    }

    @Test
    fun finishingItAgainStartsOver() {
        assertEquals(1 to 1, offered(seen.mapValues { it.value + 10 * hour }))
    }

    @Test
    fun anOldEpisodeSeenOnItsOwnIsNotARewatch() {
        assertEquals(1 to 1, offered(seen + ((1 to 2) to 9 * hour)))
    }

    @Test
    fun aSeriesMarkedAsWatchedAtOnceIsNotARewatch() {
        assertEquals(1 to 1, offered(mapOf((1 to 1) to 1_002L, (1 to 2) to 1_001L, (2 to 1) to 1_001L, (2 to 2) to 1_000L)))
    }

    @Test
    fun onlySeriesThatAreOverAreOffered() {
        assertNull(offered(seen, series(status = "Returning Series")))
        assertNull(offered(seen, series(status = null, extra = listOf(video(3, 1, "2027-05-01")))))
        assertEquals(1 to 1, offered(seen, series(status = null)))
        assertNull(offered(seen, season = 2, episode = 1))
    }

    @Test
    fun rewatchCardsFollowTheOption() {
        fun item(id: String, isRewatch: Boolean) = ContinueWatchingItem(
            parentMetaId = id, parentMetaType = "series", videoId = "$id:1:1", title = id, subtitle = "", imageUrl = null,
            isNextUp = true, resumePositionMs = 0L, durationMs = 0L, progressFraction = 0f, isRewatch = isRewatch,
        )
        val items = (1..15).associate { "r$it" to (it.toLong() to item("r$it", true)) } + ("next" to (0L to item("next", false)))
        assertEquals(setOf("next"), items.limitRewatchItems(offerRewatch = false).keys)
        val shown = items.limitRewatchItems(offerRewatch = true).keys
        assertEquals(11, shown.size)
        assertTrue("next" in shown && "r15" in shown)
        assertFalse("r1" in shown)
    }
}
