package com.nuvio.app.features.tvremote

import android.view.KeyEvent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import com.nuvio.app.R
import com.nuvio.app.core.network.nuvioSharedOkHttpClient
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.tv_remote_episode_label
import nuvio.composeapp.generated.resources.tv_remote_next_episode
import nuvio.composeapp.generated.resources.tv_remote_nothing_playing
import nuvio.composeapp.generated.resources.tv_remote_notification_channel
import nuvio.composeapp.generated.resources.tv_remote_notification_channel_description
import nuvio.composeapp.generated.resources.tv_remote_notification_stop
import nuvio.composeapp.generated.resources.tv_remote_now_playing_on
import nuvio.composeapp.generated.resources.tv_remote_pause
import nuvio.composeapp.generated.resources.tv_remote_play
import nuvio.composeapp.generated.resources.tv_remote_seek_back
import nuvio.composeapp.generated.resources.tv_remote_seek_forward
import nuvio.composeapp.generated.resources.tv_remote_status_connecting
import nuvio.composeapp.generated.resources.tv_remote_status_unreachable
import nuvio.composeapp.generated.resources.tv_remote_waiting_channel
import nuvio.composeapp.generated.resources.tv_remote_waiting_channel_description
import nuvio.composeapp.generated.resources.tv_remote_waiting_disable
import nuvio.composeapp.generated.resources.tv_remote_waiting_text
import nuvio.composeapp.generated.resources.tv_remote_waiting_title
import okhttp3.Request
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/**
 * Keeps the TV remote alive when the phone app is in background (Android full): it observes the
 * TV, shows a media notification (also on the lock screen) and routes the phone volume keys to
 * the TV volume. It stops by itself when nothing plays on the TV for a while, when the TV is
 * forgotten or when the user closes it from the notification.
 *
 * With the automatic detection on it never stops for inactivity: between playbacks it waits for the
 * TV behind a minimal notification, without a media session on screen.
 */
class PhoneTvRemoteService : Service() {
    private val log = Logger.withTag("PhoneTvRemote")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var client: PhoneTvRemoteClient

    /** Session of the controls on screen; null while waiting for the TV. */
    private var currentSession: MediaSession? = null
    private val session: MediaSession
        get() = currentSession ?: createSession().also { currentSession = it }
    private var releaseObservation: (() -> Unit)? = null
    private var volumeProvider: VolumeProvider? = null
    private var volumeMax = -1

    private var latest = PhoneTvRemoteUiState()
    private var idleSinceMs: Long? = null
    private var artworkUrl: String? = null
    private var artwork: Bitmap? = null
    private var artworkJob: Job? = null
    private var foreground = false
    private var stopping = false
    private var screenReceiver: BroadcastReceiver? = null

