package com.nuvio.app.features.audiosync

internal actual fun ensureAudioSyncInitialized() = Unit

internal actual val audioSubtitleSyncSupported: Boolean = false

// Never started where audio sync is not supported.
internal actual fun startAudioSyncThread(name: String, body: () -> Unit) = Unit

internal actual fun audioSyncIso3Language(value: String, code: String): String? = code.takeIf { it.length == 3 }
