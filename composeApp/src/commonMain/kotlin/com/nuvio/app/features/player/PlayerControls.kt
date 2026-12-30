package com.nuvio.app.features.player

import com.nuvio.app.tv.TvAppRuntime
import androidx.compose.material.icons.rounded.EmojiEvents
import nuvio.composeapp.generated.resources.player_match_details
import androidx.compose.material.icons.rounded.Schedule
import nuvio.composeapp.generated.resources.live_tv_player_guide
import com.nuvio.app.core.format.formatEpisodeCodeWithSelectedFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.LockOpen
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nuvio.app.tv.tvPlayerControls
import com.nuvio.app.tv.tvPlayerTimeline
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import com.nuvio.app.core.ui.AppIconResource
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.appIconPainter
import com.nuvio.app.core.ui.gradientMask
import com.nuvio.app.core.ui.nuvioTypeScale
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.ui.glass.ambientLiquidGlass

@Composable
internal fun PlayerControlsShell(
    title: String,
    logo: String? = null,
    streamBadges: PlayerStreamBadges? = null,
    /** Source of the stream detected by the Stream Parser, shown in the "Via" line instead of the addon. */
    streamSourceName: String? = null,
    clock: PlayerClockSettings? = null,
    streamTitle: String,
    providerName: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    isLocked: Boolean,
    useLegacyLayout: Boolean = false,
    showRemainingTime: Boolean = false,
    onRuntimeClick: () -> Unit = {},
    releaseInfo: String? = null,
    hideDetails: Boolean = false,
    onNextEpisodeClick: (() -> Unit)? = null,
    onInteraction: () -> Unit = {},
    showPlaybackControls: Boolean = true,
    onLockToggle: () -> Unit,
    onBack: () -> Unit,
    onPartyClick: (() -> Unit)? = null,
    partyActive: Boolean = false,
    onCastClick: (() -> Unit)? = null,
    castActive: Boolean = false,
    onTogglePlayback: () -> Unit,
    seekIntervalSeconds: Int = DEFAULT_SEEK_INTERVAL_SECONDS,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onAudioClick: () -> Unit,
    onVideoSettingsClick: (() -> Unit)? = null,
    onSourcesClick: (() -> Unit)? = null,
    onEpisodesClick: (() -> Unit)? = null,
    onChaptersClick: (() -> Unit)? = null,
    onLiveChannelsClick: (() -> Unit)? = null,
    onLiveGuideClick: (() -> Unit)? = null,
    onMatchDetailsClick: (() -> Unit)? = null,
    onOpenInExternalPlayer: (() -> Unit)? = null,
    onSubmitIntroClick: (() -> Unit)? = null,
    onSwitchEngineClick: (() -> Unit)? = null,
    onStreamInfoClick: () -> Unit = {},
    parentalWarnings: List<ParentalWarning> = emptyList(),
    showParentalGuide: Boolean = false,
    onParentalGuideAnimationComplete: () -> Unit = {},
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    horizontalSafePadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var timelineHeight by remember { mutableStateOf(0.dp) }
    var legacyProgressHeight by remember { mutableStateOf(0.dp) }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val centerControlHeight = metrics.playIconSize + maxOf(metrics.playButtonPadding, metrics.sideButtonPadding) * 2
        val centerBottomPadding = if (useLegacyLayout) metrics.centerLift else maxOf(
            metrics.centerLift,
            timelineHeight * 2 + centerControlHeight + 16.dp - maxHeight,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.7f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (useLegacyLayout) 220.dp else 260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = if (useLegacyLayout) 0.7f else 0.8f),
                        ),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .tvPlayerControls()
                .padding(horizontal = horizontalSafePadding),
        ) {
            if (useLegacyLayout) {
                PlayerHeader(
                    title = title,
                    logo = logo,
                    streamBadges = streamBadges,
                    clockAboveTitle = clock?.takeIf { it.position == PlayerClockPosition.TopStart },
                    clockInActions = clock?.takeIf { it.position == PlayerClockPosition.TopEnd },
                    streamTitle = streamTitle,
                    providerName = providerName,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    metrics = metrics,
                    isLocked = isLocked,
                    showActions = showPlaybackControls,
                    onSubmitIntroClick = onSubmitIntroClick,
                    parentalWarnings = parentalWarnings,
                    showParentalGuide = showParentalGuide,
                    onParentalGuideAnimationComplete = onParentalGuideAnimationComplete,
                    onLockToggle = onLockToggle,
                    onVideoSettingsClick = onVideoSettingsClick,
                    onOpenInExternalPlayer = onOpenInExternalPlayer,
                    onPartyClick = onPartyClick,
                    partyActive = partyActive,
                    onCastClick = onCastClick,
                    castActive = castActive,
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                        .padding(
                            start = metrics.horizontalPadding,
                            end = metrics.horizontalPadding,
                            top = metrics.verticalPadding / 4,
                        ),
                )
            } else {
                if (showPlaybackControls) {
                    PlayerToolbar(
                        isLocked = isLocked,
                        onLockToggle = onLockToggle,
                        onBack = onBack,
                        onPartyClick = onPartyClick,
                        partyActive = partyActive,
                        onCastClick = onCastClick,
                        castActive = castActive,
                        leadingContent = clock?.takeIf {
                            it.position == PlayerClockPosition.TopEnd &&
                                !(showParentalGuide && parentalWarnings.isNotEmpty())
                        }?.let { topEndClock ->
                            {
                                PlayerClock(
                                    use24Hour = topEndClock.use24Hour,
                                    metrics = metrics,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                            .padding(horizontal = metrics.horizontalPadding, vertical = metrics.verticalPadding / 4),
                    )
                }
                ParentalGuideOverlay(
                    warnings = parentalWarnings,
                    isVisible = showParentalGuide,
                    onAnimationComplete = onParentalGuideAnimationComplete,
                    contentPadding = PaddingValues(horizontal = metrics.horizontalPadding, vertical = metrics.verticalPadding),
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }

            if (showPlaybackControls) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (useLegacyLayout) LocalLayoutDirection.current else LayoutDirection.Ltr,
                ) {
                    CenterControls(
                        snapshot = playbackSnapshot,
                        metrics = metrics,
                        seekIntervalSeconds = seekIntervalSeconds,
                        onSeekBack = {
                            if (!useLegacyLayout) onInteraction()
                            onSeekBack()
                        },
                        onSeekForward = {
                            if (!useLegacyLayout) onInteraction()
                            onSeekForward()
                        },
                        onTogglePlayback = {
                            if (!useLegacyLayout) onInteraction()
                            onTogglePlayback()
                        },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(bottom = centerBottomPadding),
                    )
                }
            }

            if (showPlaybackControls && useLegacyLayout) {
                ProgressControls(
                    playbackSnapshot = playbackSnapshot,
                    displayedPositionMs = displayedPositionMs,
                    metrics = metrics,
                    resizeMode = resizeMode,
                    seekIntervalSeconds = seekIntervalSeconds,
                    onTogglePlayback = onTogglePlayback,
                    onScrubChange = onScrubChange,
                    onScrubFinished = onScrubFinished,
                    onResizeModeClick = onResizeModeClick,
                    onSpeedClick = onSpeedClick,
                    onSubtitleClick = onSubtitleClick,
                    onAudioClick = onAudioClick,
                    onSourcesClick = onSourcesClick,
                    onEpisodesClick = onEpisodesClick,
                    onChaptersClick = onChaptersClick,
                    onLiveChannelsClick = onLiveChannelsClick,
                    onLiveGuideClick = onLiveGuideClick,
                    onMatchDetailsClick = onMatchDetailsClick,
                    modifier = Modifier
                        .onSizeChanged { size -> legacyProgressHeight = with(density) { size.height.toDp() } }
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = metrics.horizontalPadding)
                        .padding(bottom = metrics.sliderBottomOffset),
                )
            }
            if (showPlaybackControls && !useLegacyLayout) {
                Column(
                    modifier = Modifier
                        .onSizeChanged { size -> timelineHeight = with(density) { size.height.toDp() } }
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(playerTimelineBottomInsets(metrics))
                        .padding(horizontal = metrics.horizontalPadding),
                ) {
                    val endTimeLabel: @Composable () -> Unit = {
                        PlayerEndTimeLabel(
                            positionMs = displayedPositionMs,
                            durationMs = playbackSnapshot.durationMs,
                            playbackSpeed = playbackSnapshot.playbackSpeed,
                            use24Hour = clock?.use24Hour ?: true,
                            metrics = metrics,
                        )
                    }
                    if (!hideDetails) {
                        PlayerTimelineDetails(
                            title = title,
                            logo = logo,
                            streamBadges = streamBadges,
                            seasonNumber = seasonNumber,
                            episodeNumber = episodeNumber,
                            episodeTitle = episodeTitle,
                            releaseInfo = releaseInfo,
                            streamTitle = streamTitle,
                            providerName = providerName,
                            sourceName = streamSourceName,
                            isPlaying = playbackSnapshot.isPlaying,
                            metrics = metrics,
                            sourceLineTrailing = endTimeLabel,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            PlayerChapterLabel(
                                chapters = playbackSnapshot.chapters,
                                positionMs = displayedPositionMs,
                                metrics = metrics,
                                onClick = onChaptersClick?.let { openChapters ->
                                    {
                                        onInteraction()
                                        openChapters()
                                    }
                                },
                            )
                        }
                        // With the details hidden there is no "Via" line: keep the label here.
                        if (hideDetails) endTimeLabel()
                    }
                    PlayerTimeline(
                        snapshot = playbackSnapshot,
                        displayedPositionMs = displayedPositionMs,
                        onScrubChange = onScrubChange,
                        onScrubFinished = {
                            onInteraction()
                            onScrubFinished(it)
                        },
                        modifier = Modifier.tvPlayerTimeline(
                            seekIntervalSeconds = seekIntervalSeconds,
                            positionMs = displayedPositionMs,
                            durationMs = playbackSnapshot.durationMs,
                            onScrubChange = onScrubChange,
                            onScrubFinished = {
                                onInteraction()
                                onScrubFinished(it)
                            },
                            onTogglePlayback = {
                                onInteraction()
                                onTogglePlayback()
                            },
                        ),
                    )
                    PlayerControlActions(
                        playbackSnapshot = playbackSnapshot,
                        displayedPositionMs = displayedPositionMs,
                        showRemainingTime = showRemainingTime,
                        onRuntimeClick = onRuntimeClick,
                        metrics = metrics,
                        resizeMode = resizeMode,
                        onSubtitleClick = onSubtitleClick,
                        onAudioClick = onAudioClick,
                        onSourcesClick = onSourcesClick,
                        onEpisodesClick = onEpisodesClick,
                        onChaptersClick = onChaptersClick,
                        onLiveChannelsClick = onLiveChannelsClick,
                        onLiveGuideClick = onLiveGuideClick,
                        onMatchDetailsClick = onMatchDetailsClick,
                        onNextEpisodeClick = onNextEpisodeClick,
                        onSwitchEngineClick = onSwitchEngineClick,
                        onSpeedClick = onSpeedClick,
                        onResizeModeClick = onResizeModeClick,
                        onVideoSettingsClick = onVideoSettingsClick,
                        onOpenInExternalPlayer = onOpenInExternalPlayer,
                        onStreamInfoClick = onStreamInfoClick,
                        onSubmitIntroClick = onSubmitIntroClick,
                        onInteraction = onInteraction,
                    )
                }
            }

            // Top-end clocks sit in the button row; the legacy header shows a top-start clock above the title.
            // The parental guide overlay occupies the top-start corner: hide a clock there while it is shown.
            val parentalGuideCoversClock = !useLegacyLayout && showParentalGuide && parentalWarnings.isNotEmpty()
            if (showPlaybackControls && clock != null && clock.position != PlayerClockPosition.TopEnd &&
                !(useLegacyLayout && clock.position == PlayerClockPosition.TopStart) &&
                !(parentalGuideCoversClock && clock.position == PlayerClockPosition.TopStart)
            ) {
                val toolbarHeight = metrics.headerIconSize + 16.dp
                val topInset = Modifier
                    .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                    .padding(top = metrics.verticalPadding / 4)
                val bottomControlsHeight = if (useLegacyLayout) legacyProgressHeight else timelineHeight
                val clockModifier = when (clock.position) {
                    // Centred on the toolbar row, which sits on the opposite side.
                    PlayerClockPosition.TopStart -> Modifier
                        .align(Alignment.TopStart)
                        .then(topInset)
                        .padding(start = metrics.horizontalPadding)
                        .height(toolbarHeight)
                    // Not reached: rendered inside the toolbar row.
                    PlayerClockPosition.TopEnd -> Modifier.align(Alignment.TopEnd)
                    PlayerClockPosition.CenterStart -> Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = metrics.horizontalPadding, bottom = centerBottomPadding)
                    PlayerClockPosition.CenterEnd -> Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = metrics.horizontalPadding, bottom = centerBottomPadding)
                    // Above the timeline and its details.
                    PlayerClockPosition.BottomStart -> Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = metrics.horizontalPadding, bottom = bottomControlsHeight + 8.dp)
                    PlayerClockPosition.BottomEnd -> Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = metrics.horizontalPadding, bottom = bottomControlsHeight + 8.dp)
                }
                Box(modifier = clockModifier, contentAlignment = Alignment.Center) {
                    PlayerClock(use24Hour = clock.use24Hour, metrics = metrics)
                }
            }
        }
    }
}

