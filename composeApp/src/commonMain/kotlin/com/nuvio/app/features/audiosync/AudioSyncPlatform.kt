package com.nuvio.app.features.audiosync

/** Ensures audio sync persistence and speech-model state are initialized on platforms that support it. */
internal expect fun ensureAudioSyncInitialized()

/** Audio sync needs the Android players and their speech runtime. */
internal expect val audioSubtitleSyncSupported: Boolean
