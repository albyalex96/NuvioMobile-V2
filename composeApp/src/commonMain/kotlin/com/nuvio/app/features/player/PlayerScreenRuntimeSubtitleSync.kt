package com.nuvio.app.features.player

import com.nuvio.app.features.autosync.AutoSyncOverride
import com.nuvio.app.features.autosync.AutoSyncPlayerController
import com.nuvio.app.features.autosync.AutoSyncPreferencesRepository

/** Whether the sync panel has something to offer for the selected add-on subtitle. */
internal fun PlayerScreenRuntime.canOpenSubtitleSyncPanel(): Boolean {
    val subtitle = selectedAddonSubtitle ?: return false
    // OpenSubtitles and SubDL files play from a local copy, so their status is not tracked by this URL.
    if (playerController !is AutoSyncPlayerController || isIntegrationSubtitlePlaceholderUrl(subtitle.url)) return false
    AutoSyncPreferencesRepository.ensureLoaded()
    return AutoSyncPreferencesRepository.preferredSubtitleAutoSyncOnStart.value
}

internal fun PlayerScreenRuntime.openSubtitleSyncPanel(subtitle: AddonSubtitle) {
    val controller = playerController as? AutoSyncPlayerController ?: return
    AutoSyncPreferencesRepository.ensureLoaded()
    if (!AutoSyncPreferencesRepository.preferredSubtitleAutoSyncOnStart.value) return
    if (selectedAddonSubtitle?.url != subtitle.url) return
    subtitleSyncPanel = SubtitleSyncPanelState(
        subtitleUrl = subtitle.url,
        audioSyncAvailable = controller.canSyncToAudio(subtitle.url),
        override = autoSyncOverrides[subtitle.url],
    )
}

internal fun PlayerScreenRuntime.applySubtitleSyncAction(action: SubtitleSyncAction) {
    val panel = subtitleSyncPanel ?: return
    subtitleSyncPanel = null
    val url = panel.subtitleUrl
    when (action) {
        SubtitleSyncAction.DISABLE -> autoSyncOverrides[url] = AutoSyncOverride.DISABLED
        SubtitleSyncAction.FORCE_AUDIO -> autoSyncOverrides[url] = AutoSyncOverride.AUDIO
        SubtitleSyncAction.USE_EMBEDDED,
        SubtitleSyncAction.ENABLE,
        -> autoSyncOverrides.remove(url)
    }
    playerController?.setAutoSyncOverrides(autoSyncOverrides.toMap())
    if (selectedAddonSubtitle?.url != url) return
    attachSelectedAddonSubtitleWithAutoSync(url)
}