@Composable
private fun PlayerHeader(
    title: String,
    logo: String?,
    streamBadges: PlayerStreamBadges?,
    clockAboveTitle: PlayerClockSettings?,
    clockInActions: PlayerClockSettings?,
    streamTitle: String,
    providerName: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    metrics: PlayerLayoutMetrics,
    isLocked: Boolean,
    showActions: Boolean,
    onSubmitIntroClick: (() -> Unit)?,
    parentalWarnings: List<ParentalWarning>,
    showParentalGuide: Boolean,
    onParentalGuideAnimationComplete: () -> Unit,
    onLockToggle: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onPartyClick: (() -> Unit)?,
    partyActive: Boolean,
    onCastClick: (() -> Unit)?,
    castActive: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typeScale = MaterialTheme.nuvioTypeScale
    val metadataAlpha by animateFloatAsState(
        targetValue = if (!showParentalGuide && showActions) 1f else 0f,
        animationSpec = tween(durationMillis = if (!showParentalGuide && showActions) 260 else 160),
        label = "playerHeaderMetadataAlpha",
    )
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    modifier = Modifier.graphicsLayer { alpha = metadataAlpha },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    clockAboveTitle?.let { clock -> PlayerClock(use24Hour = clock.use24Hour, metrics = metrics) }
                    PlayerTitleLogo(title = title, logo = logo, height = metrics.titleLogoHeight()) {
                        Text(
                            text = title,
                            style = typeScale.titleLg.copy(
                                fontSize = metrics.titleSize,
                                lineHeight = metrics.titleSize * 1.16f,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val hasEpisodeLine = seasonNumber != null && episodeNumber != null && !episodeTitle.isNullOrBlank()
                    if (!hasEpisodeLine) {
                        streamBadges?.let { badges -> PlayerStreamBadgesRow(badges) }
                    }
                    if (seasonNumber != null && episodeNumber != null && !episodeTitle.isNullOrBlank()) {
                        val displayEpisodeTitle = localizedEpisodeTitle(episodeTitle, episodeNumber) ?: episodeTitle
                        PlayerEpisodeLineWithBadges(streamBadges) {
                        Text(
                            text = formatEpisodeCodeWithSelectedFormat(seasonNumber, episodeNumber)
                                ?.let { "$it • $displayEpisodeTitle" }
                                ?: stringResource(
                                Res.string.compose_player_episode_title_format,
                                seasonNumber,
                                episodeNumber,
                                displayEpisodeTitle,
                            ),
                            style = typeScale.bodyMd.copy(
                                fontSize = metrics.episodeInfoSize,
                                lineHeight = metrics.episodeInfoSize * 1.3f,
                            ),
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = it,
                        )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = streamTitle,
                            style = typeScale.labelSm.copy(
                                fontSize = metrics.metadataSize,
                                lineHeight = metrics.metadataSize * 1.25f,
                            ),
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = providerName,
                            style = typeScale.labelSm.copy(
                                fontSize = metrics.metadataSize,
                                lineHeight = metrics.metadataSize * 1.25f,
                                fontStyle = FontStyle.Italic,
                            ),
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                ParentalGuideOverlay(
                    warnings = parentalWarnings,
                    isVisible = showParentalGuide,
                    onAnimationComplete = onParentalGuideAnimationComplete,
                    contentPadding = PaddingValues(0.dp),
                )
            }

            if (showActions) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    clockInActions?.let { clock ->
                        PlayerClock(
                            use24Hour = clock.use24Hour,
                            metrics = metrics,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                    if (onSubmitIntroClick != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Rounded.Flag,
                            contentDescription = stringResource(Res.string.submit_intro_action),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onSubmitIntroClick,
                        )
                    }
                    if (onOpenInExternalPlayer != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Filled.SwapHoriz,
                            contentDescription = stringResource(Res.string.streams_open_external_player),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onOpenInExternalPlayer,
                        )
                    }
                    if (onCastClick != null) {
                        PlayerHeaderIconButton(
                            icon = if (castActive) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                            contentDescription = stringResource(Res.string.cast_action),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onCastClick,
                            tint = if (castActive) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                    if (onPartyClick != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Rounded.Groups,
                            contentDescription = stringResource(Res.string.party_title),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onPartyClick,
                            tint = if (partyActive) MaterialTheme.colorScheme.primary else Color.White,
                        )
                    }
                    // TV: no touch screen to lock, and the remote has its own Back key.
                    val isTv = TvAppRuntime.isTvApp
                    if (!isTv) PlayerHeaderIconButton(
                        icon = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = if (isLocked) {
                            stringResource(Res.string.compose_player_unlock_controls)
                        } else {
                            stringResource(Res.string.compose_player_lock_controls)
                        },
                        buttonSize = metrics.headerIconSize + 16.dp,
                        iconSize = metrics.headerIconSize,
                        onClick = onLockToggle,
                    )
                    if (onVideoSettingsClick != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Rounded.Build,
                            contentDescription = stringResource(Res.string.player_action_video_settings),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onVideoSettingsClick,
                        )
                    }
                    if (PlayerWindowFullscreen.isSupported) {
                        // Desktop: same as F / double click.
                        val fullscreen by PlayerWindowFullscreen.isFullscreen.collectAsState()
                        PlayerHeaderIconButton(
                            icon = if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(
                                if (fullscreen) Res.string.trailer_exit_fullscreen else Res.string.trailer_enter_fullscreen,
                            ),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = { PlayerWindowFullscreen.toggle() },
                        )
                    }
                    if (!isTv) NuvioBackButton(
                        onClick = onBack,
                        containerColor = Color.Black.copy(alpha = 0.35f),
                        contentColor = Color.White,
                        buttonSize = metrics.headerIconSize + 16.dp,
                        iconSize = metrics.headerIconSize,
                        contentDescription = stringResource(Res.string.compose_player_close),
                    )
                }
            }
        }
    }
}


