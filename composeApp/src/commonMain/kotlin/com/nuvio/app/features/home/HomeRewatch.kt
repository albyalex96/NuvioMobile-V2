package com.nuvio.app.features.home

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.isEndedSeriesStatus
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watching.domain.isReleasedBy
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry

/** Rewatch cards shown at once: a long history must not bury the series still being watched. */
private const val MaxRewatchItems = 10

/** Marking a whole series as watched writes its episodes within moments: that is no rewatch. */
private const val RewatchMinGapMs = 60_000L

/** When each episode of [contentId] was last finished, by season and episode. */
internal fun seriesCompletionTimes(
    contentId: String,
    progress: List<WatchProgressEntry>,
    watched: List<WatchedItem>,
): Map<Pair<Int, Int>, Long> {
    val times = mutableMapOf<Pair<Int, Int>, Long>()
    fun add(season: Int?, episode: Int?, atMs: Long) {
        if (season == null || episode == null) return
        times[season to episode] = maxOf(times[season to episode] ?: Long.MIN_VALUE, atMs)
    }
    progress.forEach { if (it.parentMetaId == contentId && it.isEffectivelyCompleted) add(it.seasonNumber, it.episodeNumber, it.lastUpdatedEpochMs) }
    watched.forEach { if (it.id == contentId) add(it.season, it.episode, it.markedAtEpochMs) }
    return times
}

/** The regular episodes that are out, in order; null while the series still has something to come. */
private fun MetaDetails.finishedSeriesEpisodes(todayIsoDate: String): List<MetaVideo>? {
    val episodes = videos.filter { (it.season ?: 0) > 0 && it.episode != null }
        .sortedWith(compareBy({ it.season }, { it.episode }))
    val released = episodes.filter { isReleasedBy(todayIsoDate, it.released, it.available) }
    if (released.isEmpty()) return null
    // Without a known status, a series is over when nothing is left to air.
    val isOver = if (status.isNullOrBlank()) released.size == episodes.size else isEndedSeriesStatus(status)
    return released.takeIf { isOver }
}

private fun MetaVideo.numbers(): Pair<Int, Int> = (season ?: 0) to (episode ?: 0)

/**
 * The episode a finished series is offered again from: the first one, or the one after the last
 * episode seen since the finale when the rewatch is already under way. Null when the series isn't
 * over or [finishedSeason]x[finishedEpisode] isn't its last episode.
 */
internal fun rewatchEpisode(
    meta: MetaDetails,
    finishedSeason: Int,
    finishedEpisode: Int,
    completionTimes: Map<Pair<Int, Int>, Long>,
    todayIsoDate: String,
): MetaVideo? {
    val episodes = meta.finishedSeriesEpisodes(todayIsoDate) ?: return null
    if (episodes.size < 2 || episodes.last().numbers() != finishedSeason to finishedEpisode) return null
    val first = episodes.first()
    val finishedAt = completionTimes[finishedSeason to finishedEpisode] ?: return first
    fun seenAgainAt(video: MetaVideo): Long? = completionTimes[video.numbers()]?.takeIf { it > finishedAt + RewatchMinGapMs }
    // A rewatch starts from the beginning: an old episode seen on its own is not one.
    if (seenAgainAt(first) == null) return first
    val latest = episodes.indices.filter { seenAgainAt(episodes[it]) != null }
        .maxWith(compareBy({ seenAgainAt(episodes[it]) }, { it }))
    return episodes.getOrNull(latest + 1) ?: first
}

/** Whether [next], the episode up next, belongs to the rewatch of a series already seen to the end. */
internal fun isRewatchOf(
    meta: MetaDetails,
    next: MetaVideo,
    completionTimes: Map<Pair<Int, Int>, Long>,
    todayIsoDate: String,
): Boolean {
    val episodes = meta.finishedSeriesEpisodes(todayIsoDate) ?: return false
    return next.numbers() in completionTimes && episodes.last().numbers() in completionTimes
}

/** Drops the rewatch cards when they are turned off, and keeps only the most recent ones otherwise. */
internal fun Map<String, Pair<Long, ContinueWatchingItem>>.limitRewatchItems(
    offerRewatch: Boolean,
): Map<String, Pair<Long, ContinueWatchingItem>> {
    val rewatch = filterValues { it.second.isRewatch }
    if (rewatch.isEmpty()) return this
    val kept = if (offerRewatch) {
        rewatch.entries.sortedByDescending { it.value.first }.take(MaxRewatchItems).mapTo(mutableSetOf()) { it.key }
    } else {
        emptySet()
    }
    return filter { (contentId, pair) -> !pair.second.isRewatch || contentId in kept }
}
