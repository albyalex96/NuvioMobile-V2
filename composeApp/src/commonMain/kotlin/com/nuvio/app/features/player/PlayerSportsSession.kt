package com.nuvio.app.features.player

import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.livetv.LiveTvSportsSession
import com.nuvio.app.features.livetv.LiveTvSportsSessions
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.live_tv_sports_hub_replay_failed
import org.jetbrains.compose.resources.getString

/** The game being watched, when playback was started from the Sports section. */
internal val PlayerScreenRuntime.sportsSession: LiveTvSportsSession?
    get() = LiveTvSportsSessions.find(parentMetaId)
        .takeIf { parentMetaType == "live" }
        ?.takeIf { !isLiveTvPlayback || activeVideoId == parentMetaId || activeVideoId in it.channelIds }

internal val PlayerScreenRuntime.sourcesVideoId: String?
    get() = activeVideoId ?: parentMetaId.takeIf { sportsSession?.hasSources == true }

/** Position the current source has reached, or null while it is still opening. */
private fun PlayerScreenRuntime.reachedPositionMs(): Long? = playbackSnapshot.positionMs.takeIf {
    it > 0L && initialSeekApplied && playbackSnapshotKey == activePlaybackKey &&
        !isShortPlaceholderDuration(playbackSnapshot.durationMs)
}

/** Where a source picked for a game starts: live at the live edge, a replay where the last one was. */
internal fun PlayerScreenRuntime.sourceSwitchPositionMs(stream: StreamItem): Long? {
    val reachedMs = reachedPositionMs()
    val session = sportsSession ?: return reachedMs
    return session.positionAfterSwitch(
        fromHighlights = session.isHighlights(activeSourceUrl, activeProviderAddonId, activeStreamTitle, activeStreamSubtitle),
        toHighlights = session.isHighlights(stream.playableDirectUrl.orEmpty(), stream.addonId, stream.streamLabel, stream.streamSubtitle),
        reachedMs = reachedMs,
    )
}

/** Live content, which has no end to reach nor a position to keep. */
internal val PlayerScreenRuntime.isLiveSource: Boolean
    get() = isLiveTvPlayback || sportsSession?.isReplay == false

internal fun PlayerScreenRuntime.leaveSportsChannel() {
    if (!isLiveTvPlayback && sportsSession?.channel(activeVideoId) != null) activeVideoId = parentMetaId
}

internal fun PlayerScreenRuntime.renewSportsLinkForPlayer(stream: StreamItem, onRenewed: (StreamItem) -> Unit): Boolean {
    val session = sportsSession?.takeIf { it.needsNewLink(stream) } ?: return false
    scope.launch {
        val renewed = session.withNewLink(stream)
        if (renewed == null) {
            NuvioToastController.show(getString(Res.string.live_tv_sports_hub_replay_failed))
        } else {
            onRenewed(renewed)
        }
    }
    return true
}
