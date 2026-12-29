package com.nuvio.app

import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import android.os.SystemClock
import com.nuvio.app.core.network.SupabaseProvider
import com.nuvio.app.core.logging.StartupSplash
import android.content.Intent
import android.content.res.Configuration
import com.nuvio.app.features.audiosync.AudioSyncFallback
import com.nuvio.app.features.autosync.AutoSyncPreferencesAndroid
import android.os.Bundle
import androidx.activity.compose.setContent

import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.nuvio.app.core.auth.AuthStorage
import com.nuvio.app.core.network.ServerConfigurationStorage
import com.nuvio.app.core.diagnostics.SentryInitializer
import com.nuvio.app.core.deeplink.handleAppUrl
import com.nuvio.app.core.storage.PlatformLocalAccountDataCleaner
import com.nuvio.app.core.sync.SyncClientIdentityStorage
import com.nuvio.app.core.ui.NuvioSheetBackdrop
import com.nuvio.app.core.ui.NuvioSheetBackdropHost
import com.nuvio.app.core.ui.glass.rememberNuvioBackdrop
import com.nuvio.app.features.addons.AddonHttpClientProvider
import com.nuvio.app.features.addons.AddonStorage
import com.nuvio.app.features.cast.CastPlatform
import com.nuvio.app.features.collection.CollectionMobileSettingsStorage
import com.nuvio.app.features.collection.CollectionStorage
import com.nuvio.app.features.debrid.DebridSettingsStorage
import com.nuvio.app.features.discord.DiscordRpcStorage
import com.nuvio.app.features.opensubtitles.OpenSubtitlesStorage
import com.nuvio.app.features.subdl.SubDlStorage
import com.nuvio.app.features.ai.AiAssistantStorage
import com.nuvio.app.features.home.Top10Storage
import com.nuvio.app.features.downloads.DownloadsLiveStatusPlatform
import com.nuvio.app.features.downloads.DownloadsPlatformDownloader
import com.nuvio.app.features.downloads.DownloadsStorage
import com.nuvio.app.features.library.LibraryDisplaySettingsStorage
import com.nuvio.app.features.membership.MemberAssetStorage
import com.nuvio.app.features.library.LibraryStorage
import com.nuvio.app.core.storage.AppFileCache
import com.nuvio.app.features.livetv.LiveTvStorage
import com.nuvio.app.features.details.MetaScreenSettingsStorage
import com.nuvio.app.features.home.HomeCatalogSettingsStorage
import com.nuvio.app.features.mdblist.MdbListSettingsStorage
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationPlatform
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsStorage
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.nuvio.app.features.player.PlayerTrackPreferenceStorage
import com.nuvio.app.features.player.ExternalPlayerPlatform
import com.nuvio.app.features.player.SubtitleFileCache
import com.nuvio.app.features.player.PlayerPictureInPictureManager
import com.nuvio.app.features.player.PipRemoteActionReceiver
import com.nuvio.app.features.p2p.P2pSettingsStorage
import com.nuvio.app.features.p2p.P2pStreamingEngine
import com.nuvio.app.features.cloudstream.CloudStreamPlatformStorage
import com.nuvio.app.features.plugins.PluginStorage
import com.nuvio.app.features.profiles.AvatarStorage
import com.nuvio.app.features.profiles.ProfilePinCacheStorage
import com.nuvio.app.features.profiles.ProfileStorage
import com.nuvio.app.features.details.SeasonViewModeStorage
import com.nuvio.app.features.search.DiscoverSelectionStorage
import com.nuvio.app.features.search.SearchHistoryStorage
import com.nuvio.app.features.settings.SentrySettingsStorage
import com.nuvio.app.features.settings.AppIconPlatform
import com.nuvio.app.features.settings.ThemeSettingsStorage
import com.nuvio.app.features.trakt.TraktAuthStorage
import com.nuvio.app.features.trakt.TraktCommentsStorage
import com.nuvio.app.features.trakt.TraktLibraryStorage
import com.nuvio.app.features.trakt.TraktSettingsStorage
import com.nuvio.app.features.mdblist.PlatformMdbListAuthPersistence
import com.nuvio.app.features.mdblist.PlatformMdbListSyncStorage
import com.nuvio.app.features.servers.ServerStorage
import com.nuvio.app.features.simkl.SimklAuthStorage
import com.nuvio.app.features.kitsu.KitsuAuthStorage
import com.nuvio.app.features.wetrakr.WeTrakrAuthStorage
import com.nuvio.app.features.anilist.AniListAuthStorage
import com.nuvio.app.features.mal.MalAuthStorage
import com.nuvio.app.features.anime.AnimeTrackingStorage
import com.nuvio.app.features.player.skip.TimestampProviderStorage
import com.nuvio.app.features.simkl.SimklSyncStorage
import com.nuvio.app.features.tmdb.TmdbSettingsStorage
import com.nuvio.app.features.updater.AndroidAppUpdaterPlatform
import com.nuvio.app.core.ui.CardDepthStyleStorage
import com.nuvio.app.core.ui.PosterCardStyleStorage
import com.nuvio.app.core.poster.CustomPosterUrlStorage
import com.nuvio.app.features.usenet.UsenetPlatform
import com.nuvio.app.features.watched.WatchedStorage
import com.nuvio.app.features.streams.StreamLinkCacheStorage
import com.nuvio.app.features.streams.StreamBadgeSettingsStorage
import com.nuvio.app.features.streams.parser.StreamParserSettingsStorage
import com.nuvio.app.features.streams.BingeGroupCacheStorage
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentStorage
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesStorage
import com.nuvio.app.features.watchprogress.ResumePromptStorage
import com.nuvio.app.features.watched.StoredProgressPrewarm
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import com.nuvio.app.core.logging.StartupTrace