    /** Name of the TV in the waiting notification on screen; null when it is not shown. */
    private var waitingFor: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        // After a reboot, or when the system restarts the service, the app was never opened.
        TvRemoteBootstrap.initialize(applicationContext)
        val active = PhoneTvRemote.activeClient
        if (active == null) {
            stopSelf()
            return
        }
        client = active
        createChannels()
        releaseObservation = client.observe(passive = true)
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = client.checkNow()
        }.also { ContextCompat.registerReceiver(this, it, IntentFilter(Intent.ACTION_SCREEN_ON), ContextCompat.RECEIVER_NOT_EXPORTED) }
        scope.launch {
            client.state.collect { state ->
                latest = state
                render(state)
            }
        }
        scope.launch {
            // Ends the service once nothing plays on the TV (or it is unreachable) for a while.
            while (true) {
                delay(30_000L)
                val since = idleSinceMs ?: continue
                if (SystemClock.elapsedRealtime() - since >= IDLE_TIMEOUT_MS) {
                    log.i { "Nothing playing on the TV: background controls closed" }
                    // Not reopened just because the TV is still online: only a new playback does.
                    dismissedOnline = true
                    stopNow()
                    break
                }
            }
        }
        log.i { "Background controls started" }
        PhoneTvRemoteTileService.requestRefresh(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!::client.isInitialized) {
            stopSelf()
            return START_NOT_STICKY
        }
        // The foreground notification must be posted right away, before the first TV state, and
        // again for every start request: Android expects an answer to each one.
        if (!foreground || intent?.action == null) {
            foreground = false
            stopping = false
            render(latest.takeIf { it.pairedTv != null } ?: client.state.value)
        }
        handleAction(intent?.action)
        return if (client.state.value.shouldAutoDetect) START_STICKY else START_NOT_STICKY
    }

    /** Button of the notification, or of the system media controls. */
    private fun handleAction(action: String?) {
        when (action) {
            ACTION_PLAY_PAUSE -> command(TvRemoteCommandType.TogglePlayback)
            ACTION_REWIND -> latest.playback?.let { command(TvRemoteCommandType.SeekStep, forward = false) }
            ACTION_FORWARD -> latest.playback?.let { command(TvRemoteCommandType.SeekStep, forward = true) }
            ACTION_SKIP -> command(TvRemoteCommandType.SkipSegment)
            ACTION_NEXT -> command(TvRemoteCommandType.NextEpisode)
            ACTION_SHOW -> render(latest)
            ACTION_STOP -> if (latest.shouldAutoDetect && controlsShown) {
                // Only this playback is hidden: the next one opens the controls again.
                dismissedSessionKey = latest.playback?.sessionKey
                log.i { "Controls closed until the next playback" }
                render(latest)
            } else {
                if (latest.shouldAutoDetect) client.setAutoDetect(false)
                dismissedSessionKey = latest.playback?.sessionKey
                dismissedOnline = true
                log.i { "Background controls closed from the notification" }
                stopNow()
            }
        }
    }

    override fun onDestroy() {
        running = false
        controlsShown = false
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        releaseObservation?.invoke()
        releaseObservation = null
        artworkJob?.cancel()
        releaseSession()
        scope.cancel()
        PhoneTvRemoteTileService.requestRefresh(this)
        super.onDestroy()
    }

    private fun command(type: TvRemoteCommandType, forward: Boolean? = null, position: Long? = null, level: Int? = null) {
        log.d { "Notification command $type" }
        client.send(type, positionMs = position, forward = forward, level = level)
    }

    private fun stopNow() {
        stopping = true
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        foreground = false
        stopSelf()
    }

    // region Rendering

    private fun createSession(): MediaSession = MediaSession(this, "NuvioTvRemote").apply {
        setCallback(SessionCallback())
        launchIntent()?.let(::setSessionActivity)
        isActive = true
    }

    private fun releaseSession() {
        currentSession?.run {
            isActive = false
            release()
        }
        currentSession = null
        volumeProvider = null
        volumeMax = -1
    }

    private fun render(state: PhoneTvRemoteUiState) {
        if (stopping) return
        val tv = state.pairedTv
        if (tv == null || state.connection == PhoneTvRemoteConnection.Revoked || !state.backgroundControls) {
            log.i { "Background controls not needed any more" }
            if (!foreground) postForeground(placeholderNotification())
            stopNow()
            return
        }
        val playback = state.playback
        // The key names the content, not the single playback: once the player is closed, starting
        // the same title again must open the controls.
        if (playback == null && (state.connection == PhoneTvRemoteConnection.Connected || state.connection == PhoneTvRemoteConnection.Unreachable)) {
            dismissedSessionKey = null
        }
        if (state.shouldAutoDetect && (playback == null || playback.sessionKey == dismissedSessionKey)) {
            renderWaiting(tv)
            return
        }
        waitingFor = null
        setControlsShown(true)
        idleSinceMs = if (playback == null) idleSinceMs ?: SystemClock.elapsedRealtime() else null
        updateVolume(state.volume)
        updateSession(playback)
        if (playback?.artworkUrl != artworkUrl) loadArtwork(playback?.artworkUrl)
        postForeground(buildNotification(state, tv, playback))
    }

    /** Nothing to control yet: no media session, so the volume keys stay those of the phone. */
    private fun renderWaiting(tv: PhoneTvRemotePairedTv) {
        idleSinceMs = null
        setControlsShown(false)
        if (foreground && waitingFor == tv.name) return
        // The next playback gets a new session: some systems do not show again the media controls
        // of a session they have already hidden.
        releaseSession()
        waitingFor = tv.name
        postForeground(
            Notification.Builder(this, WAITING_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setContentIntent(launchIntent())
                .setContentTitle(text(Res.string.tv_remote_waiting_title, tv.name))
                .setContentText(text(Res.string.tv_remote_waiting_text))
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(true)
                .addAction(action(R.drawable.ic_remote_close, text(Res.string.tv_remote_waiting_disable), ACTION_STOP))
                .build(),
        )
    }

    private fun setControlsShown(shown: Boolean) {
        if (controlsShown == shown) return
        controlsShown = shown
        PhoneTvRemoteTileService.requestRefresh(this)
    }

    private fun updateSession(playback: TvRemotePlayback?) {
        if (playback == null) {
            session.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_NONE, 0L, 0f).build())
            return
        }
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, playback.title)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, playback.title)
            .apply {
                subtitle(playback)?.let {
                    putString(MediaMetadata.METADATA_KEY_ARTIST, it)
                    putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, it)
                }
                if (!playback.isLive && playback.durationMs > 0L) {
                    putLong(MediaMetadata.METADATA_KEY_DURATION, playback.durationMs)
                }
                artwork?.takeIf { !it.isRecycled }?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) }
            }
            .build()
        runCatching { session.setMetadata(metadata) }

        val stateCode = when {
            playback.isEnded -> PlaybackState.STATE_STOPPED
            playback.isBuffering -> PlaybackState.STATE_BUFFERING
            playback.isPlaying -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE
        if (playback.canSeek && !playback.isLive) {
            actions = actions or PlaybackState.ACTION_SEEK_TO or
                PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND
        }
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .apply { customActions(playback).forEach(::addCustomAction) }
                .setState(
                    stateCode,
                    playback.positionMs.coerceAtLeast(0L),
                    if (playback.isPlaying && !playback.isBuffering) playback.playbackSpeed else 0f,
                    SystemClock.elapsedRealtime(),
                )
                .build(),
        )
    }

    /**
     * Android 13 and later draw the media controls from the session and ignore the buttons of the
     * notification: without these, only play/pause would be shown there.
     *
     * The first two take the places next to play/pause, the third the far left and the fourth the
     * far right: close, back, play/pause, forward, next episode. That holds only while the session
     * doesn't declare "skip to next", which would claim the place of "forward"; the next key of
     * headsets is handled in [SessionCallback.onMediaButtonEvent].
     */
    private fun customActions(playback: TvRemotePlayback): List<PlaybackState.CustomAction> = buildList {
        fun add(action: String, title: String, icon: Int) {
            add(PlaybackState.CustomAction.Builder(action, title, icon).build())
        }
        if (playback.canSeek && !playback.isLive) {
            val seek = playback.seekIntervalSeconds.coerceAtLeast(1)
            add(ACTION_REWIND, text(Res.string.tv_remote_seek_back, seek), R.drawable.ic_remote_rewind)
            add(ACTION_FORWARD, text(Res.string.tv_remote_seek_forward, seek), R.drawable.ic_remote_forward)
        }
        add(ACTION_STOP, text(Res.string.tv_remote_notification_stop), R.drawable.ic_remote_close)
        if (playback.skipSegmentType != null) {
            add(ACTION_SKIP, skipLabel(playback.skipSegmentType, playback.skipToPostCredits), R.drawable.ic_remote_next)
        } else if (playback.nextEpisode != null) {
            add(ACTION_NEXT, text(Res.string.tv_remote_next_episode), R.drawable.ic_remote_next)
        }
    }

    /** The phone volume keys change the TV volume while the session is active. */
    private fun updateVolume(volume: TvRemoteVolume?) {
        if (volume == null || volume.max <= 0) {
            if (volumeProvider != null) {
                volumeProvider = null
                volumeMax = -1
                session.setPlaybackToLocal(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(),
                )
            }
            return
        }
        val current = if (volume.muted) 0 else volume.level.coerceIn(0, volume.max)
        val provider = volumeProvider
        if (provider != null && volumeMax == volume.max) {
            if (provider.currentVolume != current) provider.currentVolume = current
            return
        }
        volumeMax = volume.max
        volumeProvider = object : VolumeProvider(VOLUME_CONTROL_ABSOLUTE, volume.max, current) {
            override fun onSetVolumeTo(volume: Int) {
                currentVolume = volume
                command(TvRemoteCommandType.SetVolume, level = volume)
            }

            override fun onAdjustVolume(direction: Int) {
                when {
                    direction > 0 -> command(TvRemoteCommandType.VolumeUp)
                    direction < 0 -> command(TvRemoteCommandType.VolumeDown)
                }
            }
        }.also(session::setPlaybackToRemote)
    }

    private fun buildNotification(
        state: PhoneTvRemoteUiState,
        tv: PhoneTvRemotePairedTv,
        playback: TvRemotePlayback?,
    ): Notification {
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentIntent(launchIntent())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(true)
            .setSubText(text(Res.string.tv_remote_now_playing_on, tv.name))

        if (playback == null) {
            val status = when (state.connection) {
                PhoneTvRemoteConnection.Unreachable -> text(Res.string.tv_remote_status_unreachable)
                PhoneTvRemoteConnection.Connected -> text(Res.string.tv_remote_nothing_playing)
                else -> text(Res.string.tv_remote_status_connecting)
            }
            return builder
                .setContentTitle(tv.name)
                .setContentText(status)
                .addAction(action(R.drawable.ic_remote_close, text(Res.string.tv_remote_notification_stop), ACTION_STOP))
                .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0))
                .build()
        }

        val seek = playback.seekIntervalSeconds.coerceAtLeast(1)
        val canSeek = playback.canSeek && !playback.isLive
        val actions = mutableListOf<Notification.Action>()
        val compact = mutableListOf<Int>()
        actions += action(R.drawable.ic_remote_close, text(Res.string.tv_remote_notification_stop), ACTION_STOP)
        if (canSeek) {
            compact += actions.size
            actions += action(R.drawable.ic_remote_rewind, text(Res.string.tv_remote_seek_back, seek), ACTION_REWIND)
        }
        compact += actions.size
        actions += if (playback.isPlaying) {
            action(R.drawable.ic_remote_pause, text(Res.string.tv_remote_pause), ACTION_PLAY_PAUSE)
        } else {
            action(R.drawable.ic_remote_play, text(Res.string.tv_remote_play), ACTION_PLAY_PAUSE)
        }
        if (canSeek) {
            compact += actions.size
            actions += action(R.drawable.ic_remote_forward, text(Res.string.tv_remote_seek_forward, seek), ACTION_FORWARD)
        }
        // Contextual buttons, as on the TV: skip only while a segment is on screen.
        if (playback.skipSegmentType != null) {
            actions += action(
                R.drawable.ic_remote_next,
                skipLabel(playback.skipSegmentType, playback.skipToPostCredits),
                ACTION_SKIP,
            )
        } else if (playback.nextEpisode != null) {
            actions += action(R.drawable.ic_remote_next, text(Res.string.tv_remote_next_episode), ACTION_NEXT)
        }

        actions.forEach(builder::addAction)
        return builder
            .setContentTitle(playback.title)
            .setContentText(subtitle(playback))
            .setLargeIcon(artwork?.takeIf { !it.isRecycled })
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(*compact.take(3).toIntArray()),
            )
            .build()
    }

    private fun placeholderNotification(): Notification =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setContentTitle(text(Res.string.tv_remote_status_connecting))
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build()

    private fun postForeground(notification: Notification) {
        if (!foreground) {
            val type = when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> 0
                // Android 15 does not let a media playback service start after a reboot.
                client.state.value.shouldAutoDetect -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
                foreground = true
            } catch (error: RuntimeException) {
                // Restarted by the system in background, where Android may refuse it: the app
                // starts it again when it is opened.
                log.w(error) { "Background controls refused by the system" }
                stopSelf()
            }
        } else {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun subtitle(playback: TvRemotePlayback): String? {
        val season = playback.seasonNumber
        val episode = playback.episodeNumber
        val code = if (season != null && episode != null) {
            client.episodeCodeFormat.format(season, episode) ?: text(Res.string.tv_remote_episode_label, season, episode)
        } else {
            null
        }
        return listOfNotNull(code, playback.episodeTitle?.takeIf(String::isNotBlank))
            .joinToString(" · ")
            .ifBlank { null }
    }

    private fun skipLabel(type: String?, postCredits: Boolean): String =
        text(tvRemoteSkipLabelRes(type, postCredits))

    private fun action(icon: Int, title: String, action: String): Notification.Action =
        Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(this, icon),
            title,
            PendingIntent.getService(
                this,
                action.hashCode(),
                Intent(this, PhoneTvRemoteService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        ).build()

    private fun launchIntent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ?: return null
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, text(Res.string.tv_remote_notification_channel), NotificationManager.IMPORTANCE_LOW).apply {
            description = text(Res.string.tv_remote_notification_channel_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
        // On its own channel, so it can be hidden without losing the controls.
        manager.createNotificationChannel(
            NotificationChannel(
                WAITING_CHANNEL_ID,
                text(Res.string.tv_remote_waiting_channel),
                NotificationManager.IMPORTANCE_MIN,
            ).apply {
                description = text(Res.string.tv_remote_waiting_channel_description)
                setShowBadge(false)
            },
        )
    }

    // endregion

    // region Artwork

    private fun loadArtwork(url: String?) {
        artworkUrl = url
        artwork = null
        artworkJob?.cancel()
        if (url.isNullOrBlank() || !url.startsWith("https://")) return
        artworkJob = scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { downloadArtwork(url) }
                    .onFailure { log.d { "TV artwork not loaded: ${it.message}" } }
                    .getOrNull()
            }
            if (artworkUrl == url && bitmap != null) {
                artwork = bitmap
                render(latest)
            }
        }
    }

    private fun downloadArtwork(url: String): Bitmap? {
        val client = nuvioSharedOkHttpClient.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
        return client.newCall(Request.Builder().url(url).header("Accept", "image/*").build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val bytes = response.body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_ARTWORK_BYTES) return null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > MAX_ARTWORK_EDGE || bounds.outHeight / sample > MAX_ARTWORK_EDGE) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }

    // endregion

    private inner class SessionCallback : MediaSession.Callback() {
        override fun onPlay() = command(TvRemoteCommandType.Play)
        override fun onPause() = command(TvRemoteCommandType.Pause)
        override fun onStop() = command(TvRemoteCommandType.Pause)
        override fun onSeekTo(pos: Long) = command(TvRemoteCommandType.SeekTo, position = pos.coerceAtLeast(0L))
        override fun onFastForward() = command(TvRemoteCommandType.SeekStep, forward = true)
        override fun onRewind() = command(TvRemoteCommandType.SeekStep, forward = false)
        override fun onCustomAction(action: String, extras: Bundle?) = handleAction(action)
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            @Suppress("DEPRECATION")
            val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
            if (event?.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
                val playback = latest.playback
                if (playback?.nextEpisode == null && playback?.skipSegmentType == null) return false
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) onSkipToNext()
                return true
            }
            return super.onMediaButtonEvent(mediaButtonIntent)
        }

        override fun onSkipToNext() {
            if (latest.playback?.skipSegmentType != null) {
                command(TvRemoteCommandType.SkipSegment)
            } else {
                command(TvRemoteCommandType.NextEpisode)
            }
        }
    }

    /** Compose resource string in the app language (cached by the resource reader). */
    private fun text(resource: StringResource, vararg args: Any): String =
        runBlocking { getString(resource, *args) }

    companion object {
        private const val CHANNEL_ID = "nuvio_tv_remote"
        private const val WAITING_CHANNEL_ID = "nuvio_tv_remote_waiting"
        private const val NOTIFICATION_ID = 0x7E1E
        private const val IDLE_TIMEOUT_MS = 10 * 60_000L
        private const val MAX_ARTWORK_BYTES = 8 * 1024 * 1024
        private const val MAX_ARTWORK_EDGE = 512
        private const val ACTION_PLAY_PAUSE = "com.nuvio.app.tvremote.PLAY_PAUSE"
        private const val ACTION_REWIND = "com.nuvio.app.tvremote.REWIND"
        private const val ACTION_FORWARD = "com.nuvio.app.tvremote.FORWARD"
        private const val ACTION_SKIP = "com.nuvio.app.tvremote.SKIP"
        private const val ACTION_NEXT = "com.nuvio.app.tvremote.NEXT"
        private const val ACTION_SHOW = "com.nuvio.app.tvremote.SHOW"
        private const val ACTION_STOP = "com.nuvio.app.tvremote.STOP"

        @Volatile
        private var running = false

        /** Playback closed by the user from the notification: not reopened until something else plays. */
        @Volatile
        private var dismissedSessionKey: String? = null

        /** Notification closed with the TV online: not reopened until the TV goes offline. */
        @Volatile
        private var dismissedOnline = false

        /**
         * Whether the notification should open for the TV state: [sessionKey] is the TV playback,
         * null when the TV is online with nothing playing.
         */
        internal fun shouldStartFor(sessionKey: String?): Boolean {
            if (running) return false
            if (sessionKey == null) {
                dismissedSessionKey = null
                return !dismissedOnline
            }
            if (sessionKey == dismissedSessionKey) return false
            dismissedSessionKey = null
            return true
        }

        /** The TV went offline: the next time it is found online the notification opens again. */
        internal fun onTvOffline() {
            if (dismissedOnline) Logger.withTag("PhoneTvRemote").d { "TV offline: online notification enabled again" }
            dismissedOnline = false
        }

        internal val isRunning: Boolean
            get() = running

        /** The controls are on screen, not just the service waiting for the TV. */
        @Volatile
        internal var controlsShown = false
            private set

        internal fun start(context: Context): Boolean {
            running = true
            return try {
                ContextCompat.startForegroundService(context, Intent(context, PhoneTvRemoteService::class.java))
                true
            } catch (error: Exception) {
                // Android 12+ refuses foreground services started from background: retried
                // the next time the app is opened.
                running = false
                Logger.withTag("PhoneTvRemote").w(error) { "Background controls not started" }
                false
            }
        }

        /** Quick Settings tile: an explicit user request, so a previous dismissal is forgotten. */
        internal fun startFromTile(context: Context): Boolean {
            dismissedSessionKey = null
            dismissedOnline = false
            if (running) {
                return runCatching {
                    context.startService(Intent(context, PhoneTvRemoteService::class.java).setAction(ACTION_SHOW))
                }.isSuccess
            }
            return start(context)
        }

        /** Quick Settings tile: closes the controls as the notification "Close" button does. */
        internal fun stopFromTile(context: Context) {
            runCatching {
                context.startService(Intent(context, PhoneTvRemoteService::class.java).setAction(ACTION_STOP))
            }.onFailure { error ->
                Logger.withTag("PhoneTvRemote").w(error) { "Background controls not closed from the tile" }
            }
        }
    }
}