private const val PlayerControlGlassOpacity = 0.35f

@Composable
internal fun PlayerHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    tint: Color = Color.White,
) {
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .playerControlGlass(
                shape = CircleShape,
                tint = Color.White.copy(alpha = 0.06f),
                fallback = Color.Black.copy(alpha = 0.35f),
                blurRadius = 12.dp,
                backdropOpacity = PlayerControlGlassOpacity,
                refractionHeight = 6.dp,
                refractionAmount = 8.dp,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun CenterControls(
    snapshot: PlayerPlaybackSnapshot,
    metrics: PlayerLayoutMetrics,
    seekIntervalSeconds: Int,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(metrics.centerGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val showSkipButtons = LocalPlayerShowSkipButtons.current
        if (showSkipButtons) SideControlButton(
            seekIntervalSeconds = seekIntervalSeconds,
            forward = false,
            contentDescription = stringResource(Res.string.compose_player_seek_back_seconds, seekIntervalSeconds),
            metrics = metrics,
            onClick = onSeekBack,
        )
        PlayPauseControlButton(
            isPlaying = snapshot.isPlaying,
            isBuffering = snapshot.isLoading,
            metrics = metrics,
            onClick = onTogglePlayback,
        )
        if (showSkipButtons) SideControlButton(
            seekIntervalSeconds = seekIntervalSeconds,
            forward = true,
            contentDescription = stringResource(Res.string.compose_player_seek_forward_seconds, seekIntervalSeconds),
            metrics = metrics,
            onClick = onSeekForward,
        )
    }
}

@Composable
private fun SideControlButton(
    seekIntervalSeconds: Int,
    forward: Boolean,
    contentDescription: String,
    metrics: PlayerLayoutMetrics,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .playerControlGlass(
                shape = CircleShape,
                tint = Color.White.copy(alpha = 0.06f),
                fallback = Color.Transparent,
                blurRadius = 14.dp,
                backdropOpacity = PlayerControlGlassOpacity,
                refractionHeight = 8.dp,
                refractionAmount = 12.dp,
            )
            .clickable(onClick = onClick)
            .padding(metrics.sideButtonPadding),
        contentAlignment = Alignment.Center,
    ) {
        SeekIntervalIcon(
            seconds = seekIntervalSeconds,
            forward = forward,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(metrics.playIconSize),
        )
    }
}

@Composable
internal fun PlayPauseControlButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    metrics: PlayerLayoutMetrics,
    onClick: () -> Unit,
) {
    val playPausePainter = appIconPainter(
        if (isPlaying) AppIconResource.PlayerPause else AppIconResource.PlayerPlay,
    )

    Box(
        modifier = Modifier
            .clip(CircleShape)
            .playerControlGlass(
                shape = CircleShape,
                tint = Color.White.copy(alpha = 0.06f),
                fallback = Color.Transparent,
                blurRadius = 16.dp,
                backdropOpacity = PlayerControlGlassOpacity,
                refractionHeight = 10.dp,
                refractionAmount = 14.dp,
            )
            .clickable(onClick = onClick)
            .padding(metrics.playButtonPadding),
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            NuvioLoadingIndicator(
                modifier = Modifier.size(metrics.playIconSize),
            )
        } else {
            Icon(
                painter = playPausePainter,
                contentDescription = if (isPlaying) {
                    stringResource(Res.string.compose_action_pause)
                } else {
                    stringResource(Res.string.detail_btn_play)
                },
                tint = Color.White,
                modifier = Modifier.size(metrics.playIconSize),
            )
        }
    }
}