open class MainActivity : AppCompatActivity() {
    private var pipRemoteActionReceiver: PipRemoteActionReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupTrace.mark("MainActivity.onCreate")
        val splashScreen = installSplashScreen()
        // Android TV shows its own Compose startup screen instead (older TV systems draw the
        // system splash as a black screen without the logo).
        if (
            savedInstanceState == null &&
            !StartupSplash.isReleased &&
            !com.nuvio.app.tv.TvAppRuntime.isTvApp
        ) {
            // Cold start: the system splash (smooth, drawn outside the main thread) stays until
            // the home shows its first content, instead of a Compose spinner that stutters while
            // the main thread composes the shell. Time limit as a safety net.
            val splashStart = SystemClock.uptimeMillis()
            splashScreen.setKeepOnScreenCondition {
                val keep = !StartupSplash.isReleased &&
                    SystemClock.uptimeMillis() - splashStart < SPLASH_MAX_DURATION_MS
                if (!keep) StartupSplash.release("time limit or released")
                keep
            }
        }
        enableEdgeToEdge(
            navigationBarStyle = SystemBarStyle.dark(
                scrim = 0xFF020404.toInt(),
            ),
        )
        ThemeSettingsStorage.initialize(applicationContext)
        AppIconPlatform.initialize(applicationContext)
        SentrySettingsStorage.initialize(applicationContext)
        StartupTrace.measure("Sentry start") { SentryInitializer.start(application) }
        super.onCreate(savedInstanceState)
        AutoSyncPreferencesAndroid.initialize(applicationContext) // AutoSync hook
        StartupTrace.measure("Telegram bootstrap") {
            com.nuvio.app.features.telegram.TelegramBootstrap.initialize(applicationContext)
        }
        com.nuvio.app.features.tvremote.TvRemoteBootstrap.initialize(applicationContext)
        AudioSyncFallback.initialize(applicationContext)
        window.setBackgroundDrawableResource(R.color.nuvio_background)
        pipRemoteActionReceiver = PipRemoteActionReceiver.register(this)
        StartupTrace.mark("Storage init start")
        SyncClientIdentityStorage.initialize(applicationContext)
        AddonHttpClientProvider.initialize(applicationContext)
        AddonStorage.initialize(applicationContext)
        AuthStorage.initialize(applicationContext)
        ServerConfigurationStorage.initialize(applicationContext)
        LibraryStorage.initialize(applicationContext)
        LiveTvStorage.initialize(applicationContext)
        AppFileCache.initialize(applicationContext)
        WatchedStorage.initialize(applicationContext)
        StartupTrace.mark("Storage init 1/4 (addons, auth, library)")
        MetaScreenSettingsStorage.initialize(applicationContext)
        com.nuvio.app.features.shuffle.EpisodeShuffleStorage.initialize(applicationContext)
        HomeCatalogSettingsStorage.initialize(applicationContext)
        PlayerSettingsStorage.initialize(applicationContext)
        PlayerTrackPreferenceStorage.initialize(applicationContext)
        P2pSettingsStorage.initialize(applicationContext)
        P2pStreamingEngine.initialize(applicationContext)
        UsenetPlatform.initialize(applicationContext)
        StartupTrace.mark("Storage init 2/4 (player, p2p)")
        ExternalPlayerPlatform.initialize(applicationContext)
        SubtitleFileCache.initialize(applicationContext)
        ProfileStorage.initialize(applicationContext)
        AvatarStorage.initialize(applicationContext)
        ProfilePinCacheStorage.initialize(applicationContext)
        MemberAssetStorage.initialize(applicationContext)
        DiscoverSelectionStorage.initialize(applicationContext)
        SearchHistoryStorage.initialize(applicationContext)
        SeasonViewModeStorage.initialize(applicationContext)
        PosterCardStyleStorage.initialize(applicationContext)
        CustomPosterUrlStorage.initialize(applicationContext)
        CardDepthStyleStorage.initialize(applicationContext)
        DebridSettingsStorage.initialize(applicationContext)
        TmdbSettingsStorage.initialize(applicationContext)
        MdbListSettingsStorage.initialize(applicationContext)
        TraktAuthStorage.initialize(applicationContext)
        TraktCommentsStorage.initialize(applicationContext)
        TraktLibraryStorage.initialize(applicationContext)
        TraktSettingsStorage.initialize(applicationContext)
        StartupTrace.mark("Storage init 3/4 (profiles, debrid, trakt)")
        PlatformMdbListAuthPersistence.initialize(applicationContext)
        ServerStorage.initialize(applicationContext)
        PlatformMdbListSyncStorage.initialize(applicationContext)
        DiscordRpcStorage.initialize(applicationContext)
        OpenSubtitlesStorage.initialize(applicationContext)
        SubDlStorage.initialize(applicationContext)
        AiAssistantStorage.initialize(applicationContext)
        Top10Storage.initialize(applicationContext)
        SimklAuthStorage.initialize(applicationContext)
        MalAuthStorage.initialize(applicationContext)
        KitsuAuthStorage.initialize(applicationContext)
        WeTrakrAuthStorage.initialize(applicationContext)
        AniListAuthStorage.initialize(applicationContext)
        AnimeTrackingStorage.initialize(applicationContext)
        TimestampProviderStorage.initialize(applicationContext)
        SimklSyncStorage.initialize(applicationContext)
        LibraryDisplaySettingsStorage.initialize(applicationContext)
        ContinueWatchingPreferencesStorage.initialize(applicationContext)
        ResumePromptStorage.initialize(applicationContext)
        ContinueWatchingEnrichmentStorage.initialize(applicationContext)
        EpisodeReleaseNotificationsStorage.initialize(applicationContext)
        WatchProgressStorage.initialize(applicationContext)
        StartupTrace.mark("Storage init 4/4 (trackers, progress)")
        StreamLinkCacheStorage.initialize(applicationContext)
        StreamBadgeSettingsStorage.initialize(applicationContext)
        StreamParserSettingsStorage.initialize(applicationContext)
        BingeGroupCacheStorage.initialize(applicationContext)
        PluginStorage.initialize(applicationContext)
        CloudStreamPlatformStorage.initialize(this)
        CollectionMobileSettingsStorage.initialize(applicationContext)
        CollectionStorage.initialize(applicationContext)
        DownloadsStorage.initialize(applicationContext)
        DownloadsPlatformDownloader.initialize(applicationContext)
        DownloadsLiveStatusPlatform.initialize(applicationContext)
        AndroidAppUpdaterPlatform.initialize(applicationContext)
        PlatformLocalAccountDataCleaner.initialize(applicationContext)
        EpisodeReleaseNotificationPlatform.initialize(applicationContext)
        com.nuvio.app.features.livetv.LiveTvSportsNotificationPlatform.initialize(applicationContext)
        com.nuvio.app.features.livetv.LiveTvRecordingPlatform.initialize(applicationContext)
        StartupTrace.mark("Storage init done")
        // The Supabase client takes 300-450 ms to build: it is created in background now, so the
        // main thread finds it ready instead of blocking the startup (its Android lifecycle hooks
        // are posted to the main dispatcher by the library).
        Thread({
            runCatching { SupabaseProvider.client }
                .onFailure { Logger.withTag("Startup").w(it) { "Supabase client prewarm failed" } }
        }, "SupabasePrewarm").start()
        if (savedInstanceState == null) {
            Thread({ runCatching { StoredProgressPrewarm.prepareWatched() } }, "WatchedPrewarm").start()
            Thread({ runCatching { StoredProgressPrewarm.prepareProgress() } }, "ProgressPrewarm").start()
        }
        EpisodeReleaseNotificationPlatform.bindActivity(this)
        // Cast is not needed for the first frame: CastContext and the Play services check are
        // slow, so they start once the home is on screen (a saved session is resumed then).
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) {
                StartupTrace.measure("Cast init (deferred)") { CastPlatform.initialize(applicationContext) }
            }
        }, CAST_INIT_DELAY_MS)
        handleIncomingAppIntent(intent)
        StartupTrace.mark("MainActivity setContent")

        setContent {
            val sheetBackdropSource = rememberNuvioBackdrop()
            val sheetBackdrop = remember(sheetBackdropSource) { NuvioSheetBackdrop(sheetBackdropSource) }
            NuvioSheetBackdropHost(sheetBackdrop = sheetBackdrop) {
                App()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAppIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        PlayerPictureInPictureManager.onUserLeaveHint(this)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlayerPictureInPictureManager.onPictureInPictureModeChanged(this, isInPictureInPictureMode)
    }

    override fun onDestroy() {
        EpisodeReleaseNotificationPlatform.unbindActivity(this)
        val receiver = pipRemoteActionReceiver
        if (receiver != null) {
            runCatching { unregisterReceiver(receiver) }
            pipRemoteActionReceiver = null
        }
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        if (EpisodeReleaseNotificationPlatform.handlePermissionRequestResult(requestCode, grantResults)) {
            return
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    private fun handleIncomingAppIntent(intent: Intent?) {
        val appUrl = (intent?.dataString ?: intent?.getStringExtra(LinkActivity.EXTRA_LINK))?.trim().orEmpty()
        if (appUrl.isBlank()) return
        handleAppUrl(appUrl)
    }

    private companion object {
        const val CAST_INIT_DELAY_MS = 1_500L
        const val SPLASH_MAX_DURATION_MS = 5_000L
    }
}
