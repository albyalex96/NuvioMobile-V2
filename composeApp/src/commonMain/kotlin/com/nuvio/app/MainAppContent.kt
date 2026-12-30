package com.nuvio.app

import com.nuvio.app.features.player.sanitizePlaybackResponseHeaders
import com.nuvio.app.features.player.sanitizePlaybackHeaders
import com.nuvio.app.features.livetv.LiveTvSportsStreamPlayback
import com.nuvio.app.features.livetv.LiveTvSportsAddonEvent
import com.nuvio.app.core.logging.StartupSplash
import com.nuvio.app.core.compat.appIo
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.nuvio.app.core.logging.StartupTrace
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import com.nuvio.app.core.ui.LocalPosterClickAnchor
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.features.usenet.UsenetRepository
import com.nuvio.app.navigation.PosterNavigationState
import com.nuvio.app.navigation.posterNavigationEntry
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.auth.DeviceSessionRegistration
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.core.deeplink.AppDeepLink
import com.nuvio.app.core.deeplink.AppDeepLinkRepository
import com.nuvio.app.core.deeplink.ContinueWatchingLaunchAction
import com.nuvio.app.features.search.ExternalSearchLauncher
import co.touchlab.kermit.Logger
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.sync.AppForegroundMonitor
import com.nuvio.app.core.sync.AppVisibility
import com.nuvio.app.core.sync.ProfileSettingsSync
import com.nuvio.app.core.sync.SyncManager
import com.nuvio.app.core.ui.DisintegrationRequestController
import com.nuvio.app.core.ui.NativeTabBridge
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.NuvioContinueWatchingActionSheet
import com.nuvio.app.core.ui.NuvioFloatingPrompt
import com.nuvio.app.core.ui.NuvioPosterZoomActionOverlay
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.NuvioToastHost
import com.nuvio.app.core.ui.PosterZoomAnchor
import com.nuvio.app.core.ui.PosterZoomAnchorHolder
import com.nuvio.app.core.ui.PosterZoomOverlayAction
import com.nuvio.app.core.ui.PosterZoomOverlayExitAnimation
import com.nuvio.app.core.ui.TrackingListPickerDialog
import com.nuvio.app.core.ui.isLiquidGlassNativeTabBarSupported
import com.nuvio.app.core.ui.localizedContinueWatchingSubtitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.platformExitApp
import com.nuvio.app.features.addons.AddAddonResult
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.addons.isWaitingForFirstEnabledManifest
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.cloud.CloudLibraryFile
import com.nuvio.app.features.cloud.CloudLibraryItem
import com.nuvio.app.features.cloud.CloudLibraryPlaybackResult
import com.nuvio.app.features.cloud.CloudLibraryPlaybackTargetLookupResult
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.cloudLibraryDisplayArtworkUrl
import com.nuvio.app.features.cloud.playbackVideoId
import com.nuvio.app.features.cloud.providerPosterUrl
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSyncService
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.downloads.DownloadItem
import com.nuvio.app.features.downloads.DownloadPlaybackMode
import com.nuvio.app.features.downloads.DownloadsAction
import com.nuvio.app.features.downloads.DownloadsActionBridge
import com.nuvio.app.features.downloads.ExternalVideoFile
import com.nuvio.app.features.downloads.LOCAL_FILE_PROVIDER_ID
import com.nuvio.app.features.cast.CastPlatform
import com.nuvio.app.features.cast.CastSessionState
import com.nuvio.app.features.downloads.DownloadSubtitles
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.buildAddonCatalogRefreshSignature
import com.nuvio.app.features.home.components.shouldBlurContinueWatchingArtwork
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryMembershipLookup
import com.nuvio.app.features.library.LocalLibraryMembershipLookup
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.LibrarySection
import com.nuvio.app.features.library.calendar.LibraryCalendarScreen
import com.nuvio.app.features.anime.AnimeLibrarySources
import com.nuvio.app.features.anime.AnimeTrackingSettingsRepository
import com.nuvio.app.features.library.animeLibraryDestinationsToRemember
import com.nuvio.app.features.library.hasAnimeLibraryDestinations
import com.nuvio.app.features.library.isSavedToAnimeTracker
import com.nuvio.app.features.library.libraryPickerInitialMembership
import com.nuvio.app.features.library.rememberLibrarySectionTitleResolver
import com.nuvio.app.features.library.LibrarySortOption
import com.nuvio.app.features.library.LibrarySourceMode
import com.nuvio.app.features.library.PendingTrackingMembershipRemoval
import com.nuvio.app.features.library.TrackingMembershipRemovalConfirmationHost
import com.nuvio.app.features.library.executeTrackingMembershipOperation
import com.nuvio.app.features.library.librarySectionItemKey
import com.nuvio.app.features.library.showTrackingMembershipRewriteFeedback
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.livetv.LiveTvChannel
import com.nuvio.app.features.livetv.LiveTvRepository
import com.nuvio.app.features.livetv.LiveTvSectionRequests
import com.nuvio.app.features.livetv.LiveTvVodPlayback
import com.nuvio.app.features.membership.MemberAccessRepository
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsRepository
import com.nuvio.app.features.p2p.P2pSettingsRepository
import com.nuvio.app.features.usenet.UsenetPlayback
import com.nuvio.app.features.party.PartyEvent
import com.nuvio.app.features.party.PartyMedia
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.party.PartyScreen
import com.nuvio.app.features.party.PartySync
import com.nuvio.app.features.player.ExternalPlayerPlaybackRequest
import com.nuvio.app.features.player.ExternalPlayerIntentResult
import com.nuvio.app.features.player.externalPlaybackSession
import com.nuvio.app.features.player.infusePlaybackCallbacks
import com.nuvio.app.features.player.recordExternalPlaybackProgress
import com.nuvio.app.features.player.ExternalPlayerPlatform
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.player.PostPlayTarget
import com.nuvio.app.features.player.PlayerLaunchStore
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.PrivatePlaybackRequests
import com.nuvio.app.features.player.SubtitleLanguageOption
import com.nuvio.app.features.player.prepareExternalPlayerLaunch
import com.nuvio.app.features.player.LockPlayerToLandscape
import com.nuvio.app.features.player.HidePlayerSystemBars
import com.nuvio.app.features.player.rememberExternalPlayerLauncher
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.AccountSettingsScreen
import com.nuvio.app.features.settings.AddonsSettingsScreen
import com.nuvio.app.features.settings.ContinueWatchingSettingsScreen
import com.nuvio.app.features.settings.HomescreenSettingsScreen
import com.nuvio.app.features.settings.LicensesAttributionsSettingsScreen
import com.nuvio.app.features.settings.MetaScreenSettingsScreen
import com.nuvio.app.features.settings.PluginsSettingsScreen
import com.nuvio.app.features.settings.SupportersContributorsSettingsScreen
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.streams.BingeGroupCacheRepository
import com.nuvio.app.features.streams.StreamAutoPlayPolicy
import com.nuvio.app.features.streams.StreamLaunch
import com.nuvio.app.features.streams.PlaybackAvailability
import com.nuvio.app.features.streams.rememberPlaybackAvailability
import com.nuvio.app.features.streams.StreamLaunchStore
import com.nuvio.app.features.streams.StreamsRepository
import com.nuvio.app.features.tracking.TrackingLibraryTab
import com.nuvio.app.features.tracking.TrackingMembershipApplyResult
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.toggleTrackingLibraryMembership
import com.nuvio.app.features.updater.AppUpdaterHost
import com.nuvio.app.features.updater.AppUpdaterPlatform
import com.nuvio.app.features.updater.rememberAppUpdaterController
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watching.application.WatchingActions
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watching.application.canMarkWatched
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ResumePromptRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressSourceCoordinator
import com.nuvio.app.features.watchprogress.continueWatchingItemKey
import com.nuvio.app.features.watchprogress.nextUpDismissKey
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import com.nuvio.app.navigation.*
import com.nuvio.app.tv.ShellTabsDestination
import com.nuvio.app.features.home.ContinueWatchingHandoff
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.tv.TvAppRuntime
import com.nuvio.app.tv.TvPendingDetailAction
import com.nuvio.app.tv.tvMetaShortcutActions
import com.nuvio.app.tv.TvPosterMenuHook
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.nuvio.app.features.cloudstream.CloudStreamDetailsResolver
import com.nuvio.app.features.cloudstream.CloudStreamCatalog
import com.nuvio.app.features.cloudstream.CloudStreamRepository
import com.nuvio.app.features.servers.ServerRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private val postPlayNavigationLog = co.touchlab.kermit.Logger.withTag("PostPlayRecommendations")

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MainAppContent(
    initialTab: AppScreenTab = AppScreenTab.Home,
    initialRoute: AppRoute = TabsRoute,
    useNativeNavigation: Boolean = false,
    useNativeTabBar: Boolean = false,
    useTabletFloatingTabBar: Boolean = false,
    ownsAppRuntime: Boolean = true,
    showLaunchOverlay: Boolean = true,
    onNavigate: ((AppRoute, launchSingleTop: Boolean) -> Unit)? = null,
    onGoBack: (() -> Unit)? = null,
    onReplace: ((AppRoute) -> Unit)? = null,
    onActivate: ((AppScreenTab) -> Unit)? = null,
    onTabTitles: ((home: String, search: String, library: String, profile: String, switchProfile: String, addProfile: String) -> Unit)? = null,
    appGateController: AppGateController? = null,
    onRootContentReady: ((Boolean) -> Unit)? = null,
    onSwitchProfile: () -> Unit = {},
    onEditProfile: () -> Unit = {},
) {
        val navBackStack = rememberNavBackStack(navigationSavedStateConfiguration, initialRoute)
        val posterNavigation = remember { PosterNavigationState() }
        val metaScreenSettings by remember {
            StartupTrace.measure("MetaScreenSettingsRepository.ensureLoaded") { MetaScreenSettingsRepository.ensureLoaded() }
            MetaScreenSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val posterNavigationEnabled = supportsPosterNavigationMotion &&
            metaScreenSettings.posterTransitionEnabled && onNavigate == null
        val routeDisposalDecorator = remember {
            RouteDisposalNavEntryDecorator<NavKey> { key ->
                if (key is AppRoute) disposeRoute(key)
            }
        }
        val navController = remember(navBackStack, onNavigate, onGoBack, onReplace, posterNavigationEnabled) {
            NuvioNavigator(
                backStack = navBackStack,
                onExternalNavigate = onNavigate,
                onExternalBack = onGoBack,
                onExternalReplace = onReplace,
                onLocalNavigate = if (posterNavigationEnabled) posterNavigation::navigate else null,
                onLocalPop = if (posterNavigationEnabled) posterNavigation::clear else null,
            )
        }
        val appUpdaterController = rememberAppUpdaterController()
        if (ownsAppRuntime) {
            remember {
                EpisodeReleaseNotificationsRepository.ensureLoaded()
            }
            remember {
                CollectionSyncService.startObserving()
            }
            remember {
                ProfileSettingsSync.startObserving()
            }
        }
        val hapticFeedback = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val uriHandler = LocalUriHandler.current
        val coroutineScope = rememberCoroutineScope()
        var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
        var searchFocusRequestCount by remember { mutableStateOf(0) }
        val homeScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val searchScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val searchListState = rememberLazyListState()
        val libraryScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val liveTvScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val settingsRootActionRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val currentRoute = navBackStack.lastOrNull() as? AppRoute
        LaunchedEffect(currentRoute, posterNavigationEnabled) {
            val request = posterNavigation.active
            if (!posterNavigationEnabled || (request != null && currentRoute != request.to)) posterNavigation.clear()
        }
        LaunchedEffect(posterNavigation.active?.to) {
            posterNavigation.active?.to?.let { route ->
                // CloudStream items opened on the full details page load once their id is resolved.
                if (!CloudStreamDetailsResolver.shouldResolve(route.type, route.id)) {
                    MetaDetailsRepository.load(route.type, route.id)
                }
            }
        }
        DisposableEffect(posterNavigation) {
            onDispose { posterNavigation.clear() }
        }
        val liquidGlassNativeTabBarEnabled by remember {
            ThemeSettingsRepository.liquidGlassNativeTabBarEnabled
        }.collectAsStateWithLifecycle()
        val liquidGlassNativeTabBarSupported = remember { isLiquidGlassNativeTabBarSupported() }
        var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
        var selectedPosterActionTarget by remember { mutableStateOf<PosterActionTarget?>(null) }
        var selectedPosterAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        val posterOverlayHazeState = rememberHazeState()
        var selectedContinueWatchingForActions by remember { mutableStateOf<ContinueWatchingItem?>(null) }
        var selectedContinueWatchingZoomAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        val libraryDisintegrationRequests = remember { DisintegrationRequestController<String>() }
        val continueWatchingDisintegrationRequests = remember { DisintegrationRequestController<String>() }
        var requestedSettingsPageName by rememberSaveable { mutableStateOf<String?>(null) }
        var showLibraryListPicker by remember { mutableStateOf(false) }
        var pickerItem by remember { mutableStateOf<LibraryItem?>(null) }
        var pickerTitle by remember { mutableStateOf("") }
        var pickerTabs by remember { mutableStateOf<List<TrackingLibraryTab>>(emptyList()) }
        var pickerMembership by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
        var pickerPending by remember { mutableStateOf(false) }
        var pickerError by remember { mutableStateOf<String?>(null) }
        var pendingTrackingRemoval by remember { mutableStateOf<PendingTrackingMembershipRemoval?>(null) }
        val trackingListsUpdateFailedMessage = stringResource(Res.string.tracking_lists_update_failed)
        val addonsUiState by remember {
            StartupTrace.measure("AddonRepository.initialize") { AddonRepository.initialize() }
            AddonRepository.uiState
        }.collectAsStateWithLifecycle()
        val libraryUiState by remember {
            StartupTrace.measure("LibraryRepository.ensureLoaded") { LibraryRepository.ensureLoaded() }
            LibraryRepository.uiState
        }.collectAsStateWithLifecycle()
        val liveTvUiState by remember {
            StartupTrace.measure("LiveTvRepository.ensureLoaded") { LiveTvRepository.ensureLoaded() }
            LiveTvRepository.uiState
        }.collectAsStateWithLifecycle()
        val showLiveTvInNavigation = liveTvUiState.showInNavigation
        val posterCardStyleForBadge by remember {
            PosterCardStyleRepository.ensureLoaded()
            PosterCardStyleRepository.uiState
        }.collectAsStateWithLifecycle()
        val showLibraryBadge = posterCardStyleForBadge.showLibraryBadge
        val libraryMembershipLookup = remember(libraryUiState, showLibraryBadge) {
            if (showLibraryBadge) LibraryRepository.membershipLookup() else LibraryMembershipLookup.NONE
        }
        val authState by AuthRepository.state.collectAsStateWithLifecycle()
        val openPosterActions: (PosterActionTarget) -> Unit = { target ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            // TV: the menu returns the focus to the card it was opened from.
            if (!TvAppRuntime.isTvApp) focusManager.clearFocus(force = true)
            selectedPosterAnchor = PosterZoomAnchorHolder.consume()
            coroutineScope.launch {
                withFrameNanos { }
                selectedPosterActionTarget = target
            }
        }
        val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
        val launchOverlayProfile = profileState.activeProfile ?: profileState.profiles.firstOrNull()
    val playerSettingsUiState by remember {
        StartupTrace.measure("PlayerSettingsRepository.ensureLoaded") { PlayerSettingsRepository.ensureLoaded() }
        PlayerSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    var visiblePlayerEntries by remember { mutableIntStateOf(0) }
    var streamLandscapeLoadingVisible by remember(currentRoute) { mutableStateOf(false) }
    if (currentRoute is PlayerRoute || visiblePlayerEntries > 0 || streamLandscapeLoadingVisible) {
        LockPlayerToLandscape()
        HidePlayerSystemBars()
    }
    val p2pSettingsUiState by remember {
        StartupTrace.measure("P2pSettingsRepository.ensureLoaded") { P2pSettingsRepository.ensureLoaded() }
        P2pSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchedUiState by remember {
        StartupTrace.measure("WatchedRepository.ensureLoaded") { WatchedRepository.ensureLoaded() }
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val downloadsUiState by remember {
        // Not needed for the first frame: loaded in background, the state updates when ready.
        DownloadsRepository.preloadInBackground()
        DownloadsRepository.uiState
    }.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        // Season downloads resume with the app (also those stopped while it was closed), after the
        // first frame and once the saved downloads are loaded off the main thread.
        withFrameNanos { }
        withContext(Dispatchers.appIo) { DownloadsRepository.ensureLoaded() }
        StartupTrace.measure("SeasonDownloadRepository.ensureLoaded") {
            com.nuvio.app.features.downloads.season.SeasonDownloadRepository.ensureLoaded()
        }
    }
    val networkStatusUiState by remember {
        NetworkStatusRepository.uiState
    }.collectAsStateWithLifecycle()
    if (ownsAppRuntime) remember { StartupTrace.mark("PlaybackAvailability start") }
    val playbackAvailability = rememberPlaybackAvailability()
    if (ownsAppRuntime) remember { StartupTrace.mark("PlaybackAvailability done") }
    val playbackUnavailableMessage = stringResource(Res.string.playback_unavailable_message)
    val downloadedProviderLabel = stringResource(Res.string.provider_downloaded)
    val externalPlayerNotConfiguredText = stringResource(Res.string.external_player_not_configured)
    val externalPlayerUnavailableText = stringResource(Res.string.external_player_unavailable)
    val externalPlayerFailedText = stringResource(Res.string.external_player_failed)
    val failedOpenBrowserText = stringResource(Res.string.settings_trakt_failed_open_browser)
    val cloudLibraryPlayFailedText = stringResource(Res.string.cloud_library_play_failed)
    val cloudLibraryPlayDisabledText = stringResource(Res.string.cloud_library_play_disabled)
    val cloudLibraryPlayNotConnectedText = stringResource(Res.string.cloud_library_play_not_connected)
    val nativeTabHomeTitle = stringResource(Res.string.compose_nav_home)
    val nativeTabSearchTitle = stringResource(Res.string.compose_nav_search)
    val nativeTabLibraryTitle = stringResource(Res.string.compose_nav_library)
    val nativeTabProfileTitle = stringResource(Res.string.compose_nav_profile)
    val nativeSwitchProfileTitle = stringResource(Res.string.compose_settings_root_switch_profile_title)
    val nativeAddProfileTitle = stringResource(Res.string.compose_profile_add_profile)
    val homescreenSettingsTitle = stringResource(Res.string.compose_settings_page_homescreen)
    val metaScreenSettingsTitle = stringResource(Res.string.compose_settings_page_meta_screen)
    val continueWatchingSettingsTitle = stringResource(Res.string.compose_settings_page_continue_watching)
    val debridSettingsTitle = stringResource(Res.string.compose_settings_page_debrid)
    val downloadsTitle = stringResource(Res.string.compose_settings_root_downloads_title)
    val calendarTitle = stringResource(Res.string.library_calendar_title)
    val downloadFileMissingText = stringResource(Res.string.downloads_file_missing)
    val addonsSettingsTitle = stringResource(Res.string.compose_settings_page_addons)
    val pluginsSettingsTitle = stringResource(Res.string.compose_settings_page_plugins)
    val accountSettingsTitle = stringResource(Res.string.compose_settings_page_account)
    val supportersSettingsTitle = stringResource(Res.string.compose_settings_page_supporters_contributors)
    val licensesSettingsTitle = stringResource(Res.string.compose_settings_page_licenses_attributions)
    val collectionsTitle = stringResource(Res.string.collections_header)
    val newCollectionTitle = stringResource(Res.string.collections_new)
    val detailsFallbackTitle = stringResource(Res.string.meta_section_details_title)
    val watchPartyTitle = stringResource(Res.string.party_title)
    val isRemoteLibrarySource = libraryUiState.sourceMode != LibrarySourceMode.LOCAL
    val appContentGeneration = if (ownsAppRuntime && appGateController != null) {
        val generation by appGateController.contentGeneration.collectAsStateWithLifecycle()
        generation
    } else {
        0
    }
    var initialHomeReady by rememberSaveable(ownsAppRuntime, appContentGeneration) {
        mutableStateOf(!ownsAppRuntime)
    }
    var offlineLaunchRouteHandled by rememberSaveable { mutableStateOf(false) }
    var networkToastBaselineReady by rememberSaveable { mutableStateOf(false) }
    var lastNetworkToastCondition by rememberSaveable { mutableStateOf(NetworkCondition.Unknown.name) }
    var watchSourceReconnectPending by remember { mutableStateOf(false) }
    val homeCatalogRefreshKey = remember(addonsUiState.addons) {
        buildAddonCatalogRefreshSignature(addonsUiState.addons)
    }

    val serversUiState by remember {
        StartupTrace.measure("ServerRepository.ensureLoaded") { ServerRepository.ensureLoaded() }
        ServerRepository.uiState
    }.collectAsStateWithLifecycle()

    val cloudStreamUiState by remember {
        StartupTrace.measure("CloudStreamRepository.initialize") { CloudStreamRepository.initialize() }
        CloudStreamRepository.uiState
    }.collectAsStateWithLifecycle()
    val cloudStreamCatalogKey = remember(cloudStreamUiState) { CloudStreamCatalog.revision() }

    LaunchedEffect(appContentGeneration, homeCatalogRefreshKey, serversUiState.revision, cloudStreamCatalogKey) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val enabledAddons = addonsUiState.addons.enabledAddons()
        if (enabledAddons.isWaitingForFirstEnabledManifest()) return@LaunchedEffect
        HomeCatalogSettingsRepository.syncCatalogs(enabledAddons)
        HomeRepository.refresh(enabledAddons)
    }

    fun activateTab(tab: AppScreenTab) {
        val destination = if (tab == AppScreenTab.LiveTv && !showLiveTvInNavigation) {
            AppScreenTab.Home
        } else {
            tab
        }
        if (useNativeNavigation && onActivate != null) {
            onActivate(destination)
        } else {
            selectedTab = destination
        }
    }

    fun handleRootTabClick(tab: AppScreenTab) {
        if (selectedTab != tab) {
            activateTab(tab)
            return
        }

        when (tab) {
            AppScreenTab.Home -> homeScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.Search -> {
                searchFocusRequestCount++
                searchScrollToTopRequests.tryEmit(Unit)
            }
            AppScreenTab.Library -> libraryScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.LiveTv -> liveTvScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.Settings -> settingsRootActionRequests.tryEmit(Unit)
        }
    }

    LaunchedEffect(showLiveTvInNavigation, selectedTab) {
        if (!showLiveTvInNavigation && selectedTab == AppScreenTab.LiveTv) {
            activateTab(AppScreenTab.Home)
        }
    }

    LaunchedEffect(
        liquidGlassNativeTabBarSupported,
        liquidGlassNativeTabBarEnabled,
        useNativeNavigation,
        onActivate,
        initialTab,
        currentRoute,
        showLiveTvInNavigation,
    ) {
        NativeTabBridge.requestedTabs.collectLatest { requestedTab ->
            val requestedAppTab = requestedTab.toAppScreenTab()
            if (requestedAppTab == AppScreenTab.LiveTv && !showLiveTvInNavigation) {
                return@collectLatest
            }
            if (
                useNativeNavigation &&
                currentRoute is TabsRoute &&
                requestedAppTab == selectedTab
            ) {
                handleRootTabClick(requestedAppTab)
            } else if (
                !useNativeNavigation &&
                liquidGlassNativeTabBarSupported &&
                liquidGlassNativeTabBarEnabled
            ) {
                handleRootTabClick(requestedAppTab)
            }
        }
    }

    LaunchedEffect(
        nativeTabHomeTitle,
        nativeTabSearchTitle,
        nativeTabLibraryTitle,
        nativeTabProfileTitle,
        nativeSwitchProfileTitle,
        nativeAddProfileTitle,
        onTabTitles,
    ) {
        NativeTabBridge.publishTabTitles(
            home = nativeTabHomeTitle,
            search = nativeTabSearchTitle,
            library = nativeTabLibraryTitle,
            profile = nativeTabProfileTitle,
        )
        onTabTitles?.invoke(
            nativeTabHomeTitle,
            nativeTabSearchTitle,
            nativeTabLibraryTitle,
            nativeTabProfileTitle,
            nativeSwitchProfileTitle,
            nativeAddProfileTitle,
        )
    }

    LaunchedEffect(initialTab) {
        snapshotFlow { selectedTab }.collectLatest { tab ->
            NativeTabBridge.publishSelectedTab(tab.toNativeNavigationTab())
            if (tab != AppScreenTab.Search) {
                searchFocusRequestCount = 0
            }
        }
    }

    var profileSwitchLoading by remember { mutableStateOf(false) }

    val rootContentReady = !ownsAppRuntime || (initialHomeReady && !profileSwitchLoading)
    val launchOverlayVisible = ownsAppRuntime && showLaunchOverlay && !rootContentReady
    val launchOverlayState = remember(ownsAppRuntime, showLaunchOverlay) {
        MutableTransitionState(
            launchOverlayVisible,
        )
    }
    launchOverlayState.targetState = launchOverlayVisible

    LaunchedEffect(
        rootContentReady,
        ownsAppRuntime,
        onRootContentReady,
    ) {
        if (ownsAppRuntime) {
            onRootContentReady?.invoke(rootContentReady)
        }
    }

    LaunchedEffect(
        currentRoute,
        liquidGlassNativeTabBarSupported,
        liquidGlassNativeTabBarEnabled,
        initialHomeReady,
        profileSwitchLoading,
        useNativeNavigation,
    ) {
        val visible = !useNativeNavigation &&
            liquidGlassNativeTabBarSupported &&
            liquidGlassNativeTabBarEnabled &&
            initialHomeReady &&
            !profileSwitchLoading &&
            currentRoute is TabsRoute
        NativeTabBridge.publishTabBarVisible(visible)
    }

    DisposableEffect(Unit) {
        onDispose {
            NativeTabBridge.publishTabBarVisible(false)
        }
    }

    LaunchedEffect(appContentGeneration) {
        if (!ownsAppRuntime) return@LaunchedEffect
        StartupTrace.mark("MainAppContent first frame")
        if (initialRoute != TabsRoute || initialTab != AppScreenTab.Home) {
            // Opened on another screen (link, notification): nothing to wait for on the home.
            StartupSplash.release("initial route")
        }
        NetworkStatusRepository.ensureStarted()
        // The release notifications refresh calls addons and TMDB: it waits for the home to show its
        // first content (at most 5 s, 10 s on the slower TV boxes), so it does not compete with the
        // catalogs and posters. The startup splash waits for the same moment.
        val homeWaitMs = if (com.nuvio.app.tv.TvAppRuntime.isTvApp) 10_000L else 5_000L
        kotlinx.coroutines.withTimeoutOrNull(homeWaitMs) {
            snapshotFlow { initialHomeReady }.first { it }
        }
        initialHomeReady = true
        StartupSplash.release("home wait over")
        kotlinx.coroutines.delay(HOME_SECONDARY_WORK_DELAY_MS)
        StartupTrace.mark("Release notifications refresh started")
        EpisodeReleaseNotificationsRepository.refreshAsync()
    }

    LaunchedEffect(networkStatusUiState.condition) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val condition = networkStatusUiState.condition
        if (!networkToastBaselineReady) {
            networkToastBaselineReady = true
            lastNetworkToastCondition = condition.name
            return@LaunchedEffect
        }

        val previousConditionName = lastNetworkToastCondition
        if (previousConditionName == condition.name) return@LaunchedEffect

        when (condition) {
            NetworkCondition.NoInternet -> {
                NuvioToastController.show(getString(Res.string.network_no_internet_connection))
            }

            NetworkCondition.ServersUnreachable -> {
                NuvioToastController.show(getString(Res.string.network_cannot_reach_servers))
            }

            NetworkCondition.Online -> {
                if (
                    previousConditionName == NetworkCondition.NoInternet.name ||
                    previousConditionName == NetworkCondition.ServersUnreachable.name
                ) {
                    MemberAccessRepository.refresh()
                    NuvioToastController.show(getString(Res.string.network_back_online))
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }

        lastNetworkToastCondition = condition.name
    }

    LaunchedEffect(
        networkStatusUiState.condition,
        (authState as? AuthState.Authenticated)?.userId,
        profileState.activeProfile?.profileIndex,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        when (networkStatusUiState.condition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> watchSourceReconnectPending = true

            NetworkCondition.Online -> {
                if (!watchSourceReconnectPending) return@LaunchedEffect

                val profileId = profileState.activeProfile?.profileIndex
                    ?: ProfileRepository.activeProfileId
                val authenticatedState = authState as? AuthState.Authenticated
                if (authenticatedState != null && !authenticatedState.isAnonymous) {
                    SyncManager.requestForegroundPull(profileId = profileId)
                    watchSourceReconnectPending = false
                } else {
                    val result = WatchProgressSourceCoordinator.refreshActiveSource(
                        profileId = profileId,
                        force = true,
                    )
                    if (result.succeeded) {
                        watchSourceReconnectPending = false
                    }
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    LaunchedEffect(
        initialHomeReady,
        offlineLaunchRouteHandled,
        networkStatusUiState.condition,
        downloadsUiState.completedItems,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        if (!initialHomeReady || offlineLaunchRouteHandled) return@LaunchedEffect

        when (networkStatusUiState.condition) {
            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> return@LaunchedEffect

            NetworkCondition.Online -> {
                offlineLaunchRouteHandled = true
            }

            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                offlineLaunchRouteHandled = true
                val hasPlayableDownload = downloadsUiState.completedItems.any {
                    DownloadsRepository.playableLocalFileUri(it) != null
                }
                if (hasPlayableDownload) {
                    activateTab(AppScreenTab.Library)
                    navController.navigate(DownloadsRoute(downloadsTitle)) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(authState, profileState.activeProfile?.profileIndex) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val authenticatedState = authState as? AuthState.Authenticated
        val activeProfileId = profileState.activeProfile?.profileIndex
        val syncProfileId = activeProfileId?.takeIf {
            authenticatedState != null && !authenticatedState.isAnonymous
        }
        syncProfileId?.let(SyncManager::pullAllForProfile)
        try {
            AppForegroundMonitor.events().collect { visibility ->
                when (visibility) {
                    AppVisibility.Foreground -> {
                        UsenetRepository.onAppForegrounded()
                        NetworkStatusRepository.requestForegroundRefresh()
                        DeviceSessionRegistration.registerIfAuthenticated()
                        MemberAccessRepository.refreshIfStale()
                        if (syncProfileId != null) {
                            SyncManager.startPeriodicNuvioSyncPull(syncProfileId)
                            SyncManager.requestForegroundPull(syncProfileId)
                        } else {
                            SyncManager.stopPeriodicNuvioSyncPull()
                        }
                    }
                    AppVisibility.Background -> {
                        // The engine stops unless a session plays; a player in the background keeps it.
                        UsenetRepository.onAppBackgrounded()
                        SyncManager.stopPeriodicNuvioSyncPull()
                    }
                }
            }
        } finally {
            SyncManager.stopPeriodicNuvioSyncPull()
        }
    }
    var resumePromptItem by remember { mutableStateOf<ContinueWatchingItem?>(null) }
    var lastExternalPlayerLaunch by remember { mutableStateOf<PlayerLaunch?>(null) }
    val activePlaybackProfileId = profileState.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    val launchExternalPlayer = rememberExternalPlayerLauncher { result ->
        // Back from the external player: nothing plays its Usenet session any more.
        UsenetPlayback.release(lastExternalPlayerLaunch?.sourceUrl)
        if (result != null) {
            val fallbackSession = lastExternalPlayerLaunch?.externalPlaybackSession()
            val privateLaunch = lastExternalPlayerLaunch?.takeIf { it.privateViewing }
            coroutineScope.launch {
                recordExternalPlaybackProgress(result, fallbackSession, privateLaunch)
                result.callbackId?.let(infusePlaybackCallbacks::consume)
            }
        }
    }
    val continueWatchingPreferencesUiState by remember {
        StartupTrace.measure("ContinueWatchingPreferencesRepository.ensureLoaded") { ContinueWatchingPreferencesRepository.ensureLoaded() }
        ContinueWatchingPreferencesRepository.uiState
    }.collectAsStateWithLifecycle()

    LaunchedEffect(
        initialHomeReady,
        profileSwitchLoading,
        profileState.activeProfile?.profileIndex,
        continueWatchingPreferencesUiState.showResumePromptOnLaunch,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        if (!initialHomeReady || profileSwitchLoading) return@LaunchedEffect
        if (resumePromptItem != null) return@LaunchedEffect
        if (currentRoute is StreamRoute || currentRoute is PlayerRoute || currentRoute is PartyRoute) return@LaunchedEffect
        if (continueWatchingPreferencesUiState.showResumePromptOnLaunch) {
            resumePromptItem = ResumePromptRepository.consumeResumePrompt()
        }
    }

    LaunchedEffect(currentRoute) {
        val inPlaybackFlow = currentRoute is StreamRoute || currentRoute is PlayerRoute || currentRoute is PartyRoute
        if (inPlaybackFlow) {
            resumePromptItem = null
        }
    }

        LaunchedEffect(navController) {
            if (!ownsAppRuntime) return@LaunchedEffect
            AppDeepLinkRepository.pendingDeepLink.collectLatest { deepLink ->
                when (deepLink) {
                    is AppDeepLink.Meta -> {
                        activateTab(AppScreenTab.Home)
                        val routeTitle = runCatching {
                            MetaDetailsRepository.fetch(deepLink.type, deepLink.id)?.name
                        }.getOrNull().orEmpty().ifBlank { detailsFallbackTitle }
                        navController.navigate(
                            DetailRoute(
                                type = deepLink.type,
                                id = deepLink.id,
                                title = routeTitle,
                            )
                        ) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.AddonInstall -> {
                        activateTab(AppScreenTab.Settings)
                        navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) {
                            launchSingleTop = true
                        }
                        NuvioToastController.show(getString(Res.string.addons_modal_checking_title))
                        AddonRepository.initialize()
                        when (val result = AddonRepository.addAddon(deepLink.manifestUrl)) {
                            is AddAddonResult.Success -> {
                                NuvioToastController.show(
                                    getString(Res.string.addons_modal_success_message, result.manifest.name),
                                )
                            }

                            is AddAddonResult.Error -> {
                                NuvioToastController.show(result.message)
                            }
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    AppDeepLink.Downloads -> {
                        activateTab(AppScreenTab.Library)
                        navController.navigate(DownloadsRoute(downloadsTitle)) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    AppDeepLink.Sports, AppDeepLink.Recordings -> {
                        appGateController?.appReady?.first { it }
                        if (deepLink == AppDeepLink.Sports) {
                            LiveTvSectionRequests.requestSports()
                        } else {
                            LiveTvSectionRequests.requestRecordings()
                        }
                        activateTab(AppScreenTab.LiveTv)
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.Party -> {
                        appGateController?.appReady?.first { it }
                        navController.navigate(PartyRoute(code = deepLink.code, title = watchPartyTitle)) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.Search -> {
                        appGateController?.appReady?.first { it }
                        ExternalSearchLauncher.request(deepLink.query)
                        activateTab(AppScreenTab.Search)
                        val match = ExternalSearchLauncher.awaitExactMatch(deepLink.query)
                        // Opens the title only if the user is still looking at the results.
                        if (match != null && selectedTab == AppScreenTab.Search && navBackStack.lastOrNull() is TabsRoute) {
                            navController.openPreview(match)
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    // Needs the playback callbacks defined below: handled by its own collector.
                    is AppDeepLink.ContinueWatching -> Unit

                    null -> Unit
                }
            }
        }

        suspend fun openExternalPlayback(requestedLaunch: PlayerLaunch): Boolean {
            val launch = PrivatePlaybackRequests.applyTo(requestedLaunch)
            lastExternalPlayerLaunch = launch

            val bingeGroup = launch.bingeGroup
            if (bingeGroup != null && launch.parentMetaId.isNotBlank()) {
                BingeGroupCacheRepository.save(launch.parentMetaId, bingeGroup)
            }

            val baseRequest = launch.toExternalPlayerPlaybackRequest()
            val shouldForwardSubtitles = playerSettingsUiState.externalPlayerForwardSubtitles &&
                !playerSettingsUiState.preferredSubtitleLanguage.equals(SubtitleLanguageOption.NONE, ignoreCase = true)
            val shouldSendSkipSegments = playerSettingsUiState.externalPlayerSendSkipSegments
            if (shouldForwardSubtitles) {
                StreamsRepository.setOverlayVisible(true, getString(Res.string.streams_loading_subtitles))
            } else if (shouldSendSkipSegments) {
                StreamsRepository.setOverlayVisible(true, getString(Res.string.streams_loading_skip_segments))
            }
            val enrichedRequest = prepareExternalPlayerLaunch(
                request = baseRequest,
                type = launch.contentType ?: launch.parentMetaType,
                videoId = launch.videoId ?: launch.parentMetaId,
                contentId = launch.parentMetaId,
                forwardSubtitles = playerSettingsUiState.externalPlayerForwardSubtitles,
                sendSkipSegments = shouldSendSkipSegments,
                preferredLanguage = playerSettingsUiState.preferredSubtitleLanguage,
                secondaryLanguage = playerSettingsUiState.secondaryPreferredSubtitleLanguage,
                subtitleExtras = launch.subtitleExtras,
                onOverlayMessage = { message -> StreamsRepository.setOverlayVisible(true, message) },
            )
            StreamsRepository.setOverlayVisible(false)
            return when (
                val intentResult = ExternalPlayerPlatform.buildIntent(
                    request = enrichedRequest,
                    playerId = playerSettingsUiState.externalPlayerId,
                )
            ) {
                is ExternalPlayerIntentResult.Success -> {
                    val launched = launchExternalPlayer(intentResult)
                    if (!launched) {
                        NuvioToastController.show(externalPlayerFailedText)
                    }
                    launched
                }
                ExternalPlayerIntentResult.NotConfigured -> {
                    NuvioToastController.show(externalPlayerNotConfiguredText)
                    false
                }
                ExternalPlayerIntentResult.Failed -> {
                    NuvioToastController.show(externalPlayerFailedText)
                    false
                }
            }.also { launched ->
                // A Usenet session opened for a player that never started has no owner.
                if (!launched) UsenetPlayback.release(launch.sourceUrl)
            }
        }

        fun launchLocalPlayback(playerLaunch: PlayerLaunch, mode: DownloadPlaybackMode) {
            val external = when (mode) {
                DownloadPlaybackMode.ExternalPlayer -> true
                DownloadPlaybackMode.Internal -> false
                DownloadPlaybackMode.Default -> playerSettingsUiState.externalPlayerEnabled &&
                    CastPlatform.state.value !is CastSessionState.Connected
            }
            if (external) {
                coroutineScope.launch { openExternalPlayback(playerLaunch) }
                return
            }
            val launchId = PlayerLaunchStore.put(playerLaunch)
            navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
        }

        fun openDownloadedItem(
            item: DownloadItem,
            fromStart: Boolean = false,
            mode: DownloadPlaybackMode = DownloadPlaybackMode.Default,
        ) {
            val sourceUrl = DownloadsRepository.playableLocalFileUri(item) ?: run {
                NuvioToastController.show(downloadFileMissingText)
                return
            }
            val resumeEntry = item.videoId
                .takeIf { it.isNotBlank() && !fromStart }
                ?.let(WatchProgressRepository::progressForVideo)
                ?.takeIf { it.isResumable }

            val playerLaunch = PlayerLaunch(
                profileId = activePlaybackProfileId,
                title = item.title,
                sourceUrl = sourceUrl,
                sourceHeaders = emptyMap(),
                sourceResponseHeaders = emptyMap(),
                externalSubtitles = DownloadSubtitles.localSubtitles(sourceUrl),
                streamType = null,
                logo = item.logo,
                poster = item.poster,
                background = item.background,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                episodeTitle = item.episodeTitle,
                episodeThumbnail = item.episodeThumbnail,
                streamTitle = item.streamTitle,
                streamSubtitle = item.streamSubtitle,
                providerName = item.providerName,
                providerAddonId = item.providerAddonId,
                contentType = item.contentType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                parentMetaType = item.parentMetaType,
                initialPositionMs = resumeEntry?.lastPositionMs?.takeIf { it > 0L } ?: 0L,
                initialProgressFraction = resumeEntry?.progressFraction?.takeIf { it > 0f },
            )
            launchLocalPlayback(playerLaunch, mode)
        }

        // Files of the downloads folder that are not linked to a title: no progress, no lookups.
        fun openExternalVideoFile(file: ExternalVideoFile, mode: DownloadPlaybackMode) {
            val playerLaunch = PlayerLaunch(
                profileId = activePlaybackProfileId,
                title = file.displayName,
                sourceUrl = file.uri,
                externalSubtitles = file.subtitles,
                streamTitle = file.fileName,
                providerName = file.fileName,
                providerAddonId = LOCAL_FILE_PROVIDER_ID,
                contentType = "movie",
                parentMetaId = "$LOCAL_FILE_PROVIDER_ID:${file.uri.hashCode()}",
                parentMetaType = "movie",
                sourceFilename = file.fileName,
            )
            launchLocalPlayback(playerLaunch, mode)
        }

        LaunchedEffect(navController) {
            if (!ownsAppRuntime) return@LaunchedEffect
            DownloadsActionBridge.actions.collect { action ->
                when (action) {
                    is DownloadsAction.PlayDownload -> openDownloadedItem(action.item, action.fromStart, action.mode)
                    is DownloadsAction.PlayExternalFile -> openExternalVideoFile(action.file, action.mode)
                    is DownloadsAction.OpenDetails -> navController.navigate(
                        DetailRoute(
                            type = action.item.parentMetaType,
                            id = action.item.parentMetaId,
                            title = action.item.title,
                        ),
                    )
                }
            }
        }

        fun openExternalStreamUrl(url: String): Boolean {
            val opened = runCatching {
                uriHandler.openUri(url)
            }.isSuccess
            if (!opened) {
                NuvioToastController.show(failedOpenBrowserText)
            }
            return opened
        }

        suspend fun launchCloudLibraryFile(
            item: CloudLibraryItem,
            file: CloudLibraryFile,
            resumePositionMs: Long? = null,
            resumeProgressFraction: Float? = null,
            startFromBeginning: Boolean = false,
        ): Boolean {
            return when (
                val resolved = CloudLibraryRepository.resolvePlayback(
                    item = item,
                    file = file,
                )
            ) {
                is CloudLibraryPlaybackResult.Success -> {
                    val playbackTitle = resolved.filename
                        ?.takeIf { it.isNotBlank() }
                        ?: file.name.ifBlank { item.name }
                    val playerLaunch = PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = playbackTitle,
                        sourceUrl = resolved.url,
                        streamTitle = playbackTitle,
                        streamSubtitle = item.name.takeIf { it != playbackTitle },
                        providerName = item.providerName,
                        providerAddonId = "cloud:${item.providerId}",
                        poster = item.providerPosterUrl(),
                        contentType = CloudLibraryContentType,
                        videoId = item.playbackVideoId(file),
                        parentMetaId = item.stableKey,
                        parentMetaType = CloudLibraryContentType,
                        initialPositionMs = if (startFromBeginning) 0L else (resumePositionMs ?: 0L),
                        initialProgressFraction = if (startFromBeginning) null else resumeProgressFraction,
                    )
                    if (playerSettingsUiState.externalPlayerEnabled) {
                        openExternalPlayback(playerLaunch)
                        true
                    } else {
                        val launchId = PlayerLaunchStore.put(playerLaunch)
                        navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
                        true
                    }
                }

                else -> false
            }
        }

        fun launchPlaybackWithDownloadPreference(
            type: String,
            videoId: String,
            parentMetaId: String,
            parentMetaType: String,
            title: String,
            logo: String?,
            poster: String?,
            background: String?,
            seasonNumber: Int?,
            episodeNumber: Int?,
            episodeTitle: String?,
            episodeThumbnail: String?,
            pauseDescription: String?,
            resumePositionMs: Long?,
            resumeProgressFraction: Float?,
            manualSelection: Boolean,
            startFromBeginning: Boolean,
        ) {
            val targetResumePositionMs = if (startFromBeginning) 0L else (resumePositionMs ?: 0L)
            val targetResumeProgressFraction = if (startFromBeginning) null else resumeProgressFraction

            if (!manualSelection) {
                val downloadedItem = DownloadsRepository.findPlayableDownload(
                    parentMetaId = parentMetaId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    videoId = videoId,
                )
                val localSourceUrl = downloadedItem?.let(DownloadsRepository::playableLocalFileUri)
                if (!localSourceUrl.isNullOrBlank()) {
                    val playerLaunch = PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = title,
                        sourceUrl = localSourceUrl,
                        sourceHeaders = emptyMap(),
                        sourceResponseHeaders = emptyMap(),
                        externalSubtitles = DownloadSubtitles.localSubtitles(localSourceUrl),
                        logo = logo,
                        poster = poster,
                        background = background,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        episodeTitle = episodeTitle,
                        episodeThumbnail = episodeThumbnail,
                        streamTitle = downloadedItem.streamTitle.ifBlank { title },
                        streamSubtitle = downloadedItem.streamSubtitle,
                        pauseDescription = pauseDescription,
                        providerName = downloadedItem.providerName.ifBlank { downloadedProviderLabel },
                        providerAddonId = downloadedItem.providerAddonId,
                        contentType = type,
                        videoId = videoId,
                        parentMetaId = parentMetaId,
                        parentMetaType = parentMetaType,
                        initialPositionMs = targetResumePositionMs,
                        initialProgressFraction = targetResumeProgressFraction,
                    )
                    if (playerSettingsUiState.externalPlayerEnabled) {
                        coroutineScope.launch { openExternalPlayback(playerLaunch) }
                        return
                    }
                    val launchId = PlayerLaunchStore.put(playerLaunch)
                    navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
                    return
                }
            }

            if (!PlaybackAvailability.current().canStream(type, videoId)) {
                NuvioToastController.show(playbackUnavailableMessage)
                return
            }

            val streamLaunchId = StreamLaunchStore.put(
                StreamLaunch(
                    profileId = activePlaybackProfileId,
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = if (startFromBeginning) 0L else resumePositionMs,
                    resumeProgressFraction = targetResumeProgressFraction,
                    manualSelection = manualSelection,
                    startFromBeginning = startFromBeginning,
                ),
            )
            navController.navigate(
                StreamRoute(launchId = streamLaunchId, title = title),
            )
        }

        fun openPartyMedia(media: PartyMedia) {
            if (navController.currentRoute is PlayerRoute) navController.popBackStack()
            val resumePositionMs = PartyRepository.playback.value
                ?.takeIf { it.mediaKey == null || it.mediaKey == media.key }
                ?.let { PartySync.expectedPositionMs(it, PartyRepository.nowMs()) }
            launchPlaybackWithDownloadPreference(
                type = media.type,
                videoId = media.videoId ?: media.metaId,
                parentMetaId = media.metaId,
                parentMetaType = media.metaType,
                title = media.title,
                logo = media.logo,
                poster = media.poster,
                background = media.background,
                seasonNumber = media.season,
                episodeNumber = media.episode,
                episodeTitle = media.episodeTitle,
                episodeThumbnail = null,
                pauseDescription = null,
                resumePositionMs = resumePositionMs,
                resumeProgressFraction = null,
                manualSelection = true,
                startFromBeginning = resumePositionMs == null,
            )
        }

        fun openPostPlayRecommendation(target: PostPlayTarget) {
            // Leave the finished title: its player and the sources page below it.
            if (navController.currentRoute is PlayerRoute) navController.popBackStack()
            if (navController.currentRoute is StreamRoute) navController.popBackStack()
            postPlayNavigationLog.i { "Post-play ${target.type}/${target.id}: ${if (target.playNow) "play" else "details"}" }
            if (target.playNow) {
                launchPlaybackWithDownloadPreference(
                    type = target.type,
                    videoId = target.id,
                    parentMetaId = target.id,
                    parentMetaType = target.type,
                    title = target.title,
                    logo = target.logo,
                    poster = target.poster,
                    background = target.background,
                    seasonNumber = null,
                    episodeNumber = null,
                    episodeTitle = null,
                    episodeThumbnail = null,
                    pauseDescription = null,
                    resumePositionMs = null,
                    resumeProgressFraction = null,
                    manualSelection = false,
                    startFromBeginning = false,
                )
            } else {
                navController.navigate(DetailRoute(type = target.type, id = target.id, title = target.title))
            }
        }

        val onPlay: ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, resumePositionMs ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = null,
                    manualSelection = false,
                    startFromBeginning = false,
                )
            }

        val onPlayManually: ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, resumePositionMs ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = null,
                    manualSelection = true,
                    startFromBeginning = false,
                )
            }

        LaunchedEffect(Unit) {
            if (!ownsAppRuntime) return@LaunchedEffect
            PartyRepository.events.collect { event ->
                val message = when (event) {
                    is PartyEvent.MemberJoined -> getString(Res.string.party_member_joined, event.name)
                    is PartyEvent.MemberLeft -> getString(Res.string.party_member_left, event.name)
                    PartyEvent.Removed -> getString(Res.string.party_removed)
                    PartyEvent.Ended -> getString(Res.string.party_ended)
                    is PartyEvent.MediaChanged -> getString(Res.string.party_media_changed, event.media.title)
                    is PartyEvent.ControlChanged -> getString(
                        if (event.hostOnly) Res.string.party_control_host_only else Res.string.party_control_everyone,
                    )
                }
                NuvioToastController.show(message)
            }
        }

        val onCatalogClick: (HomeCatalogSection) -> Unit = { section ->
            val launchId = CatalogLaunchStore.put(
                CatalogLaunch(
                    title = section.title,
                    subtitle = section.subtitle,
                    target = section.target,
                ),
            )
            navController.navigate(
                CatalogRoute(
                    launchId = launchId,
                    title = section.title,
                    subtitle = section.subtitle,
                ),
            )
        }

        val librarySectionSubtitle = when (libraryUiState.sourceMode) {
            LibrarySourceMode.LOCAL -> stringResource(Res.string.compose_catalog_subtitle_library)
            LibrarySourceMode.TRAKT -> stringResource(Res.string.compose_catalog_subtitle_trakt_library)
            LibrarySourceMode.SIMKL -> stringResource(Res.string.compose_catalog_subtitle_simkl_library)
                                    LibrarySourceMode.MDBLIST -> stringResource(Res.string.library_mdblist_title)
                                    LibrarySourceMode.MAL -> stringResource(Res.string.library_mal_title)
        }

        val resolveLibrarySectionTitle = rememberLibrarySectionTitleResolver()

        val onLibrarySectionViewAllClick: (LibrarySection, LibrarySortOption) -> Unit = { section, sortOption ->
            val sectionTitle = resolveLibrarySectionTitle(section.type, section.displayTitle)
            val launchId = CatalogLaunchStore.put(
                CatalogLaunch(
                    title = sectionTitle,
                    subtitle = librarySectionSubtitle,
                    target = CatalogTarget.Library(
                        contentType = section.items.firstOrNull()?.type ?: "movie",
                        sectionType = section.type,
                        sortOption = sortOption,
                    ),
                ),
            )
            navController.navigate(
                CatalogRoute(
                    launchId = launchId,
                    title = sectionTitle,
                    subtitle = librarySectionSubtitle,
                ),
            )
        }

        fun canPlayContinueWatching(item: ContinueWatchingItem): Boolean =
            item.isCloudLibraryContinueWatchingItem() || playbackAvailability.canPlay(
                type = item.parentMetaType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
            )

        fun canSelectContinueWatchingStreams(item: ContinueWatchingItem): Boolean =
            !item.isCloudLibraryContinueWatchingItem() &&
                playbackAvailability.canStream(item.parentMetaType, item.videoId)

        val openContinueWatching: (ContinueWatchingItem, Boolean, Boolean) -> Unit = { item, manualSelection, startFromBeginning ->
            resumePromptItem = null
            if (item.isCloudLibraryContinueWatchingItem()) {
                coroutineScope.launch {
                    when (
                        val lookup = CloudLibraryRepository.findPlaybackTargetForProgressResult(
                            contentId = item.parentMetaId,
                            videoId = item.videoId,
                        )
                    ) {
                        is CloudLibraryPlaybackTargetLookupResult.Found -> {
                            val launched = launchCloudLibraryFile(
                                item = lookup.target.item,
                                file = lookup.target.file,
                                resumePositionMs = item.resumePositionMs,
                                resumeProgressFraction = item.resumeProgressFraction,
                                startFromBeginning = startFromBeginning,
                            )
                            if (!launched) {
                                NuvioToastController.show(cloudLibraryPlayFailedText)
                            }
                        }

                        CloudLibraryPlaybackTargetLookupResult.Disabled -> {
                            NuvioToastController.show(cloudLibraryPlayDisabledText)
                        }

                        is CloudLibraryPlaybackTargetLookupResult.NotConnected -> {
                            val providerName = lookup.providerName?.takeIf { it.isNotBlank() }
                            NuvioToastController.show(
                                providerName?.let { name ->
                                    getString(Res.string.cloud_library_play_provider_not_connected, name)
                                }
                                    ?: cloudLibraryPlayNotConnectedText,
                            )
                        }

                        CloudLibraryPlaybackTargetLookupResult.NotFound -> {
                            NuvioToastController.show(cloudLibraryPlayFailedText)
                        }
                    }
                }
            } else {
                launchPlaybackWithDownloadPreference(
                    type = item.parentMetaType,
                    videoId = item.videoId,
                    parentMetaId = item.parentMetaId,
                    parentMetaType = item.parentMetaType,
                    title = item.title,
                    logo = item.logo,
                    poster = item.poster,
                    background = item.background,
                    seasonNumber = item.seasonNumber,
                    episodeNumber = item.episodeNumber,
                    episodeTitle = item.episodeTitle,
                    episodeThumbnail = item.episodeThumbnail,
                    pauseDescription = item.pauseDescription,
                    resumePositionMs = item.resumePositionMs,
                    resumeProgressFraction = item.resumeProgressFraction,
                    manualSelection = manualSelection,
                    startFromBeginning = startFromBeginning,
                )
            }
        }

        val onContinueWatchingClick: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, false, false)
        }

        val onContinueWatchingStartFromBeginning: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, false, true)
        }

        val onContinueWatchingPlayManually: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, true, false)
        }

        val onContinueWatchingRemove: (ContinueWatchingItem) -> Unit = { item ->
            continueWatchingDisintegrationRequests.arm(continueWatchingItemKey(item))
            if (item.isNextUp) {
                ContinueWatchingPreferencesRepository.addDismissedNextUpKey(
                    nextUpDismissKey(
                        item.parentMetaId,
                        item.nextUpSeedSeasonNumber,
                        item.nextUpSeedEpisodeNumber,
                    ),
                )
            } else {
                WatchProgressRepository.removeProgress(contentId = item.parentMetaId)
            }
        }

        val onContinueWatchingMarkWatched: (ContinueWatchingItem) -> Unit = { item ->
            continueWatchingDisintegrationRequests.arm(continueWatchingItemKey(item))
            WatchingActions.markContinueWatchingWatched(item)
        }

        val onContinueWatchingLongPress: (ContinueWatchingItem) -> Unit = { item ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            val zoomAnchor = PosterZoomAnchorHolder.consume()
            selectedContinueWatchingZoomAnchor = zoomAnchor.takeUnless { TvAppRuntime.isTvApp }
            selectedContinueWatchingForActions = item
        }

        // Continue-watching entries opened from outside the app (Android TV launcher "Watch Next").
        LaunchedEffect(navController) {
            if (!ownsAppRuntime) return@LaunchedEffect
            val log = Logger.withTag("ContinueWatchingLink")
            AppDeepLinkRepository.pendingDeepLink
                .filterIsInstance<AppDeepLink.ContinueWatching>()
                .collectLatest { deepLink ->
                    appGateController?.appReady?.first { it }
                    AppDeepLinkRepository.markConsumed(deepLink)
                    val linkItem = deepLink.item
                    // The link may be old: prefer the saved progress of the same video.
                    val item = if (linkItem.isNextUp) {
                        linkItem
                    } else {
                        WatchProgressRepository.progressForVideo(
                            videoId = linkItem.videoId,
                            parentMetaId = linkItem.parentMetaId,
                            seasonNumber = linkItem.seasonNumber,
                            episodeNumber = linkItem.episodeNumber,
                        )
                            ?.takeIf { it.isResumable }
                            ?.toContinueWatchingItem()
                            ?.let { saved ->
                                saved.copy(
                                    logo = saved.logo ?: linkItem.logo,
                                    poster = saved.poster ?: linkItem.poster,
                                    background = saved.background ?: linkItem.background,
                                    imageUrl = saved.imageUrl ?: linkItem.imageUrl,
                                )
                            }
                            ?: linkItem
                    }
                    log.i {
                        "Opening ${item.parentMetaType} ${item.parentMetaId} (${item.videoId}) " +
                            "with action ${deepLink.action}, resume at ${item.resumePositionMs} ms"
                    }
                    when (deepLink.action) {
                        ContinueWatchingLaunchAction.Play -> onContinueWatchingClick(item)
                        ContinueWatchingLaunchAction.ChooseSource -> {
                            if (canSelectContinueWatchingStreams(item)) {
                                onContinueWatchingPlayManually(item)
                            } else {
                                log.w { "Source choice not available for ${item.videoId}, resuming instead" }
                                onContinueWatchingClick(item)
                            }
                        }
                        ContinueWatchingLaunchAction.Menu -> {
                            activateTab(AppScreenTab.Home)
                            selectedContinueWatchingZoomAnchor = null
                            selectedContinueWatchingForActions = item
                        }
                        ContinueWatchingLaunchAction.Details -> {
                            activateTab(AppScreenTab.Home)
                            navController.navigate(
                                DetailRoute(type = item.parentMetaType, id = item.parentMetaId, title = item.title),
                            ) {
                                launchSingleTop = true
                            }
                        }
                    }
                }
        }

        fun liveTvChannelLaunch(playableChannel: LiveTvChannel, privateViewing: Boolean = false) =
                    PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = playableChannel.name,
                        sourceUrl = playableChannel.streamUrl,
                        sourceHeaders = playableChannel.headers,
                        streamType = playableChannel.streamType,
                        logo = playableChannel.logoUrl,
                        streamTitle = playableChannel.name,
                        streamSubtitle = playableChannel.group,
                        providerName = "Live TV",
                        providerAddonId = "live-tv",
                        contentType = "live",
                        videoId = playableChannel.id,
                        parentMetaId = playableChannel.id,
                        parentMetaType = "live",
                        privateViewing = privateViewing,
                    )

        val onLiveTvChannelClick: (LiveTvChannel) -> Unit = { channel ->
            coroutineScope.launch {
                val playableChannel = runCatching {
                    LiveTvRepository.prepareForPlayback(channel)
                }.getOrDefault(channel)
                val launchId = PlayerLaunchStore.put(liveTvChannelLaunch(playableChannel))
                navController.navigate(PlayerRoute(launchId = launchId, title = playableChannel.name))
            }
        }

        // Channel menu: "Watch privately" (not saved as last watched, hidden from Discord).
        val onLiveTvChannelPrivateClick: (LiveTvChannel) -> Unit = { channel ->
            coroutineScope.launch {
                val playableChannel = runCatching {
                    LiveTvRepository.prepareForPlayback(channel)
                }.getOrDefault(channel)
                Logger.i("LiveTvChannelMenu") { "Private playback of ${playableChannel.name}" }
                val launchId = PlayerLaunchStore.put(liveTvChannelLaunch(playableChannel, privateViewing = true))
                navController.navigate(PlayerRoute(launchId = launchId, title = playableChannel.name))
            }
        }

        // Channel menu: "Open in external player". No subtitles, skip segments or progress for live channels.
        val onLiveTvChannelExternalClick: (LiveTvChannel) -> Unit = { channel ->
            coroutineScope.launch {
                val playableChannel = runCatching {
                    LiveTvRepository.prepareForPlayback(channel)
                }.getOrDefault(channel)
                lastExternalPlayerLaunch = null
                val request = ExternalPlayerPlaybackRequest(
                    sourceUrl = playableChannel.streamUrl,
                    title = playableChannel.name,
                    streamTitle = playableChannel.name,
                    sourceHeaders = playableChannel.headers,
                )
                when (val intentResult = ExternalPlayerPlatform.buildIntent(request, playerSettingsUiState.externalPlayerId)) {
                    is ExternalPlayerIntentResult.Success -> {
                        val launched = launchExternalPlayer(intentResult)
                        Logger.i("LiveTvChannelMenu") { "External player for ${playableChannel.name}: launched=$launched" }
                        if (!launched) NuvioToastController.show(externalPlayerFailedText)
                    }
                    ExternalPlayerIntentResult.NotConfigured -> NuvioToastController.show(externalPlayerNotConfiguredText)
                    ExternalPlayerIntentResult.Failed -> {
                        Logger.w("LiveTvChannelMenu") { "External player intent failed for ${playableChannel.name}" }
                        NuvioToastController.show(externalPlayerFailedText)
                    }
                }
            }
        }

        val onLiveTvSportsStreamsClick: (LiveTvSportsAddonEvent) -> Unit = { event ->
            launchPlaybackWithDownloadPreference(
                type = event.type,
                videoId = event.id,
                parentMetaId = event.id,
                parentMetaType = "live",
                title = event.name,
                logo = null,
                poster = event.poster,
                background = event.poster,
                seasonNumber = null,
                episodeNumber = null,
                episodeTitle = null,
                episodeThumbnail = null,
                pauseDescription = null,
                resumePositionMs = null,
                resumeProgressFraction = null,
                manualSelection = true,
                startFromBeginning = true,
            )
        }

        val onLiveTvSportsStreamPlay: (LiveTvSportsStreamPlayback) -> Unit = play@{ playback ->
            val event = playback.event
            val stream = playback.stream
            val sourceUrl = stream.playableDirectUrl ?: return@play
            val playerLaunch = PlayerLaunch(
                profileId = activePlaybackProfileId,
                title = event.name,
                sourceUrl = sourceUrl,
                sourceHeaders = sanitizePlaybackHeaders(stream.behaviorHints.proxyHeaders?.request),
                sourceResponseHeaders = sanitizePlaybackResponseHeaders(stream.behaviorHints.proxyHeaders?.response),
                externalSubtitles = stream.externalSubtitles,
                streamType = stream.streamType,
                poster = event.poster,
                background = event.poster,
                streamTitle = stream.streamLabel,
                streamSubtitle = stream.streamSubtitle,
                bingeGroup = stream.behaviorHints.bingeGroup,
                providerName = stream.addonName,
                providerAddonId = stream.addonId,
                contentType = event.type,
                videoId = event.id,
                parentMetaId = event.id,
                parentMetaType = "live",
                sourceFilename = stream.behaviorHints.filename,
                stream = stream,
            )
            val launchId = PlayerLaunchStore.put(playerLaunch)
            navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
        }

        val onLiveTvVodClick: (LiveTvVodPlayback) -> Unit = { vod ->
            val launchId = PlayerLaunchStore.put(
                PlayerLaunch(
                    profileId = activePlaybackProfileId,
                    title = vod.title,
                    sourceUrl = vod.streamUrl,
                    sourceHeaders = vod.headers,
                    streamType = vod.streamType,
                    poster = vod.posterUrl,
                    background = vod.episodeThumbnail ?: vod.posterUrl,
                    seasonNumber = vod.seasonNumber,
                    episodeNumber = vod.episodeNumber,
                    episodeTitle = vod.episodeTitle,
                    episodeThumbnail = vod.episodeThumbnail,
                    streamTitle = vod.episodeTitle ?: vod.title,
                    providerName = "Live TV",
                    providerAddonId = "live-tv",
                    contentType = "vod",
                    videoId = null,
                    parentMetaId = vod.id,
                    parentMetaType = "live",
                ),
            )
            navController.navigate(PlayerRoute(launchId = launchId))
        }

        AppUpdaterHost(
            controller = appUpdaterController,
            modifier = Modifier.fillMaxSize(),
            // Hidden while a video plays, shown again back on the other pages.
            suppressBanner = currentRoute is PlayerRoute || visiblePlayerEntries > 0,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.nuvio.colors.background),
            ) {
            // Before the tab actions: the TV home hero uses the same library action as the card menu.
            fun onPosterLibraryAction(posterActionTarget: PosterActionTarget, removesFromLibrary: Boolean) {
                val preview = posterActionTarget.preview
                val libraryItem = posterActionTarget.libraryItem
                    ?: preview.toLibraryItem(savedAtEpochMs = 0L)
                if (posterActionTarget.libraryItem != null) {
                    val animationKey = posterActionTarget.libraryListKey
                        ?.let { listKey -> librarySectionItemKey(listKey, libraryItem) }
                    // Anime tracker lists (library anime chips and "All") belong to their tracker whatever the source.
                    if (isRemoteLibrarySource || AnimeLibrarySources.forSection(posterActionTarget.libraryListKey) != null) {
                        coroutineScope.launch {
                            val listKey = posterActionTarget.libraryListKey
                            val removeMembership: suspend (Set<TrackingProviderId>) ->
                                TrackingMembershipApplyResult = { confirmedProviders ->
                                if (listKey.isNullOrBlank()) {
                                    val currentMembership = LibraryRepository.getMembershipSnapshot(libraryItem)
                                    LibraryRepository.applyMembershipChanges(
                                        item = libraryItem,
                                        desiredMembership = currentMembership.mapValues { false },
                                        confirmedRemovalProviders = confirmedProviders,
                                    )
                                } else {
                                    LibraryRepository.removeFromList(
                                        item = libraryItem,
                                        listKey = listKey,
                                        confirmedRemovalProviders = confirmedProviders,
                                    )
                                }
                            }
                            val removeMembershipWithAnimation:
                                suspend (Set<TrackingProviderId>) -> TrackingMembershipApplyResult =
                                { confirmedProviders ->
                                    val request = if (removesFromLibrary) {
                                        animationKey?.let(libraryDisintegrationRequests::arm)
                                    } else {
                                        null
                                    }
                                    try {
                                        removeMembership(confirmedProviders).also { result ->
                                            if (result.requiresRemovalConfirmation && request != null) {
                                                libraryDisintegrationRequests.cancel(request)
                                            }
                                        }
                                    } catch (error: Throwable) {
                                        request?.let(libraryDisintegrationRequests::cancel)
                                        throw error
                                    }
                                }
                            executeTrackingMembershipOperation(
                                operation = { removeMembershipWithAnimation(emptySet()) },
                                onSuccess = { result ->
                                    if (result.requiresRemovalConfirmation) {
                                        pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                            itemTitle = libraryItem.name,
                                            confirmations = result.requiredRemovalConfirmations,
                                            retry = removeMembershipWithAnimation,
                                            onApplied = {},
                                            onFailure = { error ->
                                                NuvioToastController.show(
                                                    error.message
                                                        ?: trackingListsUpdateFailedMessage,
                                                )
                                            },
                                        )
                                    }
                                },
                                onFailure = { error ->
                                    NuvioToastController.show(
                                        error.message ?: trackingListsUpdateFailedMessage,
                                    )
                                },
                            )
                        }
                    } else {
                        if (removesFromLibrary) {
                            animationKey?.let(libraryDisintegrationRequests::arm)
                        }
                        LibraryRepository.remove(libraryItem.id)
                    }
                } else {
                    // An anime with a connected anime tracker always gets the choice of services and lists.
                    val offersAnimeDestinations = hasAnimeLibraryDestinations(LibraryRepository.libraryListTabs(libraryItem))
                    if (!isRemoteLibrarySource && !offersAnimeDestinations) {
                        LibraryRepository.toggleLocalSaved(libraryItem)
                    } else {
                        pickerItem = libraryItem
                        pickerTitle = preview.name
                        pickerTabs = LibraryRepository.libraryListTabs(libraryItem)
                        pickerMembership = pickerTabs.associate { it.key to false }
                        pickerPending = true
                        pickerError = null
                        showLibraryListPicker = true
                        coroutineScope.launch {
                            runCatching {
                                val snapshot = LibraryRepository.getMembershipSnapshot(libraryItem)
                                val tabs = LibraryRepository.libraryListTabs(libraryItem)
                                pickerTabs = tabs
                                pickerMembership = libraryPickerInitialMembership(
                                    tabs = tabs,
                                    currentMembership = snapshot,
                                    rememberedDestinations = AnimeTrackingSettingsRepository.lastLibraryDestinations(),
                                    removedByUser = AnimeTrackingSettingsRepository.wasRemovedFromLibrary(libraryItem.id),
                                )
                            }.onFailure { error ->
                                pickerError = error.message ?: getString(Res.string.trakt_lists_load_failed)
                            }
                            pickerPending = false
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (selectedPosterActionTarget != null || selectedContinueWatchingZoomAnchor != null) {
                            Modifier.hazeSource(state = posterOverlayHazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(MaterialTheme.nuvio.colors.background),
            ) {
            SharedTransitionLayout {
                CompositionLocalProvider(
                    LocalPosterClickAnchor provides if (posterNavigationEnabled) posterNavigation::prepare else null,
                    LocalUseNativeNavigation provides useNativeNavigation,
                    LocalNativeNavigationBarHidden provides (currentRoute?.hidesNavigationBar == true),
                    LocalLibraryMembershipLookup provides libraryMembershipLookup,
                ) {
                NavDisplay(
                    backStack = navBackStack,
                    modifier = Modifier.fillMaxSize(),
                    onBack = { navController.popBackStack() },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                        routeDisposalDecorator,
                    ),
                    sharedTransitionScope = this@SharedTransitionLayout,
                    entryProvider = entryProvider<NavKey> {
                entry<TabsRoute> {
                    ShellTabsDestination(
                        selectedTab = selectedTab,
                        initialHomeReady = initialHomeReady,
                        rootRouteActive = currentRoute is TabsRoute,
                        useTabletFloatingTabBar = useTabletFloatingTabBar,
                        useNativeNavigation = useNativeNavigation,
                        useNativeTabBar = useNativeTabBar,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        liquidGlassNativeTabBarEnabled = liquidGlassNativeTabBarEnabled,
                        showLiveTvInNavigation = showLiveTvInNavigation,
                        requests = remember(
                            homeScrollToTopRequests,
                            searchScrollToTopRequests,
                            libraryScrollToTopRequests,
                            liveTvScrollToTopRequests,
                            settingsRootActionRequests,
                        ) {
                            AppTabRequests(
                                homeScrollToTopRequests = homeScrollToTopRequests,
                                searchScrollToTopRequests = searchScrollToTopRequests,
                                libraryScrollToTopRequests = libraryScrollToTopRequests,
                                liveTvScrollToTopRequests = liveTvScrollToTopRequests,
                                settingsRootActionRequests = settingsRootActionRequests,
                            )
                        },
                        state = remember(
                            searchListState,
                            appContentGeneration,
                            profileState.activeProfile?.profileIndex,
                            searchFocusRequestCount,
                            currentRoute is TabsRoute,
                            libraryDisintegrationRequests.current,
                            continueWatchingDisintegrationRequests.current,
                            requestedSettingsPageName,
                        ) {
                            AppTabState(
                                searchListState = searchListState,
                                homeContentGeneration = appContentGeneration,
                                profileId = profileState.activeProfile?.profileIndex,
                                searchFocusRequestCount = searchFocusRequestCount,
                                rootActionsEnabled = currentRoute is TabsRoute,
                                animateHomeCollectionGifs = currentRoute is TabsRoute,
                                libraryDisintegrationRequest = libraryDisintegrationRequests.current,
                                continueWatchingDisintegrationRequest = continueWatchingDisintegrationRequests.current,
                                requestedSettingsPageName = requestedSettingsPageName,
                            )
                        },
                        actions = { isTabletLayout ->
                            AppTabActions(
                                onCatalogClick = onCatalogClick,
                                onPosterClick = navController::openPreview,
                                onPosterLongClick = { meta ->
                                    openPosterActions(PosterActionTarget(preview = meta))
                                },
                                onPosterLibraryToggle = { meta ->
                                    // Same decision as the card menu entry ("remove" only from a local library).
                                    val saved = LibraryRepository.isSaved(meta.id, meta.type) ||
                                        isSavedToAnimeTracker(meta.id, meta.type)
                                    onPosterLibraryAction(PosterActionTarget(preview = meta), saved && !isRemoteLibrarySource)
                                },
                                onPosterPlay = { meta ->
                                    TvPendingDetailAction.requestPrimaryAction(meta.id)
                                    navController.navigate(DetailRoute(type = meta.type, id = meta.id, title = meta.name))
                                },
                                onPosterPlayLongClick = { meta ->
                                    openPosterActions(PosterActionTarget(preview = meta, heroPlay = true))
                                },
                                onLibraryPosterClick = { item ->
                                    navController.navigate(
                                        DetailRoute(type = item.type, id = item.id, title = item.name),
                                    )
                                },
                                onLibraryPosterLongClick = { item, section ->
                                    openPosterActions(
                                        PosterActionTarget(
                                            preview = item.toMetaPreview(),
                                            libraryItem = item,
                                            libraryListKey = section.type,
                                        ),
                                    )
                                },
                                onLibrarySectionViewAllClick = onLibrarySectionViewAllClick,
                                onCloudFilePlay = { item, file ->
                                    coroutineScope.launch {
                                        val resumeItem = WatchProgressRepository
                                            .progressForVideo(
                                                videoId = item.playbackVideoId(file),
                                                parentMetaId = item.id,
                                            )
                                            ?.takeIf { it.isResumable }
                                            ?.toContinueWatchingItem()
                                        if (
                                            !launchCloudLibraryFile(
                                                item = item,
                                                file = file,
                                                resumePositionMs = resumeItem?.resumePositionMs,
                                                resumeProgressFraction = resumeItem?.resumeProgressFraction,
                                            )
                                        ) {
                                            NuvioToastController.show(cloudLibraryPlayFailedText)
                                        }
                                    }
                                },
                                onConnectCloudClick = {
                                    if (useNativeNavigation && !isTabletLayout) {
                                        activateTab(AppScreenTab.Settings)
                                        navController.navigate(
                                            SettingsPageRoute(
                                                pageName = "Debrid",
                                                title = debridSettingsTitle,
                                            )
                                        )
                                    } else {
                                        requestedSettingsPageName = "Debrid"
                                        activateTab(AppScreenTab.Settings)
                                    }
                                },
                                onDownloadsClick = { navController.navigate(DownloadsRoute(downloadsTitle)) },
                                onCalendarClick = { navController.navigate(LibraryCalendarRoute(calendarTitle)) },
                                onContinueWatchingClick = onContinueWatchingClick,
                                onContinueWatchingLongPress = onContinueWatchingLongPress,
                                onLiveTvChannelClick = onLiveTvChannelClick,
                                onLiveTvChannelExternalClick = onLiveTvChannelExternalClick,
                                onLiveTvChannelPrivateClick = onLiveTvChannelPrivateClick,
                                onLiveTvVodClick = onLiveTvVodClick,
                                onLiveTvSportsStreamsClick = onLiveTvSportsStreamsClick,
                                onLiveTvSportsStreamPlay = onLiveTvSportsStreamPlay,
                                onSwitchProfile = onSwitchProfile,
                                onEditProfile = onEditProfile,
                                onSettingsPageClick = if (useNativeNavigation && !isTabletLayout) {
                                    { pageName, title ->
                                        navController.navigate(SettingsPageRoute(pageName, title))
                                    }
                                } else {
                                    null
                                },
                                onHomescreenSettingsClick = { navController.navigate(HomescreenSettingsRoute(homescreenSettingsTitle)) },
                                onMetaScreenSettingsClick = { navController.navigate(MetaScreenSettingsRoute(metaScreenSettingsTitle)) },
                                onContinueWatchingSettingsClick = { navController.navigate(ContinueWatchingSettingsRoute(continueWatchingSettingsTitle)) },
                                onAddonsSettingsClick = { navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) },
                                onPluginsSettingsClick = {
                                    if (AppFeaturePolicy.pluginsEnabled) {
                                        navController.navigate(PluginsSettingsRoute(pluginsSettingsTitle))
                                    }
                                },
                                onAccountSettingsClick = { navController.navigate(AccountSettingsRoute(accountSettingsTitle)) },
                                onSupportersContributorsSettingsClick = {
                                    if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                                        navController.navigate(SupportersContributorsSettingsRoute(supportersSettingsTitle))
                                    }
                                },
                                onLicensesAttributionsSettingsClick = {
                                    navController.navigate(LicensesAttributionsSettingsRoute(licensesSettingsTitle))
                                },
                                onCheckForUpdatesClick = if (AppFeaturePolicy.inAppUpdaterEnabled) {
                                    {
                                        appUpdaterController.checkForUpdates(
                                            force = true,
                                            showNoUpdateFeedback = true,
                                        )
                                    }
                                } else {
                                    null
                                },
                                onTestUpdateBannerClick = if (
                                    AppFeaturePolicy.inAppUpdaterEnabled && AppUpdaterPlatform.isDebugBuild
                                ) {
                                    appUpdaterController::showDebugTestUpdate
                                } else {
                                    null
                                },
                                onCollectionsSettingsClick = { navController.navigate(CollectionsRoute(collectionsTitle)) },
                                onWatchPartySettingsClick = { navController.navigate(PartyRoute(title = watchPartyTitle)) },
                                onFolderClick = { collectionId, folderId ->
                                    val folderTitle = CollectionRepository.collections.value
                                        .firstOrNull { it.id == collectionId }
                                        ?.folders
                                        ?.firstOrNull { it.id == folderId }
                                        ?.title
                                        .orEmpty()
                                    navController.navigate(
                                        FolderDetailRoute(
                                            collectionId = collectionId,
                                            folderId = folderId,
                                            title = folderTitle.ifBlank { collectionsTitle },
                                        )
                                    )
                                },
                                onRequestedSettingsPageConsumed = {
                                    requestedSettingsPageName = null
                                },
                                onInitialHomeContentRendered = {
                                    if (!initialHomeReady) StartupTrace.mark("Home first content rendered")
                                    StartupSplash.release("home content")
                                    initialHomeReady = true
                                },
                            )
                        },
                        onBack = {
                            if (selectedTab != AppScreenTab.Home) {
                                activateTab(AppScreenTab.Home)
                            } else {
                                showExitConfirmation = !showExitConfirmation
                            }
                        },
                        onTabSelected = ::handleRootTabClick,
                        onProfileSelected = { profile ->
                            if (profile.profileIndex != ProfileRepository.state.value.activeProfile?.profileIndex) {
                                profileSwitchLoading = true
                                NativeTabBridge.publishTabBarVisible(false)
                                activateTab(AppScreenTab.Home)
                                ProfileRepository.selectProfile(profile.profileIndex)
                                SyncManager.pullAllForProfile(profile.profileIndex)
                            }
                        },
                        onAddProfileRequested = onSwitchProfile,
                    )
                }
                entry<DetailRoute> { route ->
                    DetailsDestination(
                        route = route,
                        navController = navController,
                        onPlay = onPlay,
                        onPlayManually = onPlayManually,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                    )
                }
                entry<PersonDetailRoute> { route ->
                    PersonDestination(
                        route = route,
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                    )
                }
                entry<EntityBrowseRoute> { route ->
                    EntityDestination(route = route, navController = navController)
                }
                entry<StreamRoute> { route ->
                    StreamDestination(
                        route = route,
                        onLandscapeLoadingChanged = { visible ->
                            if (currentRoute == route) streamLandscapeLoadingVisible = visible
                        },
                        navController = navController,
                        p2pEnabled = p2pSettingsUiState.p2pEnabled,
                        openExternalPlayback = ::openExternalPlayback,
                        openExternalStreamUrl = ::openExternalStreamUrl,
                    )
                }
                entry<PlayerRoute>(
                    metadata = if (isIos) {
                        NavDisplay.transitionSpec {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        } + NavDisplay.popTransitionSpec {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        }
                    } else {
                        emptyMap()
                    },
                ) { route ->
                    if (!isIos) {
                        DisposableEffect(route) {
                            visiblePlayerEntries += 1
                            onDispose { visiblePlayerEntries -= 1 }
                        }
                    }
                    PlayerDestination(
                        route = route,
                        navController = navController,
                        externalPlayerId = playerSettingsUiState.externalPlayerId,
                        externalPlayerNotConfiguredText = externalPlayerNotConfiguredText,
                        externalPlayerFailedText = externalPlayerFailedText,
                        onExternalPlayerLaunch = { launch -> lastExternalPlayerLaunch = launch },
                        launchExternalPlayer = launchExternalPlayer,
                        openExternalStreamUrl = ::openExternalStreamUrl,
                        onOpenPartyMedia = ::openPartyMedia,
                        onOpenRecommendation = ::openPostPlayRecommendation,
                    )
                }
                entry<CatalogRoute> { route ->
                    CatalogDestination(
                        route = route,
                        navController = navController,
                        onPosterLongClick = openPosterActions,
                    )
                }
                entry<HomescreenSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        HomescreenSettingsScreen(onBack = onBack)
                    }
                }
                entry<MetaScreenSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        MetaScreenSettingsScreen(onBack = onBack)
                    }
                }
                entry<ContinueWatchingSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        ContinueWatchingSettingsScreen(onBack = onBack)
                    }
                }
                entry<SettingsPageRoute> { route ->
                    SettingsRootDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                        collectionsTitle = collectionsTitle,
                        onSwitchProfile = onSwitchProfile,
                        onEditProfile = onEditProfile,
                        onCheckForUpdates = if (AppFeaturePolicy.inAppUpdaterEnabled) {
                            { appUpdaterController.checkForUpdates(force = true, showNoUpdateFeedback = true) }
                        } else null,
                        onTestUpdateBanner = if (
                            AppFeaturePolicy.inAppUpdaterEnabled && AppUpdaterPlatform.isDebugBuild
                        ) appUpdaterController::showDebugTestUpdate else null,
                    )
                }
                entry<DownloadsRoute> { route ->
                    DownloadsDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                        onOpenDownload = { openDownloadedItem(it) },
                    )
                }
                entry<LibraryCalendarRoute> { route ->
                    val onBack = rememberGuardedPopBackStack(navController, route)
                    LibraryCalendarScreen(
                        onBack = onBack,
                        onOpenTitle = { type, id, title ->
                            navController.navigate(DetailRoute(type = type, id = id, title = title))
                        },
                    )
                }
                entry<DownloadShowRoute> { route ->
                    DownloadShowDestination(
                        route = route,
                        navController = navController,
                        onOpenDownload = { openDownloadedItem(it) },
                    )
                }
                entry<AddonsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        AddonsSettingsScreen(onBack = onBack)
                    }
                }
                if (AppFeaturePolicy.pluginsEnabled) {
                    entry<PluginsSettingsRoute> { route ->
                        SettingsDestination(route, navController) { onBack ->
                            PluginsSettingsScreen(onBack = onBack)
                        }
                    }
                }
                entry<PartyRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        PartyScreen(
                            initialCode = route.code,
                            onBack = onBack,
                            onWatch = ::openPartyMedia,
                        )
                    }
                }
                entry<AccountSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        AccountSettingsScreen(onBack = onBack)
                    }
                }
                entry<SupportersContributorsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                            SupportersContributorsSettingsScreen(onBack = onBack)
                        } else {
                            LaunchedEffect(Unit) { onBack() }
                        }
                    }
                }
                entry<LicensesAttributionsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        LicensesAttributionsSettingsScreen(onBack = onBack)
                    }
                }
                entry<CollectionsRoute> { route ->
                    CollectionsDestination(
                        route = route,
                        navController = navController,
                        newCollectionTitle = newCollectionTitle,
                    )
                }
                entry<CollectionEditorRoute> { route ->
                    CollectionEditorDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                    )
                }
                entry<CollectionEditorPageRoute> { route ->
                    CollectionEditorPageDestination(
                        route = route,
                        navController = navController,
                    )
                }
                entry<FolderDetailRoute> { route ->
                    FolderDestination(
                        route = route,
                        navController = navController,
                        onCatalogClick = onCatalogClick,
                    )
                }
                    }.let { provider ->
                        { key ->
                            routeDisposalDecorator.register(
                                key = key,
                                entry = if (posterNavigationEnabled) {
                                    posterNavigationEntry(key, provider(key), posterNavigation)
                                } else {
                                    provider(key)
                                },
                            )
                        }
                    },
                )
                }
            }
            }

            selectedPosterActionTarget?.let { posterActionTarget ->
                key(posterActionTarget) {
                    val preview = posterActionTarget.preview
                    val isSaved = LibraryRepository.isSaved(preview.id, preview.type) ||
                        isSavedToAnimeTracker(preview.id, preview.type)
                    val isWatched = WatchingState.isPosterWatched(
                        watchedKeys = watchedUiState.watchedKeys,
                        item = preview,
                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    )
                    val removesFromLibrary = isSaved &&
                        (posterActionTarget.libraryItem != null || !isRemoteLibrarySource)
                    val posterSubtitle = preview.releaseInfo
                        ?.takeIf { it.isNotBlank() }
                        ?.let { formatReleaseDateForDisplay(it) }
                        ?: preview.type.replaceFirstChar { char ->
                            if (char.isLowerCase()) char.titlecase() else char.toString()
                        }
                    val posterActions = listOf(
                            PosterZoomOverlayAction(
                                icon = if (isSaved) Icons.Default.DeleteOutline else Icons.Default.Add,
                                label = if (isSaved) {
                                    stringResource(Res.string.hero_remove_from_library)
                                } else {
                                    stringResource(Res.string.hero_add_to_library)
                                },
                                isDestructive = removesFromLibrary,
                                exitAnimation = if (removesFromLibrary && !isRemoteLibrarySource) {
                                    PosterZoomOverlayExitAnimation.DISINTEGRATE
                                } else {
                                    PosterZoomOverlayExitAnimation.COLLAPSE
                                },
                                onSelected = { onPosterLibraryAction(posterActionTarget, removesFromLibrary) },
                            ),
                            PosterZoomOverlayAction(
                                icon = if (isWatched) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                                label = if (isWatched) {
                                    stringResource(Res.string.hero_mark_unwatched)
                                } else {
                                    stringResource(Res.string.hero_mark_watched)
                                },
                                onSelected = {
                                    coroutineScope.launch {
                                        WatchingActions.togglePosterWatched(preview)
                                    }
                                },
                            ),
                        )
                    val dismissPosterActions = {
                        selectedPosterActionTarget = null
                        selectedPosterAnchor = null
                    }
                    // Play button of the TV hero: the play options come first.
                    val heroPlayActions = if (posterActionTarget.heroPlay) {
                        val openForPlay = { manual: Boolean ->
                            TvPendingDetailAction.requestPrimaryAction(preview.id, manual = manual)
                            navController.navigate(DetailRoute(type = preview.type, id = preview.id, title = preview.name))
                        }
                        listOf(
                            PosterZoomOverlayAction(
                                icon = Icons.Default.PlayArrow,
                                label = stringResource(Res.string.action_play),
                                onSelected = { openForPlay(false) },
                            ),
                            PosterZoomOverlayAction(
                                icon = Icons.Default.Tune,
                                label = stringResource(Res.string.play_manually),
                                onSelected = { openForPlay(true) },
                            ),
                        )
                    } else {
                        emptyList()
                    }
                    val shownOnTv = TvPosterMenuHook(
                        title = preview.name,
                        subtitle = posterSubtitle,
                        imageUrl = preview.poster,
                        actions = heroPlayActions + tvMetaShortcutActions(
                            type = preview.type,
                            id = preview.id,
                            includeDetails = true,
                            onOpenDetails = {
                                navController.navigate(DetailRoute(type = preview.type, id = preview.id, title = preview.name))
                            },
                        ) + posterActions,
                        onDismiss = dismissPosterActions,
                    )
                    if (!shownOnTv) {
                        NuvioPosterZoomActionOverlay(
                            imageUrl = selectedPosterAnchor?.imageUrl ?: preview.poster,
                            title = preview.name,
                            subtitle = posterSubtitle,
                            isWatched = isWatched,
                            isInLibrary = posterActionTarget.libraryItem == null &&
                                libraryMembershipLookup.contains(preview.id, preview.type),
                            anchor = selectedPosterAnchor,
                            actions = posterActions,
                            hazeState = posterOverlayHazeState,
                            onDismissed = dismissPosterActions,
                        )
                    }
                }
            }

            // TV: continue-watching card options (the phone shows a zoom overlay or a sheet).
            selectedContinueWatchingForActions
                ?.takeIf { TvAppRuntime.isTvApp && selectedContinueWatchingZoomAnchor == null }
                ?.let { item ->
                    key(item.videoId) {
                        val cwPreview = MetaPreview(
                            id = item.parentMetaId,
                            type = item.parentMetaType,
                            name = item.title,
                            poster = item.poster,
                        )
                        val cwSaved = LibraryRepository.isSaved(item.parentMetaId, item.parentMetaType)
                        val cwRemovesFromLibrary = cwSaved && !isRemoteLibrarySource
                        val openCwDetails = {
                            navController.navigate(
                                DetailRoute(type = item.parentMetaType, id = item.parentMetaId, title = item.title),
                            )
                        }
                        val canPlayItem = canPlayContinueWatching(item)
                        val resumes = !item.isNextUp && item.progressFraction > 0f
                        TvPosterMenuHook(
                            title = item.title,
                            subtitle = localizedContinueWatchingSubtitle(item),
                            imageUrl = item.poster ?: item.imageUrl,
                            actions = buildList {
                                if (canPlayItem) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.PlayArrow,
                                            label = stringResource(if (resumes) Res.string.action_resume else Res.string.action_play),
                                            onSelected = { onContinueWatchingClick(item) },
                                        ),
                                    )
                                }
                                if (!item.isCloudLibraryContinueWatchingItem()) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Info,
                                            label = stringResource(Res.string.cw_action_go_to_details),
                                            onSelected = openCwDetails,
                                        ),
                                    )
                                }
                                if (resumes && canPlayItem) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Replay,
                                            label = stringResource(Res.string.cw_action_start_from_beginning),
                                            onSelected = { onContinueWatchingStartFromBeginning(item) },
                                        ),
                                    )
                                }
                                // On TV the source choice is always offered, not only with autoplay.
                                if (canSelectContinueWatchingStreams(item)) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Tune,
                                            label = stringResource(Res.string.play_manually),
                                            onSelected = { onContinueWatchingPlayManually(item) },
                                        ),
                                    )
                                }
                                // "Watch a random episode" of the series (the details shortcut is above).
                                addAll(
                                    tvMetaShortcutActions(
                                        type = item.parentMetaType,
                                        id = item.parentMetaId,
                                        includeDetails = false,
                                        onOpenDetails = openCwDetails,
                                    ),
                                )
                                if (!item.isReleaseAlert) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.CheckCircleOutline,
                                            label = stringResource(Res.string.hero_mark_watched),
                                            onSelected = {
                                                // Held before marking: the card must not leave the row
                                                // before the next episode replaces it.
                                                ContinueWatchingHandoff.hold(item)
                                                coroutineScope.launch {
                                                    val hasNextEpisode = WatchingActions.markContinueWatchingItemWatched(item)
                                                    if (!hasNextEpisode) ContinueWatchingHandoff.release(item)
                                                }
                                            },
                                        ),
                                    )
                                }
                                if (!item.isCloudLibraryContinueWatchingItem()) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = if (cwSaved) Icons.Default.BookmarkRemove else Icons.Default.BookmarkAdd,
                                            label = if (cwSaved) {
                                                stringResource(Res.string.hero_remove_from_library)
                                            } else {
                                                stringResource(Res.string.hero_add_to_library)
                                            },
                                            onSelected = {
                                                onPosterLibraryAction(PosterActionTarget(cwPreview), cwRemovesFromLibrary)
                                            },
                                        ),
                                    )
                                }
                                add(
                                    PosterZoomOverlayAction(
                                        icon = Icons.Default.DeleteOutline,
                                        label = stringResource(Res.string.tv_cw_remove_from_row),
                                        isDestructive = true,
                                        onSelected = { onContinueWatchingRemove(item) },
                                    ),
                                )
                            },
                            onDismiss = { selectedContinueWatchingForActions = null },
                        )
                    }
                }

            selectedContinueWatchingForActions?.let { item ->
                selectedContinueWatchingZoomAnchor?.let { anchor ->
                    key(item.videoId, anchor) {
                        val showManualPlayOption = StreamAutoPlayPolicy.isEffectivelyEnabled(playerSettingsUiState) && canSelectContinueWatchingStreams(item)
                        val showDetailsOption = !item.isCloudLibraryContinueWatchingItem()
                        NuvioPosterZoomActionOverlay(
                            imageUrl = cloudLibraryDisplayArtworkUrl(anchor.imageUrl ?: item.poster ?: item.imageUrl),
                            title = item.title,
                            subtitle = localizedContinueWatchingSubtitle(item),
                            blurred = item.shouldBlurContinueWatchingArtwork(
                                blurUnwatchedEpisodes = continueWatchingPreferencesUiState.blurNextUp,
                                useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                                artworkUrl = anchor.imageUrl ?: item.poster ?: item.imageUrl,
                            ),
                            depthSurface = NuvioCardDepthSurface.ContinueWatching,
                            anchor = anchor,
                            actions = buildList {
                                if (showDetailsOption) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Info,
                                            label = stringResource(Res.string.cw_action_go_to_details),
                                            onSelected = {
                                                navController.navigate(
                                                    DetailRoute(
                                                        type = item.parentMetaType,
                                                        id = item.parentMetaId,
                                                        title = item.title,
                                                    ),
                                                )
                                            },
                                        ),
                                    )
                                }
                                if (showManualPlayOption) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.PlayArrow,
                                            label = stringResource(Res.string.play_manually),
                                            onSelected = { onContinueWatchingPlayManually(item) },
                                        ),
                                    )
                                }
                                if (!item.isNextUp && canPlayContinueWatching(item)) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Replay,
                                            label = stringResource(Res.string.cw_action_start_from_beginning),
                                            onSelected = { onContinueWatchingStartFromBeginning(item) },
                                        ),
                                    )
                                }
                                if (item.canMarkWatched()) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.CheckCircle,
                                            label = stringResource(Res.string.hero_mark_watched),
                                            onSelected = { onContinueWatchingMarkWatched(item) },
                                        ),
                                    )
                                }
                                add(
                                    PosterZoomOverlayAction(
                                        icon = Icons.Default.DeleteOutline,
                                        label = stringResource(Res.string.cw_action_remove),
                                        isDestructive = true,
                                        onSelected = { onContinueWatchingRemove(item) },
                                    ),
                                )
                            },
                            hazeState = posterOverlayHazeState,
                            onDismissed = {
                                selectedContinueWatchingForActions = null
                                selectedContinueWatchingZoomAnchor = null
                            },
                        )
                    }
                }
            }

            NuvioContinueWatchingActionSheet(
                item = selectedContinueWatchingForActions.takeIf {
                    selectedContinueWatchingZoomAnchor == null && !TvAppRuntime.isTvApp
                },
                showManualPlayOption = StreamAutoPlayPolicy.isEffectivelyEnabled(playerSettingsUiState) &&
                    selectedContinueWatchingForActions?.let(::canSelectContinueWatchingStreams) == true,
                showDetailsOption = selectedContinueWatchingForActions?.isCloudLibraryContinueWatchingItem() != true,
                onDismiss = { selectedContinueWatchingForActions = null },
                onOpenDetails = {
                    selectedContinueWatchingForActions?.let { item ->
                        navController.navigate(
                            DetailRoute(
                                type = item.parentMetaType,
                                id = item.parentMetaId,
                                title = item.title,
                            ),
                        )
                    }
                },
                onStartFromBeginning = selectedContinueWatchingForActions
                    ?.takeIf { !it.isNextUp && canPlayContinueWatching(it) }
                    ?.let { item -> { onContinueWatchingStartFromBeginning(item) } },
                onPlayManually = selectedContinueWatchingForActions
                    ?.let { item -> { onContinueWatchingPlayManually(item) } },
                onMarkWatched = selectedContinueWatchingForActions
                    ?.takeIf { it.canMarkWatched() }
                    ?.let { item -> { onContinueWatchingMarkWatched(item) } },
                onRemove = {
                    selectedContinueWatchingForActions?.let(onContinueWatchingRemove)
                },
            )

            TrackingListPickerDialog(
                visible = showLibraryListPicker,
                title = pickerTitle,
                tabs = pickerTabs,
                membership = pickerMembership,
                isPending = pickerPending,
                errorMessage = pickerError,
                onToggle = { listKey ->
                    pickerMembership = toggleTrackingLibraryMembership(
                        tabs = pickerTabs,
                        membership = pickerMembership,
                        key = listKey,
                    )
                },
                onDismiss = {
                    if (!pickerPending) {
                        showLibraryListPicker = false
                        pickerItem = null
                        pickerError = null
                    }
                },
                onSave = {
                    val item = pickerItem ?: return@TrackingListPickerDialog
                    coroutineScope.launch {
                        pickerPending = true
                        pickerError = null
                        val desiredMembership = pickerMembership.toMap()
                        val applyMembership: suspend (Set<TrackingProviderId>) ->
                            TrackingMembershipApplyResult = { confirmedProviders ->
                            LibraryRepository.applyMembershipChanges(
                                item = item,
                                desiredMembership = desiredMembership,
                                confirmedRemovalProviders = confirmedProviders,
                            )
                        }
                        val completeMembershipUpdate: suspend (TrackingMembershipApplyResult) -> Unit = { result ->
                            animeLibraryDestinationsToRemember(pickerTabs, desiredMembership)
                                ?.let { destinations -> AnimeTrackingSettingsRepository.onLibraryDestinationsSaved(item.id, destinations) }
                            showTrackingMembershipRewriteFeedback(result)
                            showLibraryListPicker = false
                            pickerItem = null
                            pickerError = null
                        }
                        executeTrackingMembershipOperation(
                            operation = { applyMembership(emptySet()) },
                            onSuccess = { result ->
                                if (result.requiresRemovalConfirmation) {
                                    pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                        itemTitle = item.name,
                                        confirmations = result.requiredRemovalConfirmations,
                                        retry = applyMembership,
                                        onApplied = completeMembershipUpdate,
                                        onFailure = { error ->
                                            pickerError = error.message ?: trackingListsUpdateFailedMessage
                                        },
                                    )
                                } else {
                                    completeMembershipUpdate(result)
                                }
                            },
                            onFailure = { error ->
                                pickerError = error.message ?: trackingListsUpdateFailedMessage
                            },
                        )
                        pickerPending = false
                    }
                },
            )

            TrackingMembershipRemovalConfirmationHost(
                pending = pendingTrackingRemoval,
                onPendingChange = { pendingTrackingRemoval = it },
            )

            NuvioStatusModal(
                title = stringResource(Res.string.app_exit_title),
                message = stringResource(Res.string.app_exit_message),
                isVisible = showExitConfirmation,
                confirmText = stringResource(Res.string.action_yes),
                dismissText = stringResource(Res.string.action_no),
                onConfirm = {
                    showExitConfirmation = false
                    platformExitApp()
                },
                onDismiss = {
                    showExitConfirmation = false
                },
            )

            androidx.compose.animation.AnimatedVisibility(
                visibleState = launchOverlayState,
                enter = fadeIn(),
                exit = fadeOut(androidx.compose.animation.core.tween(400)),
            ) {
                AppLaunchOverlay(
                    profile = launchOverlayProfile,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (profileSwitchLoading) {
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(1200)
                    profileSwitchLoading = false
                }
            }

            NuvioFloatingPrompt(
                visible = resumePromptItem != null,
                imageUrl = resumePromptItem?.poster ?: resumePromptItem?.imageUrl,
                title = resumePromptItem?.title.orEmpty(),
                subtitle = resumePromptItem?.let { localizedContinueWatchingSubtitle(it) }.orEmpty(),
                progressFraction = resumePromptItem?.progressFraction ?: 0f,
                actionLabel = stringResource(Res.string.resume_prompt_action),
                onAction = {
                    val item = resumePromptItem ?: return@NuvioFloatingPrompt
                    resumePromptItem = null
                    openContinueWatching(item, false, false)
                },
                onDismiss = { resumePromptItem = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(15f),
            )

            NuvioToastHost(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(20f),
            )

            }
        }
}

/** Delay after the first home content before secondary network work starts. */
private const val HOME_SECONDARY_WORK_DELAY_MS = 2_000L