@Composable
private fun ProgressControls(
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    seekIntervalSeconds: Int,
    onTogglePlayback: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSourcesClick: (() -> Unit)? = null,
    onEpisodesClick: (() -> Unit)? = null,
    onChaptersClick: (() -> Unit)? = null,
    onLiveChannelsClick: (() -> Unit)? = null,
    onLiveGuideClick: (() -> Unit)? = null,
    onMatchDetailsClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val aspectRatioPainter = appIconPainter(AppIconResource.PlayerAspectRatio)
    val subtitlesPainter = appIconPainter(AppIconResource.PlayerSubtitles)
    val audioPainter = appIconPainter(AppIconResource.PlayerAudioFilled)
    val sourcePainter = appIconPainter(AppIconResource.PlayerSource)
    val episodesPainter = appIconPainter(AppIconResource.PlayerEpisodes)

    Column(modifier = modifier) {
        PlayerChapterLabel(
            chapters = playbackSnapshot.chapters,
            positionMs = displayedPositionMs,
            metrics = metrics,
            modifier = Modifier.padding(horizontal = 12.dp),
            onClick = onChaptersClick,
        )
        PlayerSeekBar(
            durationMs = playbackSnapshot.durationMs,
            displayedPositionMs = displayedPositionMs,
            chapters = playbackSnapshot.chapters,
            metrics = metrics,
            onScrubChange = onScrubChange,
            onScrubFinished = onScrubFinished,
            sliderModifier = Modifier.tvPlayerTimeline(
                seekIntervalSeconds = seekIntervalSeconds,
                positionMs = displayedPositionMs,
                durationMs = playbackSnapshot.durationMs,
                onScrubChange = onScrubChange,
                onScrubFinished = onScrubFinished,
                onTogglePlayback = onTogglePlayback,
            ),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .playerControlGlass(
                        shape = RoundedCornerShape(24.dp),
                        tint = Color.White.copy(alpha = 0.05f),
                        fallback = Color.Black.copy(alpha = 0.5f),
                        blurRadius = 16.dp,
                        backdropOpacity = PlayerControlGlassOpacity,
                        refractionHeight = 10.dp,
                        refractionAmount = 14.dp,
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(24.dp),
                    ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerActionPillButton(
                        label = stringResource(resizeMode.labelRes),
                        painter = aspectRatioPainter,
                        onClick = onResizeModeClick,
                    )
                    PlayerActionPillButton(
                        label = formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed),
                        icon = Icons.Filled.Speed,
                        onClick = onSpeedClick,
                    )
                    PlayerActionPillButton(
                        label = stringResource(Res.string.compose_player_subs),
                        painter = subtitlesPainter,
                        onClick = onSubtitleClick,
                    )
                    PlayerActionPillButton(
                        label = stringResource(Res.string.compose_player_audio),
                        painter = audioPainter,
                        onClick = onAudioClick,
                    )
                    if (onSourcesClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.compose_player_sources),
                            painter = sourcePainter,
                            onClick = onSourcesClick,
                        )
                    }
                    if (onEpisodesClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.compose_player_episodes),
                            painter = episodesPainter,
                            onClick = onEpisodesClick,
                        )
                    }
                    if (onChaptersClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.player_chapters),
                            icon = Icons.AutoMirrored.Rounded.ListAlt,
                            onClick = onChaptersClick,
                        )
                    }
                    if (onLiveChannelsClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.compose_player_channels),
                            icon = Icons.Rounded.Tv,
                            onClick = onLiveChannelsClick,
                        )
                    }
                    if (onLiveGuideClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.live_tv_player_guide),
                            icon = Icons.Rounded.Schedule,
                            onClick = onLiveGuideClick,
                        )
                    }
                    if (onMatchDetailsClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.player_match_details),
                            icon = Icons.Rounded.EmojiEvents,
                            onClick = onMatchDetailsClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerSeekBar(
    durationMs: Long,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
    sliderModifier: Modifier = Modifier,
    chapters: List<PlayerChapter> = emptyList(),
) {
    val seekDurationMs = durationMs.coerceAtLeast(1L)
    val chapterMarks = remember(chapters, durationMs) { chapters.chapterMarkFractions(durationMs) }
    val seekDescription = stringResource(Res.string.player_seek_position)
    var hoverPositionMs by remember { mutableStateOf<Long?>(null) }
    Column(modifier = modifier) {
        Box(Modifier.fillMaxWidth().seekBarMouseHover(durationMs) { hoverPositionMs = it }) {
            Slider(
                modifier = sliderModifier
                    .fillMaxWidth()
                    .height(metrics.sliderTouchHeight)
                    .graphicsLayer(scaleY = metrics.sliderScaleY)
                    .semantics { contentDescription = seekDescription },
                value = displayedPositionMs.coerceIn(0L, seekDurationMs).toFloat(),
                onValueChange = { value -> onScrubChange(value.toLong()) },
                onValueChangeFinished = { onScrubFinished(displayedPositionMs.coerceIn(0L, seekDurationMs)) },
                enabled = durationMs > 0L,
                valueRange = 0f..seekDurationMs.toFloat(),
                track = { sliderState -> PlayerProgressTrack(sliderState, chapterMarks) },
            )
            if (durationMs > 0L) {
                SeekThumbnailPreview(
                    positionMs = displayedPositionMs.coerceIn(0L, durationMs),
                    durationMs = durationMs,
                    hoverPositionMs = hoverPositionMs?.coerceIn(0L, durationMs),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimePill(text = formatPlaybackTime(displayedPositionMs), fontSize = metrics.timeSize)
            TimePill(text = formatPlaybackTime(durationMs), fontSize = metrics.timeSize)
        }
    }
}

@Composable
private fun PlayerProgressTrack(sliderState: SliderState, chapterMarks: List<Float> = emptyList()) {
    val palette = MaterialTheme.themePalette
    val inactiveTrackColors = SliderDefaults.colors(
        activeTrackColor = Color.Transparent,
        disabledActiveTrackColor = Color.Transparent,
    )
    val activeTrackColors = SliderDefaults.colors(
        activeTrackColor = Color.White,
        inactiveTrackColor = Color.Transparent,
        disabledActiveTrackColor = Color.White,
        disabledInactiveTrackColor = Color.Transparent,
    )

    Box {
        SliderDefaults.Track(
            sliderState = sliderState,
            colors = inactiveTrackColors,
        )
        SliderDefaults.Track(
            sliderState = sliderState,
            modifier = Modifier.gradientMask(palette.accentBrush()),
            colors = activeTrackColors,
        )
        if (chapterMarks.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val markWidth = PlayerChapterMarkWidth.toPx()
                        chapterMarks.forEach { fraction ->
                            drawRect(
                                color = PlayerChapterMarkColor,
                                topLeft = Offset(size.width * fraction - markWidth / 2f, 0f),
                                size = Size(markWidth, size.height),
                            )
                        }
                    },
            )
        }
    }
}

@Composable
internal fun LockedPlayerOverlay(
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    horizontalSafePadding: androidx.compose.ui.unit.Dp,
    onUnlock: () -> Unit,
    useLegacyLayout: Boolean = false,
    showRemainingTime: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val durationMs = playbackSnapshot.durationMs.coerceAtLeast(1L)
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = Color.White,
        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
        disabledThumbColor = Color.White,
        disabledActiveTrackColor = Color.White,
        disabledInactiveTrackColor = Color.White.copy(alpha = 0.28f),
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .playerControlGlass(
                        shape = CircleShape,
                        tint = Color.White.copy(alpha = 0.06f),
                        fallback = Color.Black.copy(alpha = 0.52f),
                        blurRadius = 16.dp,
                        backdropOpacity = PlayerControlGlassOpacity,
                        refractionHeight = 10.dp,
                        refractionAmount = 14.dp,
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable(onClick = onUnlock),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(Res.string.compose_player_unlock_controls),
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(Res.string.compose_player_tap_to_unlock),
                style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.92f),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = horizontalSafePadding + metrics.horizontalPadding)
                .padding(bottom = metrics.sliderBottomOffset),
        ) {
            if (useLegacyLayout) {
                Slider(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.sliderTouchHeight)
                        .graphicsLayer(scaleY = metrics.sliderScaleY),
                    value = displayedPositionMs.coerceIn(0L, durationMs).toFloat(),
                    onValueChange = {},
                    onValueChangeFinished = {},
                    valueRange = 0f..durationMs.toFloat(),
                    enabled = false,
                    colors = sliderColors,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimePill(text = formatPlaybackTime(displayedPositionMs), fontSize = metrics.timeSize)
                    TimePill(text = formatPlaybackTime(durationMs), fontSize = metrics.timeSize)
                }
            } else {
                PlayerTimeline(
                    snapshot = playbackSnapshot,
                    displayedPositionMs = displayedPositionMs,
                    onScrubChange = {},
                    onScrubFinished = {},
                    enabled = false,
                )
                Text(
                    text = formatPlaybackRuntime(displayedPositionMs, playbackSnapshot.durationMs, showRemainingTime),
                    style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontSize = (metrics.timeSize.value + 2).sp),
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun TimePill(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .playerControlGlass(
                shape = RoundedCornerShape(12.dp),
                tint = Color.White.copy(alpha = 0.05f),
                fallback = Color.Black.copy(alpha = 0.5f),
                blurRadius = 12.dp,
                backdropOpacity = PlayerControlGlassOpacity,
                refractionHeight = 4.dp,
                refractionAmount = 6.dp,
            )
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                fontSize = fontSize,
                lineHeight = fontSize * 1.25f,
                fontWeight = FontWeight.Medium,
            ),
            color = Color.White,
        )
    }
}

@Composable
private fun PlayerActionPillButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    painter: Painter? = null,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            painter != null -> Icon(
                painter = painter,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )

            icon != null -> Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.nuvioTypeScale.labelSm,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}
